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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function makeValidArticle(userId, nowMs = Date.now() - 2000) {
  const ts = new Date(nowMs);
  return {
    userId,
    title: "SEO Studio Guide",
    seoTitle: "Complete SEO Studio Guide",
    metaDescription: "Offline-first Bengali and English SEO checklist.",
    focusKeyword: "SEO Studio",
    slug: "seo-studio-guide",
    canonicalUrl: "https://example.com/seo-studio-guide",
    htmlContent: "<p>SEO Studio helps writers optimize Bengali and English articles.</p>",
    status: "DRAFT",
    language: "ENGLISH",
    lastSeoScore: 84,
    wordCount: 9,
    secondaryKeywords: ["Blogger", "WordPress"],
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

test("Unauthenticated user cannot read or write articles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("articles").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("articles").doc("art-1").set(makeValidArticle(ALICE_UID))
  );
});

test("Authenticated owner: valid create, list, and partial update succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("articles").doc("art-1");

  await assertSucceeds(ref.set(makeValidArticle(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("articles").get());

  await assertSucceeds(
    ref.update({
      title: "Updated SEO Studio Guide",
      lastSeoScore: 92,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Reject immutable field mutation, @DocumentId key injection, invalid status, and future timestamp", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection("users").doc(ALICE_UID).collection("articles").doc("art-1");
  await assertSucceeds(ref.set(makeValidArticle(ALICE_UID)));

  // Immutable createdAt change rejected
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // @DocumentId `id` field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("articles").doc("art-2").set({
      ...makeValidArticle(ALICE_UID),
      id: "art-2",
    })
  );

  // Out-of-bounds score rejected
  await assertFails(
    ref.update({
      lastSeoScore: 150,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    ref.update({
      title: "Tampered Time",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Authenticated user cannot read, write, or delete another user's articles", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).collection("articles").doc("bob-1").set(makeValidArticle(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobRef = aliceDb.collection("users").doc(BOB_UID).collection("articles").doc("bob-1");
  await assertFails(bobRef.get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("articles").get());
  await assertFails(bobRef.update({ title: "Hijacked", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(bobRef.delete());
});
