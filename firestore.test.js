const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_egypt_123";
const BOB_UID = "bob_egypt_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("writing_styles").get()
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("generation_jobs").doc("job_1").set({
      userId: ALICE_UID,
      title: "Test",
      prompt: "Prompt",
      modeId: "casual",
      modeName: "مصري عامي",
      targetLines: 100,
      generatedLines: 0,
      duplicateSkipped: 0,
      fileCount: 1,
      outputFormat: "TXT",
      status: "QUEUED",
      modelName: "gemini-3.8-flash",
      temperature: 0.9,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, update, and list writing styles while cross-user is denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("writing_styles").doc("style_1").set({
      userId: ALICE_UID,
      name: "قهوجي وسط البلد",
      description: "أسلوب مصري ساخر وخفيف",
      systemInstruction: "اكتب باللهجة المصرية القاهرية بروح ساخرة",
      temperature: 0.95,
      customStyle: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("writing_styles").get()
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("writing_styles").doc("style_1").update({
      temperature: 1.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user access denied
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("writing_styles").doc("style_1").get()
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("writing_styles").get()
  );
  // Shadow field injection rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("writing_styles").doc("style_2").set({
      userId: ALICE_UID,
      name: "اختبار",
      description: "وصف",
      systemInstruction: "تعليمات",
      temperature: 0.8,
      customStyle: true,
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Generation job lifecycle enforces status transitions and terminal lock", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("generation_jobs").doc("job_10k").set({
      userId: ALICE_UID,
      title: "حوارات شعبية",
      prompt: "اكتب حوارات ساخرة في الميكروباص",
      modeId: "sarcastic",
      modeName: "حوار ساخر",
      targetLines: 10000,
      generatedLines: 0,
      duplicateSkipped: 0,
      fileCount: 2,
      outputFormat: "TXT",
      status: "RUNNING",
      modelName: "gemini-3.8-flash",
      temperature: 0.9,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("generation_jobs").doc("job_10k").update({
      generatedLines: 10000,
      duplicateSkipped: 14,
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock prevents mutation after COMPLETED
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("generation_jobs").doc("job_10k").update({
      status: "RUNNING",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Dictionary entries and usage logs enforce schema and immutability", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("dictionary_entries").doc("entry_1").set({
      userId: ALICE_UID,
      term: "ياعم الحاج",
      normalizedTerm: "ياعم الحاج",
      category: "expression",
      meaning: "نداء ودي أو ساخر في العامية المصرية",
      example: "يا عم الحاج ركز معايا شوية",
      region: "القاهرة",
      source: "manual",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("usage_logs").doc("log_1").set({
      userId: ALICE_UID,
      provider: "Firebase AI Logic",
      modelName: "gemini-3.8-flash",
      promptTokensEst: 120,
      outputTokensEst: 480,
      linesGenerated: 25,
      succeeded: true,
      latencyMs: 1450,
      createdAt: now,
    })
  );

  // Usage logs are append-only (no update)
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("usage_logs").doc("log_1").update({
      linesGenerated: 99999,
    })
  );
});
