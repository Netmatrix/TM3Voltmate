package main

import (
	"bufio"
	"context"
	"crypto/rand"
	"crypto/subtle"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"flag"
	"fmt"
	"html/template"
	"io"
	"log"
	"math"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"time"
)

const milesToKm = 1.609344

var tryCloudflareRegex = regexp.MustCompile(`https://[a-zA-Z0-9-]+\.trycloudflare\.com`)

// --- Persistent / In-Memory Config & State ---

type Config struct {
	Port               int     `json:"port"`
	APIToken           string  `json:"api_token"`
	FleetRegion        string  `json:"fleet_region"`
	FleetToken         string  `json:"fleet_token"`
	VehicleTag         string  `json:"vehicle_tag"`
	PollIntervalSec    int     `json:"poll_interval_sec"`
	TariffEurKwh       float64 `json:"tariff_eur_kwh"`
	BridgeEnabled      bool    `json:"bridge_enabled"`
	DirectEnabled      bool    `json:"direct_enabled"`
	DirectExternalPort int     `json:"direct_external_port"`
	DirectPublicHost   string  `json:"direct_public_host"`
}

type TmStatusEnvelope struct {
	Data TmStatusData `json:"data"`
}

type TmStatusData struct {
	Car    TmCarMeta   `json:"car"`
	Status TmCarStatus `json:"status"`
}

type TmCarMeta struct {
	CarID   int    `json:"car_id"`
	CarName string `json:"car_name"`
}

type TmCarStatus struct {
	DisplayName     string            `json:"display_name"`
	State           string            `json:"state"`
	Odometer        float64           `json:"odometer"`
	CarStatus       TmCarFlags        `json:"car_status"`
	BatteryDetails  TmBatteryDetails  `json:"battery_details"`
	ChargingDetails TmChargingDetails `json:"charging_details"`
	ClimateDetails  TmClimateDetails  `json:"climate_details"`
	CarVersions     TmCarVersions     `json:"car_versions"`
}

type TmCarFlags struct {
	SentryMode bool `json:"sentry_mode"`
}

type TmBatteryDetails struct {
	BatteryLevel       int     `json:"battery_level"`
	RatedBatteryRange  float64 `json:"rated_battery_range"`
	UsableBatteryLevel int     `json:"usable_battery_level"`
}

type TmChargingDetails struct {
	PluggedIn      bool `json:"plugged_in"`
	ChargeLimitSoc int  `json:"charge_limit_soc"`
}

type TmClimateDetails struct {
	ClimateOn   bool    `json:"is_climate_on"`
	InsideTemp  float64 `json:"inside_temp"`
	OutsideTemp float64 `json:"outside_temp"`
}

type TmCarVersions struct {
	Version string `json:"version"`
}

type TmDrivesEnvelope struct {
	Data TmDrivesData `json:"data"`
}

type TmDrivesData struct {
	Drives []TmDriveItem `json:"drives"`
}

type TmDriveItem struct {
	StartAddress   string         `json:"start_address"`
	EndAddress     string         `json:"end_address"`
	StartDate      string         `json:"start_date"`
	Distance       float64        `json:"distance"`
	DurationMin    int            `json:"duration_min"`
	SpeedAvg       float64        `json:"speed_avg"`
	SpeedMax       float64        `json:"speed_max"`
	OutsideTempAvg float64        `json:"outside_temp_avg"`
	BatteryDetails TmDriveBattery `json:"battery_details"`
}

type TmDriveBattery struct {
	StartBatteryLevel int `json:"start_battery_level"`
	EndBatteryLevel   int `json:"end_battery_level"`
}

type TmChargesEnvelope struct {
	Data TmChargesData `json:"data"`
}

type TmChargesData struct {
	Charges []TmChargeItem `json:"charges"`
}

type TmChargeItem struct {
	Address           string          `json:"address"`
	StartDate         string          `json:"start_date"`
	ChargeEnergyAdded float64         `json:"charge_energy_added"`
	ChargeEnergyUsed  float64         `json:"charge_energy_used"`
	DurationMin       int             `json:"duration_min"`
	Cost              float64         `json:"cost"`
	OutsideTempAvg    float64         `json:"outside_temp_avg"`
	IsFastCharger     bool            `json:"is_fast_charger"`
	BatteryDetails    TmChargeBattery `json:"battery_details"`
}

type TmChargeBattery struct {
	StartBatteryLevel int `json:"start_battery_level"`
	EndBatteryLevel   int `json:"end_battery_level"`
}

// --- Bidirectional Sync Payloads (Android <-> Windows Server) ---

type BridgeSyncRequest struct {
	Status  *TmCarStatus   `json:"status,omitempty"`
	Drives  []TmDriveItem  `json:"drives,omitempty"`
	Charges []TmChargeItem `json:"charges,omitempty"`
}

type BridgeSyncResponse struct {
	Status       string         `json:"status"`
	AddedDrives  int            `json:"added_drives"`
	AddedCharges int            `json:"added_charges"`
	ServerStatus TmCarStatus    `json:"server_status"`
	Drives       []TmDriveItem  `json:"drives"`
	Charges      []TmChargeItem `json:"charges"`
}

type PairingPayload struct {
	URL   string `json:"u"`
	Token string `json:"t"`
	CarID int    `json:"c"`
}

// --- Tesla Fleet API DTOs ---

type fleetVehiclesResp struct {
	Response []struct {
		ID          int64  `json:"id"`
		VIN         string `json:"vin"`
		DisplayName string `json:"display_name"`
		State       string `json:"state"`
	} `json:"response"`
}

type fleetVehicleDataResp struct {
	Response struct {
		VIN         string `json:"vin"`
		DisplayName string `json:"display_name"`
		State       string `json:"state"`
		ChargeState struct {
			BatteryLevel       int     `json:"battery_level"`
			UsableBatteryLevel int     `json:"usable_battery_level"`
			BatteryRange       float64 `json:"battery_range"`
			ChargeLimitSoc     int     `json:"charge_limit_soc"`
			ChargingState      string  `json:"charging_state"`
			ChargerPower       float64 `json:"charger_power"`
			ChargeEnergyAdded  float64 `json:"charge_energy_added"`
		} `json:"charge_state"`
		ClimateState struct {
			InsideTemp  float64 `json:"inside_temp"`
			OutsideTemp float64 `json:"outside_temp"`
			IsClimateOn bool    `json:"is_climate_on"`
		} `json:"climate_state"`
		DriveState struct {
			ShiftState string  `json:"shift_state"`
			Speed      float64 `json:"speed"`
		} `json:"drive_state"`
		VehicleState struct {
			Odometer   float64 `json:"odometer"`
			CarVersion string  `json:"car_version"`
			SentryMode bool    `json:"sentry_mode"`
		} `json:"vehicle_state"`
	} `json:"response"`
}

// --- Active In-Memory Session Trackers ---

type activeDriveTracker struct {
	Active      bool      `json:"active"`
	StartedAt   time.Time `json:"started_at"`
	StartOdoKm  float64   `json:"start_odo_km"`
	StartSoc    int       `json:"start_soc"`
	MaxSpeedKmh float64   `json:"max_speed_kmh"`
	TempSum     float64   `json:"temp_sum"`
	TempSamples int       `json:"temp_samples"`
}

