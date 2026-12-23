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
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("workspaces").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("messages").doc("m1").set({
      userId: ALICE_UID,
      workspaceId: "ws_personal",
      role: "user",
      content: "test",
      provider: "gemini",
      modelName: "gemini-4-hydrogen",
      mediaType: "none",
      status: "sent",
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can manage profile, workspaces, messages, and memory items; cross-user blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Sara User",
      killSwitch: false,
      activeWorkspaceId: "ws_personal",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Kill switch toggle update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      killSwitch: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("workspaces").get());

  // Workspace CRUD
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workspaces").doc("ws_personal").set({
      userId: ALICE_UID,
      name: "شخصي",
      description: "مساحة العمل الشخصية",
      accentHex: "#22D3EE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("workspaces").doc("ws_bad").set({
      id: "ws_bad",
      userId: ALICE_UID,
      name: "Bad",
      description: "",
      accentHex: "#22D3EE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("workspaces").doc("ws_future").set({
      userId: ALICE_UID,
      name: "Future",
      description: "",
      accentHex: "#22D3EE",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Messages create & list
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      workspaceId: "ws_personal",
      role: "user",
      content: "مرحبا سارة",
      provider: "gemini-firebase",
      modelName: "gemini-4-hydrogen",
      mediaType: "none",
      status: "sent",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );

  // Memory create & update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memory_items").doc("mem_1").set({
      userId: ALICE_UID,
      workspaceId: "ws_personal",
      title: "اللغة",
      content: "أجب باللغة العربية باختصار",
      category: "preference",
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memory_items").doc("mem_1").update({
      enabled: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Posts, comments, GitHub tools, automations, approvals terminal state, and audit logs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("posts").doc("p_1").set({
      userId: ALICE_UID,
      workspaceId: "ws_work",
      authorName: "Sara",
      content: "أول منشور",
      cardType: "none",
      likesCount: 0,
      likedByUser: false,
      commentsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("posts").doc("p_1").update({
      likesCount: 1,
      likedByUser: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("comments").doc("c_1").set({
      userId: ALICE_UID,
      postId: "p_1",
      authorName: "Sara",
      content: "رائع!",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("github_tools").doc("t_1").set({
      userId: ALICE_UID,
      workspaceId: "ws_code",
      fullName: "openai/openai-cookbook",
      description: "Examples",
      htmlUrl: "https://github.com/openai/openai-cookbook",
      zipUrl: "https://github.com/openai/openai-cookbook/archive/refs/heads/main.zip",
      language: "Python",
      stars: 50000,
      defaultBranch: "main",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("automations").doc("a_1").set({
      userId: ALICE_UID,
      workspaceId: "ws_work",
      name: "تقرير تلغرام",
      triggerType: "manual",
      triggerValue: "",
      aiPromptTemplate: "لخص آخر الأخبار",
      targetType: "telegram",
      targetConfig: "chat_123",
      requiresApproval: true,
      enabled: true,
      lastRunStatus: "ready",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Approval terminal state lock
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("approvals").doc("ap_1").set({
      userId: ALICE_UID,
      workspaceId: "ws_work",
      automationId: "a_1",
      automationName: "تقرير تلغرام",
      targetType: "telegram",
      targetSummary: "chat_123",
      payloadPreview: "ملخص",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("approvals").doc("ap_1").update({
      status: "rejected",
      resultMessage: "مرفوض من المستخدم",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Once rejected (terminal), further updates MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("approvals").doc("ap_1").update({
      status: "approved",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Audit log is append-only (no update)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("l_1").set({
      userId: ALICE_UID,
      workspaceId: "ws_work",
      actionType: "AUTOMATION_REJECTED",
      actor: "Sara",
      target: "telegram",
      status: "blocked",
      details: "تم رفض التنفيذ",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("l_1").update({
      details: "tampered",
    })
  );
});
