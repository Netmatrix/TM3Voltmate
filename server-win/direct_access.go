package main

import (
	"bytes"
	"encoding/xml"
	"fmt"
	"io"
	"log"
	"net"
	"net/http"
	"net/url"
	"os/exec"
	"runtime"
	"strings"
	"time"
)

// --- Direct Access (Windows Firewall + UPnP Router Port Forwarding) ---

type DirectAccessState struct {
	Enabled         bool   `json:"enabled"`
	ExternalPort    int    `json:"external_port"`
	PublicHost      string `json:"public_host"`
	DetectedPubIP   string `json:"detected_pub_ip"`
	FirewallStatus  string `json:"firewall_status"`
	RouterUPnPState string `json:"router_upnp_state"`
	DirectURL       string `json:"direct_url"`
	controlURL      string
	serviceType     string
}

func (s *Server) EnableDirectAccess() {
	s.mu.Lock()
	localPort := s.config.Port
	extPort := s.config.DirectExternalPort
	if extPort <= 0 || extPort > 65535 {
		extPort = localPort
		s.config.DirectExternalPort = extPort
	}
	customHost := strings.TrimSpace(s.config.DirectPublicHost)
	s.direct.Enabled = true
	s.direct.ExternalPort = extPort
	s.direct.PublicHost = customHost
	s.direct.FirewallStatus = "A configurar Firewall..."
	s.direct.RouterUPnPState = "A tentar abrir porta no router (UPnP)..."
	s.mu.Unlock()

	go func() {
		fwStatus := configureWindowsFirewall(localPort, true)
		lanIP := detectLanIP()

		upnpStatus, pubIP, ctrlURL, svcType := mapUPnPPort(lanIP, localPort, extPort)
		if pubIP == "" {
			pubIP = fetchPublicIPv4(s.httpClient)
		}

		host := customHost
		if host == "" {
			host = pubIP
		}
		if host == "" {
			host = lanIP
		}
		directURL := fmt.Sprintf("http://%s:%d", host, extPort)

		s.mu.Lock()
		s.direct.FirewallStatus = fwStatus
		s.direct.RouterUPnPState = upnpStatus
		s.direct.DetectedPubIP = pubIP
		s.direct.DirectURL = directURL
		s.direct.controlURL = ctrlURL
		s.direct.serviceType = svcType
		pairCode := s.buildPairingCodeLocked(directURL)
		s.mu.Unlock()

		fmt.Println("-------------------------------------------------------")
		fmt.Println("  ACESSO DIRETO ATIVO (Porta TCP)")
		fmt.Printf("  Firewall Windows: %s\n", fwStatus)
		fmt.Printf("  Router UPnP:      %s\n", upnpStatus)
		fmt.Printf("  URL Direto:       %s\n", directURL)
		fmt.Printf("  Codigo 1-Clique:  %s\n", pairCode)
		fmt.Println("-------------------------------------------------------")
	}()
}

func (s *Server) DisableDirectAccess() {
	s.mu.Lock()
	localPort := s.config.Port
	extPort := s.direct.ExternalPort
	ctrlURL := s.direct.controlURL
	svcType := s.direct.serviceType
	s.direct.Enabled = false
	s.direct.DirectURL = ""
	s.direct.FirewallStatus = "Desativado"
	s.direct.RouterUPnPState = "Desativado"
	s.direct.controlURL = ""
	s.direct.serviceType = ""
	s.mu.Unlock()

	if ctrlURL != "" && svcType != "" && extPort > 0 {
		go deleteUPnPPort(ctrlURL, svcType, extPort)
	}
	if runtime.GOOS == "windows" {
		go func() {
			_ = configureWindowsFirewall(localPort, false)
		}()
	}
}

func configureWindowsFirewall(port int, allow bool) string {
	if runtime.GOOS != "windows" {
		return fmt.Sprintf("Não-Windows (abre TCP %d manualmente se necessário)", port)
	}
	ruleName := fmt.Sprintf("TM3voltmate Server TCP %d", port)
	if !allow {
		cmd := exec.Command("netsh", "advfirewall", "firewall", "delete", "rule", "name="+ruleName)
		if err := cmd.Run(); err != nil {
			return "Regra removida ou sem permissão Admin"
		}
		return "Porta fechada na Firewall do Windows"
	}

	// Remove previous rule with same name first to avoid duplicates
	_ = exec.Command("netsh", "advfirewall", "firewall", "delete", "rule", "name="+ruleName).Run()

	cmd := exec.Command(
		"netsh", "advfirewall", "firewall", "add", "rule",
		"name="+ruleName,
		"dir=in",
		"action=allow",
		"protocol=TCP",
		fmt.Sprintf("localport=%d", port),
		"profile=any",
	)
	out, err := cmd.CombinedOutput()
	if err != nil {
		msg := strings.TrimSpace(string(out))
		log.Printf("[Firewall] netsh falhou (%v): %s", err, msg)
		return fmt.Sprintf("Requer Administrador — executa Abrir-Portos-Windows.bat (porta TCP %d)", port)
	}
	return fmt.Sprintf("Aberta (TCP %d permitida na Firewall do Windows)", port)
}