type activeChargeTracker struct {
	Active      bool      `json:"active"`
	StartedAt   time.Time `json:"started_at"`
	StartSoc    int       `json:"start_soc"`
	PeakKw      float64   `json:"peak_kw"`
	LastAdded   float64   `json:"last_added"`
	TempSum     float64   `json:"temp_sum"`
	TempSamples int       `json:"temp_samples"`
}

type StoreData struct {
	Status          TmCarStatus         `json:"status"`
	Drives          []TmDriveItem       `json:"drives"`
	Charges         []TmChargeItem      `json:"charges"`
	LastSync        string              `json:"last_sync"`
	LastAndroidSync string              `json:"last_android_sync"`
	LastError       string              `json:"last_error"`
	ActiveDrive     activeDriveTracker  `json:"active_drive"`
	ActiveCharge    activeChargeTracker `json:"active_charge"`
}

type Server struct {
	mu           sync.RWMutex
	baseDir      string
	config       Config
	data         StoreData
	configPath   string
	dataPath     string
	memoryOnly   bool
	httpClient   *http.Client
	bridgeURL    string
	bridgeStatus string
	bridgeCancel context.CancelFunc
	direct       DirectAccessState
}

func generateRandomToken(numBytes int) string {
	b := make([]byte, numBytes)
	if _, err := rand.Read(b); err != nil {
		return fmt.Sprintf("tm3-%d", time.Now().UnixNano())
	}
	return hex.EncodeToString(b)
}

func NewServer(baseDir string, port int, memoryOnly bool, enableBridge bool, enableDirect bool) *Server {
	s := &Server{
		baseDir:      baseDir,
		configPath:   filepath.Join(baseDir, "tm3voltmate-config.json"),
		dataPath:     filepath.Join(baseDir, "tm3voltmate-data.json"),
		memoryOnly:   memoryOnly,
		httpClient:   &http.Client{Timeout: 15 * time.Second},
		bridgeStatus: "Desligada",
		direct: DirectAccessState{
			ExternalPort:    port,
			FirewallStatus:  "Desativado",
			RouterUPnPState: "Desativado",
		},
		config: Config{
			Port:               port,
			APIToken:           generateRandomToken(20),
			FleetRegion:        "EU",
			PollIntervalSec:    60,
			TariffEurKwh:       0.16,
			BridgeEnabled:      enableBridge,
			DirectEnabled:      enableDirect,
			DirectExternalPort: port,
		},
		data: StoreData{
			Status: TmCarStatus{
				DisplayName: "Model 3",
				State:       "parked",
				BatteryDetails: TmBatteryDetails{
					BatteryLevel:       80,
					RatedBatteryRange:  440,
					UsableBatteryLevel: 80,
				},
				ChargingDetails: TmChargingDetails{
					ChargeLimitSoc: 80,
				},
				CarVersions: TmCarVersions{Version: "—"},
			},
			Drives:  []TmDriveItem{},
			Charges: []TmChargeItem{},
		},
	}

	if !memoryOnly {
		s.loadFiles()
		if port != 8080 {
			s.config.Port = port
		}
		if s.config.DirectExternalPort <= 0 {
			s.config.DirectExternalPort = s.config.Port
		}
		s.saveConfigLocked()
	}
	return s
}

func (s *Server) loadFiles() {
	if raw, err := os.ReadFile(s.configPath); err == nil {
		var cfg Config
		if json.Unmarshal(raw, &cfg) == nil {
			if cfg.Port > 0 {
				s.config.Port = cfg.Port
			}
			if cfg.APIToken != "" {
				s.config.APIToken = cfg.APIToken
			}
			if cfg.FleetRegion != "" {
				s.config.FleetRegion = cfg.FleetRegion
			}
			s.config.FleetToken = cfg.FleetToken
			s.config.VehicleTag = cfg.VehicleTag
			if cfg.PollIntervalSec >= 15 {
				s.config.PollIntervalSec = cfg.PollIntervalSec
			}
			if cfg.TariffEurKwh > 0 {
				s.config.TariffEurKwh = cfg.TariffEurKwh
			}
			s.config.BridgeEnabled = cfg.BridgeEnabled
			s.config.DirectEnabled = cfg.DirectEnabled
			if cfg.DirectExternalPort > 0 && cfg.DirectExternalPort <= 65535 {
				s.config.DirectExternalPort = cfg.DirectExternalPort
			}
			s.config.DirectPublicHost = cfg.DirectPublicHost
		}
	}
	if raw, err := os.ReadFile(s.dataPath); err == nil {
		var st StoreData
		if json.Unmarshal(raw, &st) == nil {
			s.data = st
		}
	}
}

func (s *Server) saveConfigLocked() {
	if s.memoryOnly {
		return
	}
	if raw, err := json.MarshalIndent(s.config, "", "  "); err == nil {
		_ = os.WriteFile(s.configPath, raw, 0600)
	}
}

func (s *Server) saveDataLocked() {
	if s.memoryOnly {
		return
	}
	if raw, err := json.MarshalIndent(s.data, "", "  "); err == nil {
		_ = os.WriteFile(s.dataPath, raw, 0600)
	}
}

// --- Internet Bridge (Cloudflare Quick Tunnel) ---

func (s *Server) findCloudflared() (string, error) {
	candidates := []string{"cloudflared"}
	if runtime.GOOS == "windows" {
		candidates = []string{"cloudflared.exe", "cloudflared"}
	}
	for _, name := range candidates {
		localPath := filepath.Join(s.baseDir, name)
		if info, err := os.Stat(localPath); err == nil && !info.IsDir() {
			return localPath, nil
		}
	}
	for _, name := range candidates {
		if found, err := exec.LookPath(name); err == nil {
			return found, nil
		}
	}
	return "", fmt.Errorf("cloudflared não encontrado (coloca cloudflared.exe na mesma pasta)")
}

func (s *Server) StartInternetBridge() {
	s.mu.Lock()
	if s.bridgeCancel != nil {
		s.bridgeCancel()
		s.bridgeCancel = nil
	}
	if !s.config.BridgeEnabled {
		s.bridgeURL = ""
		s.bridgeStatus = "Desligada"
		s.mu.Unlock()
		return
	}
	port := s.config.Port
	ctx, cancel := context.WithCancel(context.Background())
	s.bridgeCancel = cancel
	s.bridgeURL = ""
	s.bridgeStatus = "A ligar ponte via Internet..."
	s.mu.Unlock()

	binPath, err := s.findCloudflared()
	if err != nil {
		s.mu.Lock()
		s.bridgeStatus = "cloudflared.exe ausente — apenas Wi-Fi local"
		s.mu.Unlock()
		log.Printf("[Bridge] %v", err)
		return
	}

	go s.runBridgeLoop(ctx, binPath, port)
}

func (s *Server) StopInternetBridge() {
	s.mu.Lock()
	if s.bridgeCancel != nil {
		s.bridgeCancel()
		s.bridgeCancel = nil
	}
	s.bridgeURL = ""
	s.bridgeStatus = "Desligada"
	s.mu.Unlock()
}

