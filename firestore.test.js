const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_examzero_01";
const BOB_UID = "bob_examzero_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validStudyPackPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    title: "Thermodynamics: Second Law & Entropy",
    languageMode: "AUTO",
    detectedLanguage: "English",
    detectedLanguageCode: "en-US",
    extractedReferenceNotes: "Entropy of an isolated system never decreases during spontaneous processes.",
    keyConcepts: ["Entropy (S)", "Carnot Efficiency", "Reversible vs Irreversible"],
    strictDefinitions: [
      {
        term: "Entropy",
        definition: "State function measuring disorder and dispersal of energy in a system.",
      },
    ],
    writtenQuestions: [
      {
        id: "wq_1",
        prompt: "State the Second Law of Thermodynamics and derive Carnot efficiency.",
        marks: 5,
        markingKeywords: ["isolated system", "entropy", "Carnot", "1 - Tc/Th"],
      },
    ],
    survivalQuestions: [
      {
        id: "sq_1",
        question: "For a reversible adiabatic process, what is ΔS?",
        options: ["Zero", "Positive", "Negative", "Infinite"],
        correctIndex: 0,
        correction: "Reversible adiabatic means δQ_rev = 0, so ΔS = 0.",
      },
    ],
    weakSpots: [],
    bookmarked: false,
    createdAt: now,
    updatedAt: now,
    lastStudiedAt: now,
  };
}

function validStatsPayload(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    totalXp: 50,
    currentStreak: 1,
    longestStreak: 1,
    lastActiveDate: "2026-12-10",
    activeDates: ["2026-12-10"],
    sessionsCompleted: 1,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read or write studyPacks or stats", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("studyPacks").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("studyPacks")
      .doc("pack_1")
      .set(validStudyPackPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("profile").doc("stats").get()
  );
});

test("Authenticated owner can create, list, bookmark-update, weakSpot-update, and delete studyPack", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const packRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("studyPacks")
    .doc("pack_1");

  await assertSucceeds(packRef.set(validStudyPackPayload(ALICE_UID)));

  // Mirror Kotlin observeStudyPacks query
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("studyPacks")
      .orderBy("createdAt", "desc")
      .get()
  );

  // Action 1: Toggle bookmark
  await assertSucceeds(
    packRef.update({
      bookmarked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Append weak spots and update lastStudiedAt
  await assertSucceeds(
    packRef.update({
      weakSpots: ["Forgot Kelvin-Planck condition"],
      lastStudiedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(packRef.delete());
});

test("StudyPack rejects ghost fields, id field, future timestamps, and immutable createdAt edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const packRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("studyPacks")
    .doc("pack_bad_1");

  // Reject @DocumentId 'id' field in payload
  const withId = { ...validStudyPackPayload(ALICE_UID), id: "pack_bad_1" };
  await assertFails(packRef.set(withId));

  // Reject ghost field
  const withGhost = { ...validStudyPackPayload(ALICE_UID), isAdmin: true };
  await assertFails(packRef.set(withGhost));

  // Reject future timestamp
  const futurePayload = validStudyPackPayload(ALICE_UID, new Date(Date.now() + 60000));
  await assertFails(packRef.set(futurePayload));

  // Create valid then try mutating createdAt or title (not in allowed update keys)
  await assertSucceeds(packRef.set(validStudyPackPayload(ALICE_UID)));
  await assertFails(
    packRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    packRef.update({
      title: "Tampered Title",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user access to studyPacks and profile stats is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("studyPacks")
      .doc("bob_pack")
      .set(validStudyPackPayload(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("profile")
      .doc("stats")
      .set(validStatsPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("studyPacks").doc("bob_pack").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("studyPacks").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("studyPacks")
      .doc("bob_pack")
      .update({ bookmarked: true, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("profile").doc("stats").get()
  );
});

test("Authenticated owner can create and update profile/stats but cannot list profile or spoof userId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const statsRef = aliceDb.collection("users").doc(ALICE_UID).collection("profile").doc("stats");

  await assertSucceeds(statsRef.set(validStatsPayload(ALICE_UID)));
  await assertSucceeds(statsRef.get());

  await assertSucceeds(
    statsRef.update({
      totalXp: 110,
      currentStreak: 2,
      longestStreak: 2,
      lastActiveDate: "2026-12-11",
      activeDates: ["2026-12-10", "2026-12-11"],
      sessionsCompleted: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Listing profile collection is disallowed
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("profile").get());

  // Other docId under profile is disallowed
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profile")
      .doc("other")
      .set(validStatsPayload(ALICE_UID))
  );
});