func fetchPublicIPv4(client *http.Client) string {
	req, err := http.NewRequest(http.MethodGet, "https://api.ipify.org", nil)
	if err != nil {
		return ""
	}
	resp, err := client.Do(req)
	if err != nil {
		return ""
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return ""
	}
	raw, err := io.ReadAll(io.LimitReader(resp.Body, 64))
	if err != nil {
		return ""
	}
	ip := strings.TrimSpace(string(raw))
	if net.ParseIP(ip) != nil {
		return ip
	}
	return ""
}

// --- Pure Go Stdlib UPnP IGD Port Mapper ---

type upnpRootDesc struct {
	Device upnpDevice `xml:"device"`
}

type upnpDevice struct {
	ServiceList []upnpService `xml:"serviceList>service"`
	DeviceList  []upnpDevice  `xml:"deviceList>device"`
}

type upnpService struct {
	ServiceType string `xml:"serviceType"`
	ControlURL  string `xml:"controlURL"`
}

func findWANControlURL(dev upnpDevice) (string, string) {
	for _, svc := range dev.ServiceList {
		if strings.Contains(svc.ServiceType, "WANIPConnection") ||
			strings.Contains(svc.ServiceType, "WANPPPConnection") {
			return svc.ControlURL, svc.ServiceType
		}
	}
	for _, child := range dev.DeviceList {
		if c, t := findWANControlURL(child); c != "" {
			return c, t
		}
	}
	return "", ""
}

func discoverIGDLocation() (string, error) {
	conn, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4zero, Port: 0})
	if err != nil {
		return "", err
	}
	defer conn.Close()
	_ = conn.SetDeadline(time.Now().Add(3 * time.Second))

	searchTargets := []string{
		"urn:schemas-upnp-org:device:InternetGatewayDevice:1",
		"urn:schemas-upnp-org:device:InternetGatewayDevice:2",
		"urn:schemas-upnp-org:service:WANIPConnection:1",
	}
	dst := &net.UDPAddr{IP: net.IPv4(239, 255, 255, 250), Port: 1900}
	for _, st := range searchTargets {
		msg := fmt.Sprintf(
			"M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: %s\r\n\r\n",
			st,
		)
		_, _ = conn.WriteToUDP([]byte(msg), dst)
	}

	buf := make([]byte, 4096)
	for {
		n, _, err := conn.ReadFromUDP(buf)
		if err != nil {
			return "", err
		}
		lines := strings.Split(string(buf[:n]), "\r\n")
		for _, line := range lines {
			lower := strings.ToLower(strings.TrimSpace(line))
			if strings.HasPrefix(lower, "location:") {
				loc := strings.TrimSpace(line[len("location:"):])
				if strings.HasPrefix(loc, "http://") || strings.HasPrefix(loc, "https://") {
					return loc, nil
				}
			}
		}
	}
}