func (s *Server) runBridgeLoop(ctx context.Context, binPath string, port int) {
	target := fmt.Sprintf("http://127.0.0.1:%d", port)
	for {
		if ctx.Err() != nil {
			return
		}
		cmd := exec.CommandContext(ctx, binPath, "tunnel", "--no-autoupdate", "--url", target)
		stdout, err1 := cmd.StdoutPipe()
		stderr, err2 := cmd.StderrPipe()
		if err1 != nil || err2 != nil {
			s.setBridgeStatus("Erro ao iniciar túnel")
			return
		}
		if err := cmd.Start(); err != nil {
			s.setBridgeStatus("Erro ao executar cloudflared: " + err.Error())
			log.Printf("[Bridge] erro ao iniciar: %v", err)
			return
		}

		var wg sync.WaitGroup
		scanPipe := func(r io.Reader) {
			defer wg.Done()
			scanner := bufio.NewScanner(r)
			buf := make([]byte, 0, 64*1024)
			scanner.Buffer(buf, 256*1024)
			for scanner.Scan() {
				line := scanner.Text()
				if match := tryCloudflareRegex.FindString(line); match != "" {
					s.onBridgeURLReady(match)
				}
			}
		}

		wg.Add(2)
		go scanPipe(stdout)
		go scanPipe(stderr)

		_ = cmd.Wait()
		wg.Wait()

		if ctx.Err() != nil {
			return
		}
		s.mu.Lock()
		s.bridgeURL = ""
		s.bridgeStatus = "A reconectar ponte via Internet..."
		s.mu.Unlock()
		select {
		case <-ctx.Done():
			return
		case <-time.After(5 * time.Second):
		}
	}
}

func (s *Server) onBridgeURLReady(publicURL string) {
	s.mu.Lock()
	changed := s.bridgeURL != publicURL
	s.bridgeURL = publicURL
	s.bridgeStatus = "Ativa (HTTPS via Internet)"
	pairCode := s.buildPairingCodeLocked(publicURL)
	s.mu.Unlock()

	if changed {
		fmt.Println("-------------------------------------------------------")
		fmt.Println("  PONTE INTERNET ATIVA (pronta para Android em 4G/5G)")
		fmt.Printf("  URL HTTPS: %s\n", publicURL)
		fmt.Printf("  Codigo 1-Clique (cola na App):\n  %s\n", pairCode)
		fmt.Println("-------------------------------------------------------")
	}
}

func (s *Server) setBridgeStatus(status string) {
	s.mu.Lock()
	s.bridgeStatus = status
	s.mu.Unlock()
}

func (s *Server) buildPairingCodeLocked(preferredURL string) string {
	payload := PairingPayload{
		URL:   preferredURL,
		Token: s.config.APIToken,
		CarID: 1,
	}
	raw, err := json.Marshal(payload)
	if err != nil {
		return ""
	}
	return "tm3bridge://" + base64.RawURLEncoding.EncodeToString(raw)
}

// --- Tesla Fleet API Poller ---

func regionBaseURL(region string) string {
	switch strings.ToUpper(strings.TrimSpace(region)) {
	case "NA":
		return "https://fleet-api.prd.na.vn.cloud.tesla.com"
	case "CN":
		return "https://fleet-api.prd.cn.vn.cloud.tesla.cn"
	default:
		return "https://fleet-api.prd.eu.vn.cloud.tesla.com"
	}
}

