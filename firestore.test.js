const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_runner_1";
const BOB_UID = "bob_runner_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    displayName: "NeonRunner",
    highScore: 0,
    totalCoins: 100,
    totalDistanceMeters: 0,
    totalRuns: 0,
    selectedRunnerId: "bolt",
    selectedBoardId: "cyan_blade",
    unlockedRunners: ["bolt"],
    unlockedBoards: ["cyan_blade"],
    magnetLevel: 1,
    jetpackLevel: 1,
    multiplierLevel: 1,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validRunPayload(uid, overrides = {}) {
  return {
    userId: uid,
    score: 2450,
    distanceMeters: 480,
    coinsCollected: 37,
    runnerId: "bolt",
    boardId: "cyan_blade",
    maxCombo: 12,
    createdAt: new Date(Date.now() - 1000),
    ...overrides,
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

test("Unauthenticated user cannot read or write profiles or runs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("runs").get()
  );
});

test("Owner can create profile and execute action-scoped partial updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID)));
  await assertSucceeds(profileRef.get());

  // Action 1: Record completed run stats
  await assertSucceeds(
    profileRef.update({
      highScore: 5200,
      totalCoins: 185,
      totalDistanceMeters: 840,
      totalRuns: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Unlock and equip runner/board
  await assertSucceeds(
    profileRef.update({
      totalCoins: 35,
      selectedRunnerId: "nova",
      unlockedRunners: ["bolt", "nova"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Action 3: Upgrade power-up
  await assertSucceeds(
    profileRef.update({
      totalCoins: 10,
      magnetLevel: 2,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Shadow updates, ghost fields, immutable mutation, and invalid enums are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID)));

  // Reject immutable createdAt mutation
  await assertFails(
    profileRef.update({
      highScore: 9999,
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject ghost field
  await assertFails(
    profileRef.update({
      highScore: 9999,
      isAdmin: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject invalid runner ID
  await assertFails(
    profileRef.update({
      selectedRunnerId: "hacker_skin",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject future timestamp
  await assertFails(
    profileRef.update({
      highScore: 9999,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user access is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validProfilePayload(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("runs")
      .doc("run_1")
      .set(validRunPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      totalCoins: 99999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("runs").get()
  );
});

test("Owner can create and list runs under their subcollection, and updates are blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID)));

  const runRef = profileRef.collection("runs").doc("run_101");
  await assertSucceeds(runRef.set(validRunPayload(ALICE_UID)));
  await assertSucceeds(
    profileRef.collection("runs").orderBy("createdAt", "desc").limit(10).get()
  );

  // Run records are immutable once recorded
  await assertFails(runRef.update({ score: 999999 }));

  // Reject @DocumentId `id` field inside payload
  await assertFails(
    profileRef.collection("runs").doc("run_102").set({
      id: "run_102",
      ...validRunPayload(ALICE_UID),
    })
  );
});