func mapUPnPPort(lanIP string, localPort, externalPort int) (status string, pubIP string, controlURL string, serviceType string) {
	loc, err := discoverIGDLocation()
	if err != nil {
		return fmt.Sprintf("UPnP indisponível no router — faz Port Forwarding manual TCP %d -> %s:%d", externalPort, lanIP, localPort), "", "", ""
	}

	client := &http.Client{Timeout: 5 * time.Second}
	resp, err := client.Get(loc)
	if err != nil {
		return fmt.Sprintf("Router encontrado mas inacessível (%v) — configura Port Forwarding TCP %d -> %s:%d", err, externalPort, lanIP, localPort), "", "", ""
	}
	defer resp.Body.Close()

	var desc upnpRootDesc
	if err := xml.NewDecoder(io.LimitReader(resp.Body, 512*1024)).Decode(&desc); err != nil {
		return fmt.Sprintf("Descrição UPnP inválida — configura Port Forwarding manual TCP %d -> %s:%d", externalPort, lanIP, localPort), "", "", ""
	}

	relCtrl, svcType := findWANControlURL(desc.Device)
	if relCtrl == "" {
		return fmt.Sprintf("Router sem serviço WANIPConnection — configura Port Forwarding manual TCP %d -> %s:%d", externalPort, lanIP, localPort), "", "", ""
	}

	baseU, err := url.Parse(loc)
	if err != nil {
		return "URL do router inválido", "", "", ""
	}
	ctrlU, err := baseU.Parse(relCtrl)
	if err != nil {
		return "ControlURL UPnP inválido", "", "", ""
	}
	ctrlURL := ctrlU.String()

	soapBody := fmt.Sprintf(`<?xml version="1.0"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:AddPortMapping xmlns:u="%s">
      <NewRemoteHost></NewRemoteHost>
      <NewExternalPort>%d</NewExternalPort>
      <NewProtocol>TCP</NewProtocol>
      <NewInternalPort>%d</NewInternalPort>
      <NewInternalClient>%s</NewInternalClient>
      <NewEnabled>1</NewEnabled>
      <NewPortMappingDescription>TM3voltmate Server</NewPortMappingDescription>
      <NewLeaseDuration>0</NewLeaseDuration>
    </u:AddPortMapping>
  </s:Body>
</s:Envelope>`, svcType, externalPort, localPort, lanIP)

	req, err := http.NewRequest(http.MethodPost, ctrlURL, bytes.NewBufferString(soapBody))
	if err != nil {
		return "Erro SOAP UPnP", "", "", ""
	}
	req.Header.Set("Content-Type", `text/xml; charset="utf-8"`)
	req.Header.Set("SOAPAction", fmt.Sprintf(`"%s#AddPortMapping"`, svcType))

	mapResp, err := client.Do(req)
	if err != nil {
		return fmt.Sprintf("Falha ao abrir porta via UPnP (%v) — abre manualmente TCP %d -> %s:%d", err, externalPort, lanIP, localPort), "", "", ""
	}
	defer mapResp.Body.Close()

	if mapResp.StatusCode != http.StatusOK {
		return fmt.Sprintf("Router rejeitou UPnP (HTTP %d) — abre manualmente TCP %d -> %s:%d", mapResp.StatusCode, externalPort, lanIP, localPort), "", "", ""
	}

	extIP := queryUPnPExternalIP(client, ctrlURL, svcType)
	return fmt.Sprintf("Porta TCP %d aberta automaticamente no router (UPnP -> %s:%d)", externalPort, lanIP, localPort), extIP, ctrlURL, svcType
}

func queryUPnPExternalIP(client *http.Client, ctrlURL, svcType string) string {
	body := fmt.Sprintf(`<?xml version="1.0"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body><u:GetExternalIPAddress xmlns:u="%s"/></s:Body>
</s:Envelope>`, svcType)

	req, err := http.NewRequest(http.MethodPost, ctrlURL, bytes.NewBufferString(body))
	if err != nil {
		return ""
	}
	req.Header.Set("Content-Type", `text/xml; charset="utf-8"`)
	req.Header.Set("SOAPAction", fmt.Sprintf(`"%s#GetExternalIPAddress"`, svcType))

	resp, err := client.Do(req)
	if err != nil || resp.StatusCode != http.StatusOK {
		if resp != nil {
			resp.Body.Close()
		}
		return ""
	}
	defer resp.Body.Close()

	raw, _ := io.ReadAll(io.LimitReader(resp.Body, 8192))
	s := string(raw)
	start := strings.Index(s, "<NewExternalIPAddress>")
	end := strings.Index(s, "</NewExternalIPAddress>")
	if start >= 0 && end > start {
		ip := strings.TrimSpace(s[start+len("<NewExternalIPAddress>") : end])
		if net.ParseIP(ip) != nil {
			return ip
		}
	}
	return ""
}

func deleteUPnPPort(ctrlURL, svcType string, externalPort int) {
	body := fmt.Sprintf(`<?xml version="1.0"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>
    <u:DeletePortMapping xmlns:u="%s">
      <NewRemoteHost></NewRemoteHost>
      <NewExternalPort>%d</NewExternalPort>
      <NewProtocol>TCP</NewProtocol>
    </u:DeletePortMapping>
  </s:Body>
</s:Envelope>`, svcType, externalPort)

	client := &http.Client{Timeout: 4 * time.Second}
	req, err := http.NewRequest(http.MethodPost, ctrlURL, bytes.NewBufferString(body))
	if err != nil {
		return
	}
	req.Header.Set("Content-Type", `text/xml; charset="utf-8"`)
	req.Header.Set("SOAPAction", fmt.Sprintf(`"%s#DeletePortMapping"`, svcType))
	resp, err := client.Do(req)
	if err == nil {
		resp.Body.Close()
	}
}