func (s *Server) PollTeslaFleet() error {
	s.mu.RLock()
	cfg := s.config
	s.mu.RUnlock()

	token := strings.TrimSpace(cfg.FleetToken)
	if token == "" {
		return fmt.Errorf("Tesla Fleet Access Token não configurado")
	}
	if !strings.HasPrefix(strings.ToLower(token), "bearer ") {
		token = "Bearer " + token
	}
	base := regionBaseURL(cfg.FleetRegion)

	req, err := http.NewRequest(http.MethodGet, base+"/api/1/vehicles", nil)
	if err != nil {
		return err
	}
	req.Header.Set("Authorization", token)
	resp, err := s.httpClient.Do(req)
	if err != nil {
		s.setError(err.Error())
		return err
	}
	defer resp.Body.Close()

	if resp.StatusCode != http.StatusOK {
		body, _ := io.ReadAll(io.LimitReader(resp.Body, 512))
		err := fmt.Errorf("Tesla Fleet HTTP %d: %s", resp.StatusCode, strings.TrimSpace(string(body)))
		s.setError(err.Error())
		return err
	}

	var list fleetVehiclesResp
	if err := json.NewDecoder(resp.Body).Decode(&list); err != nil {
		s.setError(err.Error())
		return err
	}
	if len(list.Response) == 0 {
		err := fmt.Errorf("nenhum veículo encontrado na conta Tesla")
		s.setError(err.Error())
		return err
	}

	target := list.Response[0]
	if tag := strings.TrimSpace(cfg.VehicleTag); tag != "" {
		for _, v := range list.Response {
			if strings.EqualFold(v.VIN, tag) || strconv.FormatInt(v.ID, 10) == tag {
				target = v
				break
			}
		}
	}

	if strings.EqualFold(target.State, "asleep") {
		s.mu.Lock()
		if target.DisplayName != "" {
			s.data.Status.DisplayName = target.DisplayName
		}
		s.data.Status.State = "asleep"
		s.data.LastSync = time.Now().Format("02 Jan 15:04:05")
		s.data.LastError = ""
		s.saveDataLocked()
		s.mu.Unlock()
		return nil
	}

	vehicleTag := target.VIN
	if vehicleTag == "" {
		vehicleTag = strconv.FormatInt(target.ID, 10)
	}

	dataReq, err := http.NewRequest(http.MethodGet, base+"/api/1/vehicles/"+vehicleTag+"/vehicle_data", nil)
	if err != nil {
		return err
	}
	dataReq.Header.Set("Authorization", token)
	dataResp, err := s.httpClient.Do(dataReq)
	if err != nil {
		s.setError(err.Error())
		return err
	}
	defer dataResp.Body.Close()

	if dataResp.StatusCode == http.StatusRequestTimeout {
		s.mu.Lock()
		s.data.Status.State = "asleep"
		s.data.LastSync = time.Now().Format("02 Jan 15:04:05")
		s.data.LastError = "Veículo a dormir (HTTP 408)"
		s.saveDataLocked()
		s.mu.Unlock()
		return nil
	}
	if dataResp.StatusCode != http.StatusOK {
		body, _ := io.ReadAll(io.LimitReader(dataResp.Body, 512))
		err := fmt.Errorf("vehicle_data HTTP %d: %s", dataResp.StatusCode, strings.TrimSpace(string(body)))
		s.setError(err.Error())
		return err
	}

	var vd fleetVehicleDataResp
	if err := json.NewDecoder(dataResp.Body).Decode(&vd); err != nil {
		s.setError(err.Error())
		return err
	}

	r := vd.Response
	odoKm := math.Round(r.VehicleState.Odometer*milesToKm*10) / 10
	rangeKm := math.Round(r.ChargeState.BatteryRange*milesToKm*10) / 10
	speedKmh := r.DriveState.Speed * milesToKm
	plugged := r.ChargeState.ChargingState != "" && !strings.EqualFold(r.ChargeState.ChargingState, "Disconnected")
	isCharging := strings.EqualFold(r.ChargeState.ChargingState, "Charging")
	isDriving := r.DriveState.ShiftState != "" && r.DriveState.ShiftState != "P"

	stateStr := "parked"
	switch {
	case isCharging:
		stateStr = "charging"
	case isDriving:
		stateStr = "driving"
	case strings.EqualFold(r.State, "online"):
		stateStr = "online"
	}

	version := strings.Split(strings.TrimSpace(r.VehicleState.CarVersion), " ")[0]
	now := time.Now()

	s.mu.Lock()
	defer s.mu.Unlock()

	if r.DisplayName != "" {
		s.data.Status.DisplayName = r.DisplayName
	}
	s.data.Status.State = stateStr
	if odoKm > 0 {
		s.data.Status.Odometer = odoKm
	}
	s.data.Status.CarStatus.SentryMode = r.VehicleState.SentryMode
	s.data.Status.BatteryDetails = TmBatteryDetails{
		BatteryLevel:       r.ChargeState.BatteryLevel,
		RatedBatteryRange:  rangeKm,
		UsableBatteryLevel: r.ChargeState.UsableBatteryLevel,
	}
	s.data.Status.ChargingDetails = TmChargingDetails{
		PluggedIn:      plugged,
		ChargeLimitSoc: r.ChargeState.ChargeLimitSoc,
	}
	s.data.Status.ClimateDetails = TmClimateDetails{
		ClimateOn:   r.ClimateState.IsClimateOn,
		InsideTemp:  r.ClimateState.InsideTemp,
		OutsideTemp: r.ClimateState.OutsideTemp,
	}
	if version != "" {
		s.data.Status.CarVersions.Version = version
	}

	// Automatic Drive Session Tracking
	if isDriving {
		if !s.data.ActiveDrive.Active {
			s.data.ActiveDrive = activeDriveTracker{
				Active:     true,
				StartedAt:  now,
				StartOdoKm: odoKm,
				StartSoc:   r.ChargeState.BatteryLevel,
			}
		}
		if speedKmh > s.data.ActiveDrive.MaxSpeedKmh {
			s.data.ActiveDrive.MaxSpeedKmh = speedKmh
		}
		s.data.ActiveDrive.TempSum += r.ClimateState.OutsideTemp
		s.data.ActiveDrive.TempSamples++
	} else if s.data.ActiveDrive.Active {
		dist := math.Max(0, odoKm-s.data.ActiveDrive.StartOdoKm)
		durMin := int(math.Max(1, math.Round(now.Sub(s.data.ActiveDrive.StartedAt).Minutes())))
		if dist >= 0.3 {
			avgSpd := dist / (float64(durMin) / 60.0)
			avgTemp := r.ClimateState.OutsideTemp
			if s.data.ActiveDrive.TempSamples > 0 {
				avgTemp = s.data.ActiveDrive.TempSum / float64(s.data.ActiveDrive.TempSamples)
			}
			item := TmDriveItem{
				StartAddress:   "Origem",
				EndAddress:     "Destino",
				StartDate:      s.data.ActiveDrive.StartedAt.Format("02 Jan · 15:04"),
				Distance:       math.Round(dist*10) / 10,
				DurationMin:    durMin,
				SpeedAvg:       math.Round(avgSpd*10) / 10,
				SpeedMax:       math.Round(s.data.ActiveDrive.MaxSpeedKmh*10) / 10,
				OutsideTempAvg: math.Round(avgTemp*10) / 10,
				BatteryDetails: TmDriveBattery{
					StartBatteryLevel: s.data.ActiveDrive.StartSoc,
					EndBatteryLevel:   r.ChargeState.BatteryLevel,
				},
			}
			s.mergeDrivesLocked([]TmDriveItem{item})
		}
		s.data.ActiveDrive = activeDriveTracker{}
	}

	// Automatic Charge Session Tracking
	if isCharging {
		if !s.data.ActiveCharge.Active {
			s.data.ActiveCharge = activeChargeTracker{
				Active:    true,
				StartedAt: now,
				StartSoc:  r.ChargeState.BatteryLevel,
			}
		}
		if r.ChargeState.ChargerPower > s.data.ActiveCharge.PeakKw {
			s.data.ActiveCharge.PeakKw = r.ChargeState.ChargerPower
		}
		if r.ChargeState.ChargeEnergyAdded > s.data.ActiveCharge.LastAdded {
			s.data.ActiveCharge.LastAdded = r.ChargeState.ChargeEnergyAdded
		}
		s.data.ActiveCharge.TempSum += r.ClimateState.OutsideTemp
		s.data.ActiveCharge.TempSamples++
	} else if s.data.ActiveCharge.Active {
		added := s.data.ActiveCharge.LastAdded
		if added >= 0.2 {
			durMin := int(math.Max(1, math.Round(now.Sub(s.data.ActiveCharge.StartedAt).Minutes())))
			used := math.Round(added*1.08*100) / 100
			avgTemp := r.ClimateState.OutsideTemp
			if s.data.ActiveCharge.TempSamples > 0 {
				avgTemp = s.data.ActiveCharge.TempSum / float64(s.data.ActiveCharge.TempSamples)
			}
			cost := math.Round(used*s.config.TariffEurKwh*100) / 100
			item := TmChargeItem{
				Address:           "Carregador",
				StartDate:         s.data.ActiveCharge.StartedAt.Format("02 Jan · 15:04"),
				ChargeEnergyAdded: math.Round(added*100) / 100,
				ChargeEnergyUsed:  used,
				DurationMin:       durMin,
				Cost:              cost,
				OutsideTempAvg:    math.Round(avgTemp*10) / 10,
				IsFastCharger:     s.data.ActiveCharge.PeakKw >= 30,
				BatteryDetails: TmChargeBattery{
					StartBatteryLevel: s.data.ActiveCharge.StartSoc,
					EndBatteryLevel:   r.ChargeState.BatteryLevel,
				},
			}
			s.mergeChargesLocked([]TmChargeItem{item})
		}
		s.data.ActiveCharge = activeChargeTracker{}
	}

	s.data.LastSync = now.Format("02 Jan 15:04:05")
	s.data.LastError = ""
	s.saveDataLocked()
	return nil
}

func driveDedupKey(d TmDriveItem) string {
	return fmt.Sprintf("%s|%.1f|%d|%d", strings.TrimSpace(d.StartDate), d.Distance, d.BatteryDetails.StartBatteryLevel, d.BatteryDetails.EndBatteryLevel)
}

func chargeDedupKey(c TmChargeItem) string {
	return fmt.Sprintf("%s|%.1f|%d|%d", strings.TrimSpace(c.StartDate), c.ChargeEnergyAdded, c.BatteryDetails.StartBatteryLevel, c.BatteryDetails.EndBatteryLevel)
}

