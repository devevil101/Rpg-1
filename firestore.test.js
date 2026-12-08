const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validSavePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    heroName: "Aldric",
    level: 1,
    xp: 0,
    xpToNext: 100,
    hp: 120,
    maxHp: 120,
    mp: 60,
    maxMp: 60,
    gold: 0,
    enemiesDefeated: 0,
    posX: 0.0,
    posY: 0.0,
    posZ: 0.0,
    yaw: 0.0,
    cameraSensitivity: 1.0,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read or write hero saves or combat logs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("saves").doc("primary").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("saves").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saves")
      .doc("primary")
      .set(validSavePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("combatLogs").get()
  );
});

test("Authenticated owner can create, read, list, and partially update their hero save", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const saveRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("saves")
    .doc("primary");

  await assertSucceeds(saveRef.set(validSavePayload(ALICE_UID)));
  await assertSucceeds(saveRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saves").get()
  );

  await assertSucceeds(
    saveRef.update({
      level: 2,
      xp: 35,
      xpToNext: 150,
      hp: 140,
      maxHp: 140,
      gold: 45,
      enemiesDefeated: 3,
      posX: 12.5,
      posY: 1.2,
      posZ: -8.4,
      yaw: 1.57,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Rejects ghost fields, immutable createdAt/userId tampering, future timestamps, and hp > maxHp", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const saveRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("saves")
    .doc("primary");

  await assertFails(
    saveRef.set(validSavePayload(ALICE_UID, { id: "primary" }))
  );
  await assertFails(
    saveRef.set(validSavePayload(ALICE_UID, { isAdmin: true }))
  );
  await assertFails(
    saveRef.set(
      validSavePayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );
  await assertFails(
    saveRef.set(validSavePayload(ALICE_UID, { hp: 999, maxHp: 120 }))
  );

  await assertSucceeds(saveRef.set(validSavePayload(ALICE_UID)));
  await assertFails(
    saveRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    saveRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's saves and logs", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("saves")
      .doc("primary")
      .set(validSavePayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saves").doc("primary").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saves").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saves")
      .doc("primary")
      .update({ gold: 99999, updatedAt: new Date(Date.now() - 500) })
  );
});

test("Combat logs support create and list for owner, block updates, and block cross-user writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const logsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("combatLogs");

  await assertSucceeds(
    logsCol.doc("log_1").set({
      userId: ALICE_UID,
      enemyType: "Verdant Slime",
      xpEarned: 35,
      goldEarned: 15,
      heroLevelAtKill: 1,
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(logsCol.orderBy("createdAt", "desc").limit(10).get());
  await assertFails(logsCol.doc("log_1").update({ goldEarned: 9999 }));

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("combatLogs").get()
  );
});
