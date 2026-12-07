const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ev_owner";
const BOB_UID = "bob_other_user";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

function makeVehicle(uid) {
  const ts = nowPast(5000);
  return {
    userId: uid,
    name: "Model 3 LR",
    model: "Model 3",
    trim: "Long Range AWD 75kWh",
    originalCapacityKwh: 75.0,
    currentCapacityKwh: 71.8,
    originalRangeKm: 560.0,
    ratedEfficiencyWhKm: 138.0,
    odometerKm: 42350.5,
    batteryLevel: 76,
    chargeLimitSoc: 80,
    ratedRangeKm: 408.0,
    state: "PARKED",
    softwareVersion: "2026.2.6",
    insideTempC: 21.5,
    outsideTempC: 16.0,
    sentryActive: false,
    climateActive: false,
    pluggedIn: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeDrive(uid, vehicleId) {
  const ts = nowPast(5000);
  return {
    userId: uid,
    vehicleId,
    startAddress: "Lisboa - Parque das Nações",
    endAddress: "Cascais - Marina",
    dateLabel: "07 Dez · 09:15",
    distanceKm: 34.8,
    durationMin: 36,
    startBattery: 80,
    endBattery: 72,
    energyUsedKwh: 5.1,
    efficiencyWhKm: 146.5,
    avgSpeedKmh: 58.0,
    maxSpeedKmh: 118.0,
    outsideTempC: 17.5,
    elevationGainM: 140,
    estimatedCost: 0.92,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeCharge(uid, vehicleId) {
  const ts = nowPast(5000);
  return {
    userId: uid,
    vehicleId,
    locationName: "Casa (Wall Connector)",
    dateLabel: "06 Dez · 23:00",
    chargerType: "AC",
    startBattery: 32,
    endBattery: 80,
    energyAddedKwh: 34.5,
    energyUsedKwh: 37.2,
    peakPowerKw: 11.0,
    durationMin: 215,
    costPerKwh: 0.14,
    totalCost: 5.21,
    outsideTempC: 13.0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeBatteryLog(uid, vehicleId) {
  const ts = nowPast(5000);
  return {
    userId: uid,
    vehicleId,
    dateLabel: "07 Dez 2026",
    odometerKm: 42350.5,
    usableCapacityKwh: 71.8,
    projectedRangeKm: 536.0,
    sohPercent: 95.7,
    vampireDrainPctPerDay: 0.6,
    notes: "Calibração BMS após carga 100%",
    createdAt: ts,
    updatedAt: ts,
  };
}

function makeGeofence(uid) {
  const ts = nowPast(5000);
  return {
    userId: uid,
    name: "Casa",
    category: "HOME",
    costPerKwh: 0.14,
    fixedFee: 0.0,
    radiusMeters: 50,
    address: "Rua da Liberdade, Lisboa",
    createdAt: ts,
    updatedAt: ts,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("vehicles").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v1").set(makeVehicle(ALICE_UID))
  );
});

test("Owner can create, list, update, and delete vehicle, drive, charge, batteryLog, and geofence", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Carlos",
      email: "carlos@example.com",
      currency: "EUR",
      distanceUnit: "km",
      activeVehicleId: "v1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v1").set(makeVehicle(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v1").update({
      batteryLevel: 82,
      ratedRangeKm: 440.0,
      state: "CHARGING",
      updatedAt: nowPast(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("drives").doc("d1").set(makeDrive(ALICE_UID, "v1"))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("drives").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("charges").doc("c1").set(makeCharge(ALICE_UID, "v1"))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("charges").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("batteryLogs").doc("b1").set(makeBatteryLog(ALICE_UID, "v1"))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("batteryLogs").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("geofences").doc("g1").set(makeGeofence(ALICE_UID))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("geofences").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("geofences").doc("g1").delete()
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's telemetry", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("vehicles").doc("v1").set(makeVehicle(ALICE_UID));
    await db.collection("users").doc(ALICE_UID).collection("charges").doc("c1").set(makeCharge(ALICE_UID, "v1"));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("vehicles").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v1").update({
      batteryLevel: 10,
      updatedAt: nowPast(1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("charges").doc("c1").delete());
});

test("Shadow fields, @DocumentId key injection, future timestamps, and immutable createdAt mutations are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Ghost field injection
  const withGhost = { ...makeVehicle(ALICE_UID), isAdmin: true };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("v_ghost").set(withGhost)
  );

  // @DocumentId 'id' field injection forbidden
  const withId = { ...makeDrive(ALICE_UID, "v1"), id: "d_bad" };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("drives").doc("d_bad").set(withId)
  );

  // Future timestamp rejected
  const futureCharge = {
    ...makeCharge(ALICE_UID, "v1"),
    createdAt: new Date(Date.now() + 120000),
  };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("charges").doc("c_future").set(futureCharge)
  );

  // Immutable createdAt mutation rejected
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("geofences").doc("g_immut").set(makeGeofence(ALICE_UID))
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("geofences").doc("g_immut").update({
      createdAt: nowPast(500),
      updatedAt: nowPast(500),
    })
  );

  // Invalid enum rejected
  const badCharger = { ...makeCharge(ALICE_UID, "v1"), chargerType: "HYDROGEN" };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("charges").doc("c_enum").set(badCharger)
  );
});