func (s *Server) mergeDrivesLocked(incoming []TmDriveItem) int {
	existing := make(map[string]struct{}, len(s.data.Drives))
	for _, d := range s.data.Drives {
		existing[driveDedupKey(d)] = struct{}{}
	}
	added := 0
	for _, d := range incoming {
		if d.Distance <= 0 || strings.TrimSpace(d.StartDate) == "" {
			continue
		}
		k := driveDedupKey(d)
		if _, ok := existing[k]; !ok {
			existing[k] = struct{}{}
			s.data.Drives = append([]TmDriveItem{d}, s.data.Drives...)
			added++
		}
	}
	if len(s.data.Drives) > 200 {
		s.data.Drives = s.data.Drives[:200]
	}
	return added
}

func (s *Server) mergeChargesLocked(incoming []TmChargeItem) int {
	existing := make(map[string]struct{}, len(s.data.Charges))
	for _, c := range s.data.Charges {
		existing[chargeDedupKey(c)] = struct{}{}
	}
	added := 0
	for _, c := range incoming {
		if c.ChargeEnergyAdded <= 0 || strings.TrimSpace(c.StartDate) == "" {
			continue
		}
		k := chargeDedupKey(c)
		if _, ok := existing[k]; !ok {
			existing[k] = struct{}{}
			s.data.Charges = append([]TmChargeItem{c}, s.data.Charges...)
			added++
		}
	}
	if len(s.data.Charges) > 200 {
		s.data.Charges = s.data.Charges[:200]
	}
	return added
}

func (s *Server) setError(msg string) {
	s.mu.Lock()
	s.data.LastError = msg
	s.mu.Unlock()
}

func (s *Server) authorizeAPI(r *http.Request) bool {
	s.mu.RLock()
	expected := strings.TrimSpace(s.config.APIToken)
	s.mu.RUnlock()
	if expected == "" {
		return false
	}
	authHeader := strings.TrimSpace(r.Header.Get("Authorization"))
	if !strings.HasPrefix(authHeader, "Bearer ") {
		return false
	}
	got := strings.TrimSpace(strings.TrimPrefix(authHeader, "Bearer "))
	return subtle.ConstantTimeCompare([]byte(got), []byte(expected)) == 1
}

func isDirectLocalRequest(r *http.Request) bool {
	// Reject any request arriving via Cloudflare Tunnel or another reverse proxy
	if r.Header.Get("CF-Connecting-IP") != "" ||
		r.Header.Get("CF-Ray") != "" ||
		r.Header.Get("X-Forwarded-For") != "" ||
		r.Header.Get("X-Forwarded-Host") != "" ||
		r.Header.Get("X-Real-IP") != "" {
		return false
	}
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err != nil {
		host = r.RemoteAddr
	}
	ip := net.ParseIP(host)
	if ip == nil || !ip.IsLoopback() {
		return false
	}
	reqHost := r.Host
	if h, _, err := net.SplitHostPort(reqHost); err == nil {
		reqHost = h
	}
	reqHost = strings.ToLower(strings.Trim(reqHost, "[]"))
	return reqHost == "localhost" || reqHost == "127.0.0.1" || reqHost == "::1" || reqHost == ""
}

func (s *Server) Routes() http.Handler {
	mux := http.NewServeMux()

	mux.HandleFunc("/", s.handleWebUI)
	mux.HandleFunc("/ui/config", s.handleSaveConfig)
	mux.HandleFunc("/ui/sync", s.handleSyncNow)
	mux.HandleFunc("/ui/bridge", s.handleToggleBridge)
	mux.HandleFunc("/ui/direct", s.handleToggleDirect)
	mux.HandleFunc("/api/v1/cars/", s.handleTeslaMateAPI)
	mux.HandleFunc("/health", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		_, _ = w.Write([]byte(`{"status":"ok","app":"TM3voltmate-Server"}`))
	})

	return mux
}

func (s *Server) handleTeslaMateAPI(w http.ResponseWriter, r *http.Request) {
	if !s.authorizeAPI(r) {
		http.Error(w, `{"error":"unauthorized"}`, http.StatusUnauthorized)
		return
	}

	// Expected paths:
	// GET  /api/v1/cars/{id}/status
	// GET  /api/v1/cars/{id}/drives
	// GET  /api/v1/cars/{id}/charges
	// POST /api/v1/cars/{id}/sync   (bidirectional sync from Android app)
	trimmed := strings.TrimPrefix(r.URL.Path, "/api/v1/cars/")
	parts := strings.Split(strings.Trim(trimmed, "/"), "/")
	if len(parts) < 2 {
		http.NotFound(w, r)
		return
	}
	carID, err := strconv.Atoi(parts[0])
	if err != nil || carID < 1 {
		carID = 1
	}

	if parts[1] == "sync" {
		s.handleBidirectionalSync(w, r)
		return
	}

	if r.Method != http.MethodGet {
		http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
		return
	}

	w.Header().Set("Content-Type", "application/json")
	s.mu.RLock()
	defer s.mu.RUnlock()

	switch parts[1] {
	case "status":
		env := TmStatusEnvelope{
			Data: TmStatusData{
				Car: TmCarMeta{
					CarID:   carID,
					CarName: s.data.Status.DisplayName,
				},
				Status: s.data.Status,
			},
		}
		_ = json.NewEncoder(w).Encode(env)

	case "drives":
		limit := parseShowLimit(r.URL.Query().Get("show"), 20)
		items := s.data.Drives
		if len(items) > limit {
			items = items[:limit]
		}
		_ = json.NewEncoder(w).Encode(TmDrivesEnvelope{Data: TmDrivesData{Drives: items}})

	case "charges":
		limit := parseShowLimit(r.URL.Query().Get("show"), 20)
		items := s.data.Charges
		if len(items) > limit {
			items = items[:limit]
		}
		_ = json.NewEncoder(w).Encode(TmChargesEnvelope{Data: TmChargesData{Charges: items}})

	default:
		http.NotFound(w, r)
	}
}

