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

test("Unauthenticated users cannot read or write profiles, conversations, or messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "so",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .get()
  );
});

test("Owner can create, read, and partially update user profile with valid payload", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Aamina Hassan",
      email: "aamina@example.com",
      preferredLanguage: "so",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update changing preferredLanguage and updatedAt only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "en",
      updatedAt: updated,
    })
  );

  // Listing /users is denied
  await assertFails(aliceDb.collection("users").get());

  // Ghost field injection denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Immutable createdAt mutation denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Invalid language enum denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "fr",
      updatedAt: updated,
    })
  );
});

test("Owner can create, list, update, and delete conversations mirroring Kotlin repository", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const updated = new Date(Date.now() - 1000);

  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_abc123");

  // Empty collection list succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Create without @DocumentId 'id' field
  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Falanqaynta Kubadda",
      topic: "football",
      language: "so",
      lastMessagePreview: "Yaa badin kara Arsenal iyo Barcelona?",
      messageCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject document containing 'id' field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_bad_id")
      .set({
        id: "conv_bad_id",
        userId: ALICE_UID,
        title: "Bad Doc",
        topic: "general",
        language: "en",
        lastMessagePreview: "",
        messageCount: 0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_future")
      .set({
        userId: ALICE_UID,
        title: "Future Timestamp",
        topic: "education",
        language: "so",
        lastMessagePreview: "",
        messageCount: 0,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Partial update mirroring ConversationRepository
  await assertSucceeds(
    convRef.update({
      title: "Arsenal vs Barcelona",
      lastMessagePreview: "Waa kulan adag oo xiiso badan.",
      messageCount: 2,
      updatedAt: updated,
    })
  );

  // List query matching Kotlin repository
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Delete conversation
  await assertSucceeds(convRef.delete());
});

test("Owner can create, list, and delete immutable messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const msgCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_1")
    .collection("messages");

  await assertSucceeds(msgCol.orderBy("createdAt", "asc").get());

  await assertSucceeds(
    msgCol.doc("msg_1").set({
      userId: ALICE_UID,
      role: "user",
      text: "Ii sharax xeerka Pythagoras af Soomaali.",
      topic: "education",
      createdAt: now,
    })
  );

  await assertSucceeds(
    msgCol.doc("msg_2").set({
      userId: ALICE_UID,
      role: "model",
      text: "Xeerka Pythagoras wuxuu sheegayaa in a² + b² = c²...",
      topic: "education",
      hasImage: false,
      createdAt: now,
    })
  );

  // Message updates are forbidden (immutable chat log)
  await assertFails(
    msgCol.doc("msg_2").update({
      text: "Tampered answer",
    })
  );

  // Invalid role denied
  await assertFails(
    msgCol.doc("msg_3").set({
      userId: ALICE_UID,
      role: "system",
      text: "Injected",
      topic: "general",
      createdAt: now,
    })
  );

  await assertSucceeds(msgCol.doc("msg_1").delete());
});

test("Cross-user isolation prevents Bob from reading or modifying Alice's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    const now = new Date(Date.now() - 5000);
    await adminDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "so",
      createdAt: now,
      updatedAt: now,
    });
    await adminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_secret")
      .set({
        userId: ALICE_UID,
        title: "Private",
        topic: "general",
        language: "so",
        lastMessagePreview: "Secret",
        messageCount: 1,
        createdAt: now,
        updatedAt: now,
      });
    await adminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_secret")
      .collection("messages")
      .doc("msg_secret")
      .set({
        userId: ALICE_UID,
        role: "user",
        text: "Private message",
        topic: "general",
        createdAt: now,
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_secret")
      .delete()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_secret")
      .collection("messages")
      .get()
  );
});
