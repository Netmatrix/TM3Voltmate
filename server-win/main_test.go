package main

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestAPIEndpointsAndBidirectionalSync(t *testing.T) {
	srv := NewServer(t.TempDir(), 8080, true, false, false)
	handler := srv.Routes()

	// 1. Unauthorized API call must fail with 401
	req := httptest.NewRequest(http.MethodGet, "/api/v1/cars/1/status", nil)
	rr := httptest.NewRecorder()
	handler.ServeHTTP(rr, req)
	if rr.Code != http.StatusUnauthorized {
		t.Fatalf("expected 401 without token, got %d", rr.Code)
	}

	// 2. Proxied request to / must NOT leak API token
	proxied := httptest.NewRequest(http.MethodGet, "/", nil)
	proxied.Header.Set("CF-Connecting-IP", "203.0.113.10")
	rrProxy := httptest.NewRecorder()
	handler.ServeHTTP(rrProxy, proxied)
	if rrProxy.Code != http.StatusOK {
		t.Fatalf("expected 200 for public bridge page, got %d", rrProxy.Code)
	}
	if bytes.Contains(rrProxy.Body.Bytes(), []byte(srv.config.APIToken)) {
		t.Fatalf("API token must never be exposed on proxied internet requests")
	}

	// 3. Proxied POST to /ui/config and /ui/direct must be forbidden
	cfgReq := httptest.NewRequest(http.MethodPost, "/ui/config", nil)
	cfgReq.Header.Set("CF-Ray", "test-ray")
	rrCfg := httptest.NewRecorder()
	handler.ServeHTTP(rrCfg, cfgReq)
	if rrCfg.Code != http.StatusForbidden {
		t.Fatalf("expected 403 for proxied config change, got %d", rrCfg.Code)
	}

	dirReq := httptest.NewRequest(http.MethodPost, "/ui/direct", nil)
	dirReq.RemoteAddr = "203.0.113.50:54321"
	rrDir := httptest.NewRecorder()
	handler.ServeHTTP(rrDir, dirReq)
	if rrDir.Code != http.StatusForbidden {
		t.Fatalf("expected 403 for remote /ui/direct toggle, got %d", rrDir.Code)
	}

	// 4. Authorized GET /status succeeds
	authHeader := "Bearer " + srv.config.APIToken
	req2 := httptest.NewRequest(http.MethodGet, "/api/v1/cars/1/status", nil)
	req2.Header.Set("Authorization", authHeader)
	rr2 := httptest.NewRecorder()
	handler.ServeHTTP(rr2, req2)
	if rr2.Code != http.StatusOK {
		t.Fatalf("expected 200 with valid token, got %d", rr2.Code)
	}

	// 5. Bidirectional sync POST /api/v1/cars/1/sync merges Android drives & charges
	syncPayload := BridgeSyncRequest{
		Status: &TmCarStatus{
			DisplayName: "TM3 Long Range",
			State:       "parked",
			Odometer:    42500.5,
			BatteryDetails: TmBatteryDetails{
				BatteryLevel:      78,
				RatedBatteryRange: 430.0,
			},
			ChargingDetails: TmChargingDetails{
				ChargeLimitSoc: 80,
			},
		},
		Drives: []TmDriveItem{
			{
				StartAddress:   "Lisboa",
				EndAddress:     "Porto",
				StartDate:      "07 Dez · 09:00",
				Distance:       312.4,
				DurationMin:    185,
				SpeedAvg:       101.3,
				SpeedMax:       128.0,
				OutsideTempAvg: 17.5,
				BatteryDetails: TmDriveBattery{StartBatteryLevel: 95, EndBatteryLevel: 24},
			},
		},
		Charges: []TmChargeItem{
			{
				Address:           "Supercharger Fátima",
				StartDate:         "07 Dez · 12:15",
				ChargeEnergyAdded: 48.2,
				ChargeEnergyUsed:  51.0,
				DurationMin:       28,
				Cost:              18.36,
				OutsideTempAvg:    18.0,
				IsFastCharger:     true,
				BatteryDetails:    TmChargeBattery{StartBatteryLevel: 24, EndBatteryLevel: 85},
			},
		},
	}
	rawBody, _ := json.Marshal(syncPayload)
	syncReq := httptest.NewRequest(http.MethodPost, "/api/v1/cars/1/sync", bytes.NewReader(rawBody))
	syncReq.Header.Set("Authorization", authHeader)
	syncReq.Header.Set("Content-Type", "application/json")
	rrSync := httptest.NewRecorder()
	handler.ServeHTTP(rrSync, syncReq)
	if rrSync.Code != http.StatusOK {
		t.Fatalf("expected 200 on bidirectional sync, got %d: %s", rrSync.Code, rrSync.Body.String())
	}

	var syncResp BridgeSyncResponse
	if err := json.Unmarshal(rrSync.Body.Bytes(), &syncResp); err != nil {
		t.Fatalf("invalid sync response JSON: %v", err)
	}
	if syncResp.AddedDrives != 1 || syncResp.AddedCharges != 1 {
		t.Fatalf("expected 1 drive & 1 charge added, got %d and %d", syncResp.AddedDrives, syncResp.AddedCharges)
	}
	if syncResp.ServerStatus.Odometer != 42500.5 {
		t.Fatalf("expected updated odometer 42500.5, got %v", syncResp.ServerStatus.Odometer)
	}

	// 6. Repeat same sync -> deduplication prevents duplicates
	syncReq2 := httptest.NewRequest(http.MethodPost, "/api/v1/cars/1/sync", bytes.NewReader(rawBody))
	syncReq2.Header.Set("Authorization", authHeader)
	rrSync2 := httptest.NewRecorder()
	handler.ServeHTTP(rrSync2, syncReq2)
	var syncResp2 BridgeSyncResponse
	_ = json.Unmarshal(rrSync2.Body.Bytes(), &syncResp2)
	if syncResp2.AddedDrives != 0 || syncResp2.AddedCharges != 0 {
		t.Fatalf("expected 0 duplicates on repeat sync, got %d drives, %d charges", syncResp2.AddedDrives, syncResp2.AddedCharges)
	}
}