func (s *Server) handleBidirectionalSync(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
		return
	}
	r.Body = http.MaxBytesReader(w, r.Body, 2<<20)
	var req BridgeSyncRequest
	if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
		http.Error(w, `{"error":"invalid_json"}`, http.StatusBadRequest)
		return
	}

	s.mu.Lock()
	if req.Status != nil {
		// Accept Android status when server has no live Fleet token or Android odometer is fresher
		hasFleet := strings.TrimSpace(s.config.FleetToken) != ""
		if !hasFleet || req.Status.Odometer >= s.data.Status.Odometer {
			if strings.TrimSpace(req.Status.DisplayName) != "" {
				s.data.Status.DisplayName = req.Status.DisplayName
			}
			if strings.TrimSpace(req.Status.State) != "" {
				s.data.Status.State = req.Status.State
			}
			if req.Status.Odometer > 0 {
				s.data.Status.Odometer = req.Status.Odometer
			}
			if req.Status.BatteryDetails.BatteryLevel >= 0 && req.Status.BatteryDetails.BatteryLevel <= 100 {
				s.data.Status.BatteryDetails = req.Status.BatteryDetails
			}
			if req.Status.ChargingDetails.ChargeLimitSoc >= 50 {
				s.data.Status.ChargingDetails = req.Status.ChargingDetails
			}
			s.data.Status.ClimateDetails = req.Status.ClimateDetails
			s.data.Status.CarStatus = req.Status.CarStatus
			if strings.TrimSpace(req.Status.CarVersions.Version) != "" {
				s.data.Status.CarVersions = req.Status.CarVersions
			}
		}
	}

	addedDrives := s.mergeDrivesLocked(req.Drives)
	addedCharges := s.mergeChargesLocked(req.Charges)
	s.data.LastAndroidSync = time.Now().Format("02 Jan 15:04:05")
	s.saveDataLocked()

	drivesCopy := make([]TmDriveItem, len(s.data.Drives))
	copy(drivesCopy, s.data.Drives)
	chargesCopy := make([]TmChargeItem, len(s.data.Charges))
	copy(chargesCopy, s.data.Charges)
	statusCopy := s.data.Status
	s.mu.Unlock()

	w.Header().Set("Content-Type", "application/json")
	_ = json.NewEncoder(w).Encode(BridgeSyncResponse{
		Status:       "ok",
		AddedDrives:  addedDrives,
		AddedCharges: addedCharges,
		ServerStatus: statusCopy,
		Drives:       drivesCopy,
		Charges:      chargesCopy,
	})
}

func parseShowLimit(raw string, fallback int) int {
	if n, err := strconv.Atoi(raw); err == nil && n > 0 && n <= 200 {
		return n
	}
	return fallback
}

func (s *Server) handleSaveConfig(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Redirect(w, r, "/", http.StatusSeeOther)
		return
	}
	if !isDirectLocalRequest(r) {
		http.Error(w, "A configuração só pode ser alterada localmente no PC (localhost).", http.StatusForbidden)
		return
	}
	if err := r.ParseForm(); err != nil {
		http.Error(w, "Formulário inválido", http.StatusBadRequest)
		return
	}

	s.mu.Lock()
	if reg := strings.TrimSpace(r.FormValue("fleet_region")); reg != "" {
		s.config.FleetRegion = reg
	}
	if tok := strings.TrimSpace(r.FormValue("fleet_token")); tok != "" {
		s.config.FleetToken = tok
	}
	s.config.VehicleTag = strings.TrimSpace(r.FormValue("vehicle_tag"))
	if sec, err := strconv.Atoi(strings.TrimSpace(r.FormValue("poll_interval_sec"))); err == nil && sec >= 15 {
		s.config.PollIntervalSec = sec
	}
	if rate, err := strconv.ParseFloat(strings.ReplaceAll(strings.TrimSpace(r.FormValue("tariff_eur_kwh")), ",", "."), 64); err == nil && rate >= 0 {
		s.config.TariffEurKwh = rate
	}
	s.saveConfigLocked()
	s.mu.Unlock()

	go func() {
		_ = s.PollTeslaFleet()
	}()

	http.Redirect(w, r, "/", http.StatusSeeOther)
}

func (s *Server) handleSyncNow(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Redirect(w, r, "/", http.StatusSeeOther)
		return
	}
	if !isDirectLocalRequest(r) {
		http.Error(w, "Forbidden", http.StatusForbidden)
		return
	}
	_ = s.PollTeslaFleet()
	http.Redirect(w, r, "/", http.StatusSeeOther)
}

func (s *Server) handleToggleBridge(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Redirect(w, r, "/", http.StatusSeeOther)
		return
	}
	if !isDirectLocalRequest(r) {
		http.Error(w, "Forbidden", http.StatusForbidden)
		return
	}
	action := r.FormValue("action")
	s.mu.Lock()
	switch action {
	case "stop":
		s.config.BridgeEnabled = false
		s.saveConfigLocked()
		s.mu.Unlock()
		s.StopInternetBridge()
	default:
		s.config.BridgeEnabled = true
		s.saveConfigLocked()
		s.mu.Unlock()
		s.StartInternetBridge()
	}
	http.Redirect(w, r, "/", http.StatusSeeOther)
}

func (s *Server) handleToggleDirect(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Redirect(w, r, "/", http.StatusSeeOther)
		return
	}
	if !isDirectLocalRequest(r) {
		http.Error(w, "Forbidden", http.StatusForbidden)
		return
	}
	_ = r.ParseForm()
	action := r.FormValue("action")

	s.mu.Lock()
	if extPort, err := strconv.Atoi(strings.TrimSpace(r.FormValue("direct_external_port"))); err == nil && extPort > 0 && extPort <= 65535 {
		s.config.DirectExternalPort = extPort
	}
	if host := strings.TrimSpace(r.FormValue("direct_public_host")); host != "" || action == "start" {
		s.config.DirectPublicHost = host
	}
	switch action {
	case "stop":
		s.config.DirectEnabled = false
		s.saveConfigLocked()
		s.mu.Unlock()
		s.DisableDirectAccess()
	default:
		s.config.DirectEnabled = true
		s.saveConfigLocked()
		s.mu.Unlock()
		s.EnableDirectAccess()
	}
	http.Redirect(w, r, "/", http.StatusSeeOther)
}

var publicBridgeHTML = `<!doctype html>
<html lang="pt"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>TM3voltmate Bridge</title>
<style>body{margin:0;font-family:system-ui,sans-serif;background:#0B1117;color:#F2F7FC;display:flex;min-height:100vh;align-items:center;justify-content:center}
.box{background:#131C26;border:1px solid #243446;border-radius:16px;padding:24px;max-width:440px;text-align:center}
h1{color:#00E5FF;margin:0 0 8px;font-size:22px}p{color:#93A6BC;font-size:14px;line-height:1.5}</style>
</head><body><div class="box"><h1>TM3voltmate Internet Bridge</h1>
<p>Ponte HTTPS ativa e protegida por Bearer Token.<br>Usa a app Android <strong>TM3voltmate</strong> para sincronizar com este servidor Windows.</p>
</div></body></html>`

var uiTmpl = template.Must(template.New("ui").Parse(`<!doctype html>
<html lang="pt">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1" />
{{if .BridgeConnecting}}<meta http-equiv="refresh" content="3" />{{end}}
<title>TM3voltmate Server (Windows)</title>
<style>
  body { margin:0; font-family: 'Segoe UI', system-ui, sans-serif; background:#0B1117; color:#F2F7FC; }
  .wrap { max-width:900px; margin:0 auto; padding:24px 16px; }
  h1 { margin:0 0 4px; color:#00E5FF; font-size:26px; }
  .sub { color:#93A6BC; font-size:13px; margin-bottom:20px; }
  .grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(260px,1fr)); gap:14px; margin-bottom:16px; }
  .card { background:#131C26; border:1px solid #243446; border-radius:16px; padding:18px; margin-bottom:14px; }
  .card.bridge { border-color:#00E676; }
  .label { color:#93A6BC; font-size:12px; text-transform:uppercase; letter-spacing:0.5px; }
  .val { font-family: Consolas, monospace; font-size:22px; font-weight:700; margin-top:4px; }
  .mono { font-family: Consolas, monospace; background:#070B10; padding:8px 10px; border-radius:8px; border:1px solid #243446; word-break:break-all; font-size:13px; color:#00E676; margin-top:4px; }
  input, select { width:100%; box-sizing:border-box; padding:10px; border-radius:10px; border:1px solid #243446; background:#070B10; color:#F2F7FC; margin-top:4px; margin-bottom:12px; }
  button { background:#00E5FF; color:#070B10; font-weight:700; border:none; border-radius:10px; padding:10px 16px; cursor:pointer; }
  button.sec { background:#00E676; }
  button.warn { background:#FF5252; color:#fff; }
  .err { background:#3D1318; border:1px solid #FF5252; color:#FF9A9A; padding:10px 12px; border-radius:10px; margin-bottom:14px; font-size:13px; }
  .pill { display:inline-block; padding:4px 10px; border-radius:99px; background:#093442; color:#00E5FF; font-size:12px; font-weight:600; }
  .pill.ok { background:#0B3B24; color:#00E676; }
  .row { display:flex; gap:10px; align-items:center; flex-wrap:wrap; margin-top:10px; }
</style>
</head>
<body>
<div class="wrap">
  <h1>TM3voltmate Server</h1>
  <div class="sub">Servidor nativo Windows 11 · Modo: {{if .MemoryOnly}}Apenas RAM (--memory-only){{else}}RAM + backup local JSON{{end}} · Fleet Sync: {{if .Data.LastSync}}{{.Data.LastSync}}{{else}}—{{end}} · App Android Sync: {{if .Data.LastAndroidSync}}{{.Data.LastAndroidSync}}{{else}}—{{end}}</div>

  {{if .Data.LastError}}<div class="err">Erro Tesla Fleet: {{.Data.LastError}}</div>{{end}}

  <div class="card bridge">
    <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px;margin-bottom:10px">
      <div>
        <div class="label">Ponte Internet (Sincronização Windows ↔ Android em qualquer rede 4G/5G/Wi-Fi)</div>
        <div style="margin-top:6px"><span class="pill {{if .BridgeURL}}ok{{end}}">{{.BridgeStatus}}</span></div>
      </div>
      <div class="row" style="margin-top:0">
        {{if .Config.BridgeEnabled}}
          <form method="post" action="/ui/bridge"><input type="hidden" name="action" value="restart"/><button type="submit">Reiniciar Ponte</button></form>
          <form method="post" action="/ui/bridge"><input type="hidden" name="action" value="stop"/><button type="submit" class="warn">Desligar</button></form>
        {{else}}
          <form method="post" action="/ui/bridge"><input type="hidden" name="action" value="start"/><button type="submit" class="sec">Ativar Ponte Internet</button></form>
        {{end}}
      </div>
    </div>

    <div style="margin-bottom:10px">
      <strong>Código de Ponte 1-Clique (cola na app Android em Config → Servidor Windows):</strong>
      <div id="pairCode" class="mono">{{.PairingCode}}</div>
      <div class="row">
        <button type="button" class="sec" onclick="navigator.clipboard.writeText(document.getElementById('pairCode').innerText);this.innerText='Copiado!'">Copiar Código de Ponte</button>
      </div>
    </div>

    {{if .BridgeURL}}
    <div style="margin-bottom:8px"><strong>URL Ponte Internet (HTTPS):</strong><div class="mono">{{.BridgeURL}}</div></div>
    {{end}}
    <div style="margin-bottom:8px"><strong>URL Rede Local (Wi-Fi):</strong><div class="mono">{{.LanURL}}</div></div>
    <div><strong>API Token (Bearer):</strong><div class="mono">{{.Config.APIToken}}</div></div>
  </div>

  <div class="card">
    <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:8px;margin-bottom:10px">
      <div>
        <div class="label">Acesso Direto (Abertura de Porta TCP na Firewall &amp; Router UPnP — Opção sem Túnel)</div>
        <div style="margin-top:6px"><span class="pill {{if .Direct.Enabled}}ok{{end}}">{{if .Direct.Enabled}}Ativo (Porta TCP {{.Direct.ExternalPort}}){{else}}Desativado{{end}}</span></div>
      </div>
      <div class="row" style="margin-top:0">
        {{if .Config.DirectEnabled}}
          <form method="post" action="/ui/direct"><input type="hidden" name="action" value="stop"/><button type="submit" class="warn">Fechar Porta / Desativar</button></form>
        {{end}}
      </div>
    </div>

    <form method="post" action="/ui/direct">
      <input type="hidden" name="action" value="start"/>
      <div class="grid">
        <div>
          <label class="label">Porta Externa TCP (ex. 8080)</label>
          <input type="number" name="direct_external_port" value="{{.Config.DirectExternalPort}}" min="1" max="65535" />
        </div>
        <div>
          <label class="label">IP Público ou DDNS (opcional — vazio deteta IP automático)</label>
          <input type="text" name="direct_public_host" value="{{.Config.DirectPublicHost}}" placeholder="Ex: meucarro.duckdns.org ou vazio" />
        </div>
      </div>
      <button type="submit" class="sec">{{if .Config.DirectEnabled}}Atualizar &amp; Reabrir Portos{{else}}Ativar Acesso Direto &amp; Abrir Portos{{end}}</button>
    </form>

    {{if .Direct.Enabled}}
    <div style="margin-top:12px;font-size:13px;color:#93A6BC">
      <div><strong>Firewall Windows:</strong> {{.Direct.FirewallStatus}}</div>
      <div style="margin-top:4px"><strong>Router (UPnP):</strong> {{.Direct.RouterUPnPState}}</div>
    </div>
    {{if .Direct.DirectURL}}
    <div style="margin-top:10px"><strong>URL de Acesso Direto:</strong><div class="mono">{{.Direct.DirectURL}}</div></div>
    <div style="margin-top:10px">
      <strong>Código de Acesso Direto 1-Clique (cola na App Android):</strong>
      <div id="directPairCode" class="mono">{{.DirectPairingCode}}</div>
      <div class="row">
        <button type="button" class="sec" onclick="navigator.clipboard.writeText(document.getElementById('directPairCode').innerText);this.innerText='Copiado!'">Copiar Código Direto</button>
      </div>
    </div>
    {{end}}
    {{end}}
  </div>

  <div class="grid">
    <div class="card">
      <div class="label">Veículo &amp; Estado</div>
      <div class="val">{{.Data.Status.DisplayName}}</div>
      <div style="margin-top:8px"><span class="pill">{{.Data.Status.State}}</span> · v{{.Data.Status.CarVersions.Version}}</div>
    </div>
    <div class="card">
      <div class="label">Bateria &amp; Autonomia</div>
      <div class="val">{{.Data.Status.BatteryDetails.BatteryLevel}}% · {{printf "%.0f" .Data.Status.BatteryDetails.RatedBatteryRange}} km</div>
      <div style="margin-top:8px;color:#93A6BC;font-size:13px">Odómetro: {{printf "%.0f" .Data.Status.Odometer}} km · Limite: {{.Data.Status.ChargingDetails.ChargeLimitSoc}}%</div>
    </div>
    <div class="card">
      <div class="label">Sessões Sincronizadas</div>
      <div class="val">{{len .Data.Drives}} viagens · {{len .Data.Charges}} cargas</div>
      <form method="post" action="/ui/sync" style="margin-top:10px">
        <button type="submit" class="sec">Sincronizar Tesla Agora</button>
      </form>
    </div>
  </div>

  <div class="card">
    <div class="label" style="margin-bottom:10px">Ligação Tesla Fleet API (guardado localmente)</div>
    <form method="post" action="/ui/config">
      <label class="label">Região Tesla Fleet</label>
      <select name="fleet_region">
        <option value="EU" {{if eq .Config.FleetRegion "EU"}}selected{{end}}>Europa / EMEA (EU)</option>
        <option value="NA" {{if eq .Config.FleetRegion "NA"}}selected{{end}}>América / APAC (NA)</option>
        <option value="CN" {{if eq .Config.FleetRegion "CN"}}selected{{end}}>China (CN)</option>
      </select>
      <label class="label">Tesla Fleet OAuth Access Token {{if .HasFleetToken}}(já configurado — deixa vazio para manter){{end}}</label>
      <input type="password" name="fleet_token" placeholder="Cola aqui o Bearer token OAuth da Tesla Fleet API" />
      <label class="label">VIN ou Vehicle ID (opcional — vazio deteta o 1.º carro)</label>
      <input type="text" name="vehicle_tag" value="{{.Config.VehicleTag}}" placeholder="Ex: 5YJ3E7EB..." />
      <div class="grid">
        <div>
          <label class="label">Intervalo de Polling (segundos, mín. 15)</label>
          <input type="number" name="poll_interval_sec" value="{{.Config.PollIntervalSec}}" min="15" />
        </div>
        <div>
          <label class="label">Tarifa base (€/kWh)</label>
          <input type="text" name="tariff_eur_kwh" value="{{printf "%.2f" .Config.TariffEurKwh}}" />
        </div>
      </div>
      <button type="submit">Guardar &amp; Testar Ligação</button>
    </form>
  </div>
</div>
</body>
</html>`))

func (s *Server) handleWebUI(w http.ResponseWriter, r *http.Request) {
	if r.URL.Path != "/" {
		http.NotFound(w, r)
		return
	}
	if !isDirectLocalRequest(r) {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		_, _ = w.Write([]byte(publicBridgeHTML))
		return
	}

	s.mu.RLock()
	lanURL := fmt.Sprintf("http://%s:%d", detectLanIP(), s.config.Port)
	preferred := lanURL
	if s.bridgeURL != "" {
		preferred = s.bridgeURL
	} else if s.direct.Enabled && s.direct.DirectURL != "" {
		preferred = s.direct.DirectURL
	}
	directPair := ""
	if s.direct.Enabled && s.direct.DirectURL != "" {
		directPair = s.buildPairingCodeLocked(s.direct.DirectURL)
	}
	vm := struct {
		Config            Config
		Data              StoreData
		LanURL            string
		BridgeURL         string
		BridgeStatus      string
		BridgeConnecting  bool
		PairingCode       string
		Direct            DirectAccessState
		DirectPairingCode string
		MemoryOnly        bool
		HasFleetToken     bool
	}{
		Config:            s.config,
		Data:              s.data,
		LanURL:            lanURL,
		BridgeURL:         s.bridgeURL,
		BridgeStatus:      s.bridgeStatus,
		BridgeConnecting:  (s.config.BridgeEnabled && s.bridgeURL == "" && strings.Contains(s.bridgeStatus, "A ")) || (s.config.DirectEnabled && s.direct.DirectURL == ""),
		PairingCode:       s.buildPairingCodeLocked(preferred),
		Direct:            s.direct,
		DirectPairingCode: directPair,
		MemoryOnly:        s.memoryOnly,
		HasFleetToken:     strings.TrimSpace(s.config.FleetToken) != "",
	}
	s.mu.RUnlock()

	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	_ = uiTmpl.Execute(w, vm)
}

func detectLanIP() string {
	ifaces, err := net.Interfaces()
	if err != nil {
		return "localhost"
	}
	for _, iface := range ifaces {
		if iface.Flags&net.FlagUp == 0 || iface.Flags&net.FlagLoopback != 0 {
			continue
		}
		addrs, err := iface.Addrs()
		if err != nil {
			continue
		}
		for _, a := range addrs {
			if ipNet, ok := a.(*net.IPNet); ok {
				if ip4 := ipNet.IP.To4(); ip4 != nil && !ip4.IsLinkLocalUnicast() {
					return ip4.String()
				}
			}
		}
	}
	return "localhost"
}

func (s *Server) startPoller() {
	go func() {
		for {
			s.mu.RLock()
			interval := s.config.PollIntervalSec
			hasToken := strings.TrimSpace(s.config.FleetToken) != ""
			s.mu.RUnlock()

			if interval < 15 {
				interval = 60
			}
			if hasToken {
				if err := s.PollTeslaFleet(); err != nil {
					log.Printf("[Poll] %v", err)
				}
			}
			time.Sleep(time.Duration(interval) * time.Second)
		}
	}()
}

func main() {
	port := flag.Int("port", 8080, "Porta HTTP do servidor")
	memoryOnly := flag.Bool("memory-only", false, "Correr 100% em memoria RAM sem gravar ficheiros JSON no disco")
	bridge := flag.Bool("bridge", true, "Abrir automaticamente ponte HTTPS via Internet (cloudflared)")
	direct := flag.Bool("direct", false, "Ativar acesso direto abrindo porta TCP na Firewall Windows e router UPnP")
	flag.Parse()

	exePath, err := os.Executable()
	baseDir := "."
	if err == nil {
		baseDir = filepath.Dir(exePath)
	}

	srv := NewServer(baseDir, *port, *memoryOnly, *bridge, *direct)
	srv.startPoller()
	if srv.config.BridgeEnabled {
		srv.StartInternetBridge()
		defer srv.StopInternetBridge()
	}
	if srv.config.DirectEnabled {
		srv.EnableDirectAccess()
		defer srv.DisableDirectAccess()
	}

	lanIP := detectLanIP()
	addr := fmt.Sprintf("0.0.0.0:%d", srv.config.Port)

	fmt.Println("=======================================================")
	fmt.Println("  TM3voltmate Server (Windows Native + Ponte / Direto)")
	fmt.Println("=======================================================")
	fmt.Printf("  Painel Local:  http://localhost:%d\n", srv.config.Port)
	fmt.Printf("  URL Wi-Fi LAN: http://%s:%d\n", lanIP, srv.config.Port)
	fmt.Printf("  API Token:     %s\n", srv.config.APIToken)
	fmt.Printf("  Car ID:        1\n")
	if *memoryOnly {
		fmt.Println("  Armazenamento: 100% em memoria RAM (--memory-only)")
	} else {
		fmt.Printf("  Armazenamento: RAM + JSON em %s\n", baseDir)
	}
	fmt.Println("=======================================================")
	fmt.Println("Abre http://localhost:8080 para gerir Ponte Internet ou Acesso Direto (portos).")

	log.Fatal(http.ListenAndServe(addr, srv.Routes()))
}
