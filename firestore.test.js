const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const ADMIN_UID = "admin_owner_uid";
const ADMIN_EMAIL = "mohammedemad14112012@gmail.com";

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

function validSettings(uid, now) {
  return {
    userId: uid,
    displayName: "أحمد",
    cityName: "القاهرة",
    latitude: 30.0444,
    longitude: 31.2357,
    calculationMethod: "EGYPT",
    asrMadhab: "SHAFI",
    muezzinId: "alafasy",
    adhkarReciterId: "alafasy",
    overlayEnabled: true,
    themeMode: "SYSTEM",
    createdAt: now,
    updatedAt: now,
  };
}

function validLog(dateKey, now) {
  return {
    dateKey,
    fajrDone: true,
    dhuhrDone: false,
    asrDone: false,
    maghribDone: false,
    ishaDone: false,
    morningAdhkarDone: true,
    eveningAdhkarDone: false,
    updatedAt: now,
  };
}

function validThread(uid, now) {
  return {
    userId: uid,
    userName: "أحمد",
    userEmail: "alice@example.com",
    lastMessage: "السلام عليكم",
    lastMediaKind: "NONE",
    lastSenderRole: "USER",
    hasUnreadForAdmin: true,
    hasUnreadForUser: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validMessage(senderId, role, text, now) {
  return {
    senderId,
    senderRole: role,
    text,
    mediaKind: "NONE",
    createdAt: now,
  };
}

test("Unauthenticated user cannot read or write user settings or prayer logs", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(validSettings(ALICE_UID, now)));
  await assertFails(db.collection("users").doc(ALICE_UID).collection("prayerLogs").get());
  await assertFails(db.collection("supportThreads").get());
});

test("Owner can create and partially update own settings while rejecting invalid fields", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const userRef = db.collection("users").doc(ALICE_UID);

  await assertSucceeds(userRef.set(validSettings(ALICE_UID, now)));
  await assertSucceeds(
    userRef.update({
      cityName: "مكة المكرمة",
      latitude: 21.4225,
      longitude: 39.8262,
      calculationMethod: "UMM_AL_QURA",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    userRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    userRef.update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertFails(
    userRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user access is strictly denied on settings and prayer logs", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set(validSettings(BOB_UID, now));
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("prayerLogs")
      .doc("2026-12-20")
      .set(validLog("2026-12-20", now));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ cityName: "Hack" }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("prayerLogs").get());
});

test("Owner can list and update own prayer logs with valid dateKey", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const logsCol = aliceDb.collection("users").doc(ALICE_UID).collection("prayerLogs");

  await assertSucceeds(logsCol.get());
  await assertSucceeds(logsCol.doc("2026-12-20").set(validLog("2026-12-20", now)));
  await assertSucceeds(
    logsCol.doc("2026-12-20").update({
      dhuhrDone: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(logsCol.doc("bad-date").set(validLog("bad-date", now)));
});

test("Support threads isolate users and restrict listing and ADMIN replies to verified owner admin", async () => {
  const now = new Date(Date.now() - 5000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const unverifiedAdminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const aliceThread = aliceDb.collection("supportThreads").doc(ALICE_UID);
  const aliceMsg = aliceThread.collection("messages").doc("msg_1");

  // User creates own thread and USER message
  await assertSucceeds(aliceThread.set(validThread(ALICE_UID, now)));
  await assertSucceeds(aliceMsg.set(validMessage(ALICE_UID, "USER", "محتاج مساعدة", now)));

  // User cannot spoof ADMIN role
  await assertFails(
    aliceThread.collection("messages").doc("msg_spoof").set(validMessage(ALICE_UID, "ADMIN", "fake", now))
  );

  // Regular users cannot list all threads or read other user's thread
  await assertFails(aliceDb.collection("supportThreads").get());
  await assertFails(bobDb.collection("supportThreads").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("supportThreads").doc(ALICE_UID).collection("messages").get());

  // Unverified email claim cannot access admin inbox
  await assertFails(unverifiedAdminDb.collection("supportThreads").get());

  // Verified owner admin can list threads, read messages, reply as ADMIN, and update summary
  await assertSucceeds(adminDb.collection("supportThreads").get());
  await assertSucceeds(adminDb.collection("supportThreads").doc(ALICE_UID).collection("messages").get());
  await assertSucceeds(
    adminDb
      .collection("supportThreads")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_admin_1")
      .set(validMessage(ADMIN_UID, "ADMIN", "وعليكم السلام، تحت أمرك", new Date(Date.now() - 1000)))
  );
  await assertSucceeds(
    adminDb.collection("supportThreads").doc(ALICE_UID).update({
      lastMessage: "وعليكم السلام، تحت أمرك",
      lastMediaKind: "NONE",
      lastSenderRole: "ADMIN",
      hasUnreadForAdmin: false,
      hasUnreadForUser: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Messages are immutable (no update)
  await assertFails(
    adminDb.collection("supportThreads").doc(ALICE_UID).collection("messages").doc("msg_admin_1").update({
      text: "edited",
    })
  );
});

test("Only primary owner manages co-admins; verified co-admins can read and reply to support threads", async () => {
  const now = new Date(Date.now() - 5000);
  const CO_EMAIL = "helper.admin@gmail.com";
  const CO_UID = "co_admin_uid";

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const coDb = testEnv.authenticatedContext(CO_UID, { email: CO_EMAIL, email_verified: true }).firestore();
  const unverifiedCoDb = testEnv.authenticatedContext(CO_UID, { email: CO_EMAIL, email_verified: false }).firestore();

  // Regular user creates a support thread
  await assertSucceeds(aliceDb.collection("supportThreads").doc(ALICE_UID).set(validThread(ALICE_UID, now)));

  // Before being added, co-admin cannot read threads
  await assertFails(coDb.collection("supportThreads").get());

  // Regular user and co-admin cannot add themselves to /admins
  await assertFails(
    coDb.collection("admins").doc(CO_EMAIL).set({
      email: CO_EMAIL,
      displayName: "Self",
      phone: "+201001234567",
      addedByUid: CO_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Primary owner adds co-admin with valid lowercase email and phone
  await assertSucceeds(
    ownerDb.collection("admins").doc(CO_EMAIL).set({
      email: CO_EMAIL,
      displayName: "محمد مساعد",
      phone: "+201001234567",
      addedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid phone format is rejected
  await assertFails(
    ownerDb.collection("admins").doc("bad.phone@gmail.com").set({
      email: "bad.phone@gmail.com",
      displayName: "Bad",
      phone: "abc",
      addedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Co-admin can check own status doc, cannot list all admins, cannot add/remove admins
  await assertSucceeds(coDb.collection("admins").doc(CO_EMAIL).get());
  await assertFails(coDb.collection("admins").get());
  await assertFails(coDb.collection("admins").doc(CO_EMAIL).delete());
  await assertFails(
    coDb.collection("admins").doc("another@gmail.com").set({
      email: "another@gmail.com",
      displayName: "No",
      phone: "+201111111111",
      addedByUid: CO_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unverified co-admin email is denied
  await assertFails(unverifiedCoDb.collection("supportThreads").get());

  // Verified co-admin can list threads and post ADMIN reply
  await assertSucceeds(coDb.collection("supportThreads").get());
  await assertSucceeds(
    coDb.collection("supportThreads").doc(ALICE_UID).collection("messages").doc("co_reply_1").set(
      validMessage(CO_UID, "ADMIN", "أهلاً بك، تم استلام طلبك", new Date(Date.now() - 1000))
    )
  );

  // Primary owner can remove co-admin, revoking access immediately
  await assertSucceeds(ownerDb.collection("admins").doc(CO_EMAIL).delete());
  await assertFails(coDb.collection("supportThreads").get());
});

test("Forum posts are publicly readable, strictly admin-writable, and reject unsafe video URLs", async () => {
  const now = new Date(Date.now() - 2000);
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  // Regular users cannot create forum posts
  await assertFails(
    aliceDb.collection("forumPosts").doc("post_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      text: "Unauthorized post",
      mediaKind: "NONE",
      createdAt: now,
    })
  );

  // Unsafe javascript: or http:// videoUrl rejected even for admin
  await assertFails(
    ownerDb.collection("forumPosts").doc("post_bad_url").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "فيديو",
      mediaKind: "VIDEO",
      videoUrl: "javascript:alert(1)",
      createdAt: now,
    })
  );

  // Verified owner publishes valid forum post with HTTPS video link
  await assertSucceeds(
    ownerDb.collection("forumPosts").doc("post_1").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "جمعة مباركة على الجميع",
      mediaKind: "VIDEO",
      videoUrl: "https://example.com/reminder.mp4",
      createdAt: now,
    })
  );

  // Anyone (signed in or out) can read forum posts
  await assertSucceeds(anonDb.collection("forumPosts").get());
  await assertSucceeds(aliceDb.collection("forumPosts").doc("post_1").get());

  // Posts are immutable and non-admins cannot delete
  await assertFails(ownerDb.collection("forumPosts").doc("post_1").update({ text: "edit" }));
  await assertFails(aliceDb.collection("forumPosts").doc("post_1").delete());

  // Admin can delete forum post
  await assertSucceeds(ownerDb.collection("forumPosts").doc("post_1").delete());
});

test("Server config (appConfig/serverStatus) is publicly readable and strictly admin-writable", async () => {
  const now = new Date(Date.now() - 2000);
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const validConfig = (uid) => ({
    isMaintenanceMode: false,
    maintenanceMessage: "السيرفر قيد التحديث الآن",
    forumEnabled: true,
    supportEnabled: true,
    broadcastMessage: "جمعة مباركة",
    updatedByUid: uid,
    updatedAt: now,
  });

  // Regular user cannot write server status
  await assertFails(aliceDb.collection("appConfig").doc("serverStatus").set(validConfig(ALICE_UID)));

  // Verified admin can create and update serverStatus
  await assertSucceeds(ownerDb.collection("appConfig").doc("serverStatus").set(validConfig(ADMIN_UID)));

  // Verified admin can also write legacy-block + V2 maintenance + force-update version fields
  await assertSucceeds(
    ownerDb.collection("appConfig").doc("serverStatus").set({
      ...validConfig(ADMIN_UID),
      isMaintenanceMode: true,
      maintenanceV2Enabled: true,
      maintenanceV2Message: "صيانة لجميع الإصدارات",
      minAppVersionCode: 0,
      minManagementVersionCode: 0,
      minAppVersionName: "1.0.0",
      minManagementVersionName: "1.0.0",
      forceUpdateMessage: "يرجى التحديث إلى V1.0.0",
      forceUpdateUrl: "https://example.com/releases/latest",
    })
  );

  // Invalid force-update values are rejected
  await assertFails(
    ownerDb.collection("appConfig").doc("serverStatus").set({
      ...validConfig(ADMIN_UID),
      minAppVersionCode: -1,
    })
  );
  await assertFails(
    ownerDb.collection("appConfig").doc("serverStatus").set({
      ...validConfig(ADMIN_UID),
      minAppVersionName: "1".repeat(41),
    })
  );
  await assertFails(
    ownerDb.collection("appConfig").doc("serverStatus").set({
      ...validConfig(ADMIN_UID),
      minManagementVersionName: 100,
    })
  );
  await assertFails(
    ownerDb.collection("appConfig").doc("serverStatus").set({
      ...validConfig(ADMIN_UID),
      forceUpdateUrl: "http://insecure.example.com/apk",
    })
  );

  // Anyone can read serverStatus
  await assertSucceeds(anonDb.collection("appConfig").doc("serverStatus").get());
  await assertSucceeds(aliceDb.collection("appConfig").doc("serverStatus").get());

  // Listing appConfig or deleting serverStatus is denied
  await assertFails(ownerDb.collection("appConfig").get());
  await assertFails(ownerDb.collection("appConfig").doc("serverStatus").delete());
});

test("Prayer and date overrides (appConfig/prayerOverrides) are publicly readable and strictly Primary Owner-writable", async () => {
  const now = new Date(Date.now() - 2000);
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const coAdminDb = testEnv.authenticatedContext("co_admin_uid", {
    email: "coadmin@example.com",
    email_verified: true,
    admin: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const validOverrides = (uid, overrides = {}) => ({
    fajrOffsetMin: 2,
    sunriseOffsetMin: 0,
    dhuhrOffsetMin: -1,
    asrOffsetMin: 0,
    maghribOffsetMin: 0,
    ishaOffsetMin: 0,
    fajrFixedTime: "05:15",
    sunriseFixedTime: "",
    dhuhrFixedTime: "",
    asrFixedTime: "",
    maghribFixedTime: "",
    ishaFixedTime: "",
    hijriDayOffset: 1,
    gregorianDayOffset: 0,
    updatedByUid: uid,
    updatedAt: now,
    ...overrides,
  });

  // Unauthenticated, normal users, and even regular co-admins CANNOT modify prayer/date overrides
  await assertFails(anonDb.collection("appConfig").doc("prayerOverrides").set(validOverrides("anon")));
  await assertFails(aliceDb.collection("appConfig").doc("prayerOverrides").set(validOverrides(ALICE_UID)));
  await assertFails(coAdminDb.collection("appConfig").doc("prayerOverrides").set(validOverrides("co_admin_uid")));

  // Primary Owner succeeds with valid offsets and HH:mm fixed time
  await assertSucceeds(ownerDb.collection("appConfig").doc("prayerOverrides").set(validOverrides(ADMIN_UID)));

  // Reject out-of-range offsets and malformed fixed times even from Owner
  await assertFails(ownerDb.collection("appConfig").doc("prayerOverrides").set(validOverrides(ADMIN_UID, { fajrOffsetMin: 999 })));
  await assertFails(ownerDb.collection("appConfig").doc("prayerOverrides").set(validOverrides(ADMIN_UID, { hijriDayOffset: 45 })));
  await assertFails(ownerDb.collection("appConfig").doc("prayerOverrides").set(validOverrides(ADMIN_UID, { fajrFixedTime: "25:99" })));

  // Anyone can read the live prayerOverrides doc, but listing or deleting is denied
  await assertSucceeds(anonDb.collection("appConfig").doc("prayerOverrides").get());
  await assertSucceeds(aliceDb.collection("appConfig").doc("prayerOverrides").get());
  await assertFails(ownerDb.collection("appConfig").get());
  await assertFails(ownerDb.collection("appConfig").doc("prayerOverrides").delete());
});

test("Admin waitlist requests restrict self-approval, listing, and approval strictly to primary owner", async () => {
  const now = new Date(Date.now() - 3000);
  const REQ_UID = "waitlist_user_1";
  const REQ_EMAIL = "candidate@gmail.com";
  const reqDb = testEnv.authenticatedContext(REQ_UID, { email: REQ_EMAIL, email_verified: true }).firestore();
  const unverifiedDb = testEnv.authenticatedContext("unv_1", { email: "unv@gmail.com", email_verified: false }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const validReq = {
    userId: REQ_UID,
    email: REQ_EMAIL,
    displayName: "كريم أحمد",
    phone: "+201099887766",
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
  };

  // Unverified user cannot submit waitlist request
  await assertFails(
    unverifiedDb.collection("adminRequests").doc("unv_1").set({
      ...validReq,
      userId: "unv_1",
      email: "unv@gmail.com",
    })
  );

  // User cannot create pre-approved request
  await assertFails(
    reqDb.collection("adminRequests").doc(REQ_UID).set({
      ...validReq,
      status: "APPROVED",
    })
  );

  // User can create valid PENDING request with own verified email & phone
  await assertSucceeds(reqDb.collection("adminRequests").doc(REQ_UID).set(validReq));

  // User can read own request and edit name/phone while keeping status PENDING
  await assertSucceeds(reqDb.collection("adminRequests").doc(REQ_UID).get());
  await assertSucceeds(
    reqDb.collection("adminRequests").doc(REQ_UID).update({
      displayName: "كريم محمد",
      phone: "+201099887700",
      status: "PENDING",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // User cannot self-approve, list all requests, or read another user's request
  await assertFails(
    reqDb.collection("adminRequests").doc(REQ_UID).update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(reqDb.collection("adminRequests").get());
  await assertFails(bobDb.collection("adminRequests").doc(REQ_UID).get());

  // Primary owner can list requests and approve using the requester's submitted phone
  await assertSucceeds(ownerDb.collection("adminRequests").get());
  await assertSucceeds(
    ownerDb.collection("adminRequests").doc(REQ_UID).update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    ownerDb.collection("admins").doc(REQ_EMAIL).set({
      email: REQ_EMAIL,
      displayName: "كريم محمد",
      phone: "+201099887700",
      addedByUid: ADMIN_UID,
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Server-side custom claims grant scoped admin access while regular and unverified users stay denied", async () => {
  const now = new Date(Date.now() - 2000);
  const claimAdminDb = testEnv
    .authenticatedContext("claim_admin_1", { email: "ops@example.com", email_verified: true, admin: true })
    .firestore();
  const roleAdminDb = testEnv
    .authenticatedContext("role_admin_1", { email: "ops2@example.com", email_verified: true, role: "admin" })
    .firestore();
  const ownerClaimDb = testEnv
    .authenticatedContext("owner_claim_1", { email: "owner2@example.com", email_verified: true, owner: true })
    .firestore();
  const unverifiedRegularDb = testEnv
    .authenticatedContext("unverified_user", { email: "user@example.com", email_verified: false })
    .firestore();
  const regularDb = testEnv
    .authenticatedContext("regular_user", { email: "regular@example.com", email_verified: true })
    .firestore();

  // Regular and unverified users cannot access admin collections
  await assertFails(unverifiedRegularDb.collection("supportThreads").get());
  await assertFails(unverifiedRegularDb.collection("admins").get());
  await assertFails(unverifiedRegularDb.collection("adminRequests").get());
  await assertFails(regularDb.collection("supportThreads").get());
  await assertFails(regularDb.collection("admins").get());
  await assertFails(regularDb.collection("adminRequests").get());

  // Custom-claim admin can list threads and write server config, but cannot manage co-admins (owner-only)
  await assertSucceeds(claimAdminDb.collection("supportThreads").get());
  await assertSucceeds(roleAdminDb.collection("supportThreads").get());
  await assertSucceeds(
    claimAdminDb.collection("appConfig").doc("serverStatus").set({
      isMaintenanceMode: false,
      maintenanceMessage: "تحت الصيانة",
      forumEnabled: true,
      supportEnabled: true,
      broadcastMessage: "",
      updatedByUid: "claim_admin_1",
      updatedAt: now,
    })
  );
  await assertFails(claimAdminDb.collection("admins").get());
  await assertFails(claimAdminDb.collection("adminRequests").get());

  // Server-issued owner claim can manage co-admins and requests
  await assertSucceeds(ownerClaimDb.collection("admins").get());
  await assertSucceeds(ownerClaimDb.collection("adminRequests").get());
});

test("Owner-only monitoring collections block regular admins and users while enforcing suspension immediately", async () => {
  const now = new Date(Date.now() - 2000);
  const CO_EMAIL = "monitor.co@gmail.com";
  const CO_UID = "monitor_co_uid";
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const coDb = testEnv.authenticatedContext(CO_UID, { email: CO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Owner adds active co-admin
  await assertSucceeds(
    ownerDb.collection("admins").doc(CO_EMAIL).set({
      email: CO_EMAIL,
      displayName: "مساعد",
      phone: "",
      suspended: false,
      addedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular user records own directory & presence
  await assertSucceeds(
    aliceDb.collection("userDirectory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد",
      email: "alice@example.com",
      phone: "",
      firstSignInAt: now,
      lastSignInAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("userPresence").doc(ALICE_UID).set({
      userId: ALICE_UID,
      state: "online",
      connected: true,
      signedIn: true,
      displayName: "أحمد",
      email: "alice@example.com",
      phone: "",
      onlineSince: now,
      lastSeenAt: now,
      lastActiveAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    coDb.collection("adminPresence").doc(CO_UID).set({
      userId: CO_UID,
      state: "online",
      connected: true,
      signedIn: true,
      displayName: "مساعد",
      email: CO_EMAIL,
      phone: "",
      onlineSince: now,
      lastSeenAt: now,
      lastActiveAt: now,
      updatedAt: now,
    })
  );

  // Regular users and regular co-admins CANNOT list or read monitoring data
  await assertFails(aliceDb.collection("userDirectory").get());
  await assertFails(aliceDb.collection("userPresence").get());
  await assertFails(aliceDb.collection("adminPresence").get());
  await assertFails(coDb.collection("userDirectory").get());
  await assertFails(coDb.collection("userPresence").get());
  await assertFails(coDb.collection("adminPresence").get());
  await assertFails(coDb.collection("userPresence").doc(ALICE_UID).get());
  await assertFails(coDb.collection("userDirectory").doc(ALICE_UID).get());

  // Primary owner CAN read and list all monitoring collections
  await assertSucceeds(ownerDb.collection("userDirectory").get());
  await assertSucceeds(ownerDb.collection("userPresence").get());
  await assertSucceeds(ownerDb.collection("adminPresence").get());

  // Active co-admin can list support threads, but once SUSPENDED by owner, access is revoked server-side
  await assertSucceeds(coDb.collection("supportThreads").get());
  await assertSucceeds(
    ownerDb.collection("admins").doc(CO_EMAIL).update({
      suspended: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(coDb.collection("supportThreads").get());

  // Applicant creates PENDING request, owner suspends it, applicant cannot reset back to PENDING
  await assertSucceeds(
    coDb.collection("adminRequests").doc(CO_UID).set({
      userId: CO_UID,
      email: CO_EMAIL,
      displayName: "مساعد",
      phone: "",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("adminRequests").doc(CO_UID).update({
      status: "SUSPENDED",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    coDb.collection("adminRequests").doc(CO_UID).update({
      displayName: "مساعد",
      phone: "",
      status: "PENDING",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Verified admin badge registry is publicly readable and strictly owner-writable", async () => {
  const now = new Date(Date.now() - 2000);
  const CO_UID = "verified_co_uid";
  const CO_EMAIL = "verified.helper@gmail.com";

  const anonDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const coDb = testEnv.authenticatedContext(CO_UID, { email: CO_EMAIL, email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertFails(
    anonDb.collection("verifiedAdmins").doc(ALICE_UID).set({
      userId: ALICE_UID,
      role: "ADMIN",
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("verifiedAdmins").doc(ALICE_UID).set({
      userId: ALICE_UID,
      role: "ADMIN",
      updatedAt: now,
    })
  );
  await assertFails(
    coDb.collection("verifiedAdmins").doc(CO_UID).set({
      userId: CO_UID,
      role: "ADMIN",
      updatedAt: now,
    })
  );

  await assertFails(
    ownerDb.collection("verifiedAdmins").doc(CO_UID).set({
      userId: CO_UID,
      role: "SUPERUSER",
      updatedAt: now,
    })
  );
  await assertFails(
    ownerDb.collection("verifiedAdmins").doc(CO_UID).set({
      userId: CO_UID,
      role: "ADMIN",
      email: CO_EMAIL,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ownerDb.collection("verifiedAdmins").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      role: "OWNER",
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("verifiedAdmins").doc(CO_UID).set({
      userId: CO_UID,
      role: "ADMIN",
      updatedAt: now,
    })
  );

  await assertSucceeds(anonDb.collection("verifiedAdmins").get());
  await assertSucceeds(aliceDb.collection("verifiedAdmins").doc(CO_UID).get());

  await assertFails(aliceDb.collection("verifiedAdmins").doc(CO_UID).delete());
  await assertFails(coDb.collection("verifiedAdmins").doc(CO_UID).delete());

  await assertSucceeds(ownerDb.collection("verifiedAdmins").doc(CO_UID).delete());
  const afterRevoke = await aliceDb.collection("verifiedAdmins").doc(CO_UID).get();
  if (afterRevoke.exists) {
    throw new Error("Expected revoked admin badge to no longer exist");
  }
});

test("Password reset approval requests prevent self-approval, plaintext passwords, and unauthorized listing", async () => {
  const now = new Date(Date.now() - 2000);
  const in24h = new Date(Date.now() + 24 * 60 * 60 * 1000);
  const in15m = new Date(Date.now() + 15 * 60 * 1000);
  const REQ_ID = "pwr_0123456789abcdef0123456789abcdef";
  const SHORT_ID = "pwr_short";
  const CO_EMAIL = "co.reset@gmail.com";
  const CO_UID = "co_reset_uid";

  const anonDb = testEnv.unauthenticatedContext().firestore();
  const coDb = testEnv.authenticatedContext(CO_UID, { email: CO_EMAIL, email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const validResetReq = {
    requestId: REQ_ID,
    email: CO_EMAIL,
    adminName: "مساعد صلاتي",
    reason: "FORGOT_PASSWORD",
    status: "PENDING",
    resetLinkSent: false,
    requestedAt: now,
    expiresAt: in24h,
    updatedAt: now,
  };

  // Short guessable IDs rejected
  await assertFails(
    anonDb.collection("passwordResetRequests").doc(SHORT_ID).set({
      ...validResetReq,
      requestId: SHORT_ID,
    })
  );

  // Pre-approved request rejected
  await assertFails(
    anonDb.collection("passwordResetRequests").doc(REQ_ID).set({
      ...validResetReq,
      status: "APPROVED",
    })
  );

  // Plaintext password field strictly forbidden
  await assertFails(
    anonDb.collection("passwordResetRequests").doc(REQ_ID).set({
      ...validResetReq,
      newPassword: "PlaintextPassword123!",
    })
  );

  // Cannot create request targeting Primary Owner email
  await assertFails(
    anonDb.collection("passwordResetRequests").doc(REQ_ID).set({
      ...validResetReq,
      email: ADMIN_EMAIL,
    })
  );

  // Valid unauthenticated forgot-password request succeeds as PENDING
  await assertSucceeds(anonDb.collection("passwordResetRequests").doc(REQ_ID).set(validResetReq));

  // Unauthenticated user can log RESET_REQUESTED for existing PENDING request
  await assertSucceeds(
    anonDb.collection("securityAuditLogs").doc("log_req_1").set({
      action: "RESET_REQUESTED",
      requestId: REQ_ID,
      targetEmail: CO_EMAIL,
      targetName: "مساعد صلاتي",
      actorUid: "",
      actorEmail: CO_EMAIL,
      actorRole: "ADMIN_APPLICANT",
      details: "طلب إعادة تعيين كلمة المرور",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Non-owner CANNOT list requests or audit logs
  await assertFails(anonDb.collection("passwordResetRequests").get());
  await assertFails(coDb.collection("passwordResetRequests").get());
  await assertFails(anonDb.collection("securityAuditLogs").get());
  await assertFails(coDb.collection("securityAuditLogs").get());

  // Non-owner CANNOT self-approve or reject
  await assertFails(
    coDb.collection("passwordResetRequests").doc(REQ_ID).update({
      status: "APPROVED",
      reviewedByUid: CO_UID,
      reviewedByEmail: CO_EMAIL,
      reviewedAt: new Date(Date.now() - 500),
      expiresAt: in15m,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-owner CANNOT mark reset link sent before Owner approves
  await assertFails(
    anonDb.collection("passwordResetRequests").doc(REQ_ID).update({
      resetLinkSent: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    anonDb.collection("securityAuditLogs").doc("log_spoof_sent").set({
      action: "RESET_LINK_SENT",
      requestId: REQ_ID,
      targetEmail: CO_EMAIL,
      targetName: "مساعد صلاتي",
      actorUid: "",
      actorEmail: CO_EMAIL,
      actorRole: "ADMIN_APPLICANT",
      details: "Spoof",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Primary Owner CAN list requests, list audit logs, and approve
  await assertSucceeds(ownerDb.collection("passwordResetRequests").get());
  await assertSucceeds(ownerDb.collection("securityAuditLogs").get());
  await assertSucceeds(
    ownerDb.collection("passwordResetRequests").doc(REQ_ID).update({
      status: "APPROVED",
      reviewedByUid: ADMIN_UID,
      reviewedByEmail: ADMIN_EMAIL,
      reviewedAt: new Date(Date.now() - 500),
      expiresAt: in15m,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    ownerDb.collection("securityAuditLogs").doc("log_approve_1").set({
      action: "RESET_APPROVED",
      requestId: REQ_ID,
      targetEmail: CO_EMAIL,
      targetName: "مساعد صلاتي",
      actorUid: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      actorRole: "OWNER",
      details: "موافقة المالك (صلاحية 15 دقيقة)",
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Requester can read own status by unguessable ID and mark one-time reset link sent ONCE
  await assertSucceeds(anonDb.collection("passwordResetRequests").doc(REQ_ID).get());
  await assertSucceeds(
    anonDb.collection("passwordResetRequests").doc(REQ_ID).update({
      resetLinkSent: true,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertSucceeds(
    anonDb.collection("securityAuditLogs").doc("log_sent_1").set({
      action: "RESET_LINK_SENT",
      requestId: REQ_ID,
      targetEmail: CO_EMAIL,
      targetName: "مساعد صلاتي",
      actorUid: "",
      actorEmail: CO_EMAIL,
      actorRole: "ADMIN_APPLICANT",
      details: "تم إرسال رابط إعادة التعيين عبر Firebase Auth",
      createdAt: new Date(Date.now() - 200),
    })
  );

  // Second resend attempt rejected (single-use enforcement)
  await assertFails(
    anonDb.collection("passwordResetRequests").doc(REQ_ID).update({
      resetLinkSent: true,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Audit logs and reset requests are immutable (no update/delete)
  await assertFails(ownerDb.collection("passwordResetRequests").doc(REQ_ID).delete());
  await assertFails(ownerDb.collection("securityAuditLogs").doc("log_approve_1").delete());
  await assertFails(
    ownerDb.collection("securityAuditLogs").doc("log_approve_1").update({ details: "tampered" })
  );
});

test("Password reset rejection blocks reset link and enforces expiry", async () => {
  const now = new Date(Date.now() - 2000);
  const in24h = new Date(Date.now() + 24 * 60 * 60 * 1000);
  const REJ_ID = "pwr_abcdef0123456789abcdef0123456789";
  const EXP_ID = "pwr_fedcba9876543210fedcba9876543210";
  const CO_EMAIL = "co.reject@gmail.com";

  const anonDb = testEnv.unauthenticatedContext().firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    anonDb.collection("passwordResetRequests").doc(REJ_ID).set({
      requestId: REJ_ID,
      email: CO_EMAIL,
      adminName: "مشرف",
      reason: "FORGOT_PASSWORD",
      status: "PENDING",
      resetLinkSent: false,
      requestedAt: now,
      expiresAt: in24h,
      updatedAt: now,
    })
  );

  // Primary owner rejects
  await assertSucceeds(
    ownerDb.collection("passwordResetRequests").doc(REJ_ID).update({
      status: "REJECTED",
      reviewedByUid: ADMIN_UID,
      reviewedByEmail: ADMIN_EMAIL,
      reviewedAt: new Date(Date.now() - 1000),
      rejectionNote: "يرجى التواصل مباشرة",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot send reset link on rejected request
  await assertFails(
    anonDb.collection("passwordResetRequests").doc(REJ_ID).update({
      resetLinkSent: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Seed an approved-but-already-expired request directly
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("passwordResetRequests").doc(EXP_ID).set({
      requestId: EXP_ID,
      email: CO_EMAIL,
      adminName: "مشرف",
      reason: "FORGOT_PASSWORD",
      status: "APPROVED",
      resetLinkSent: false,
      reviewedByUid: ADMIN_UID,
      reviewedByEmail: ADMIN_EMAIL,
      reviewedAt: new Date(Date.now() - 3600000),
      requestedAt: new Date(Date.now() - 7200000),
      expiresAt: new Date(Date.now() - 60000),
      updatedAt: new Date(Date.now() - 3600000),
    });
  });

  // Cannot send link after expiry
  await assertFails(
    anonDb.collection("passwordResetRequests").doc(EXP_ID).update({
      resetLinkSent: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Marking expired succeeds
  await assertSucceeds(
    anonDb.collection("passwordResetRequests").doc(EXP_ID).update({
      status: "EXPIRED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Approved Admin Emails: pre-approval hash lookup, self-activation, zero-PII privacy, and immediate revocation", async () => {
  const crypto = require("node:crypto");
  const now = new Date(Date.now() - 5000);
  const CO_EMAIL = "preapproved.admin@gmail.com";
  const CO_HASH = crypto.createHash("sha256").update(CO_EMAIL).digest("hex");
  const UNKNOWN_HASH = crypto.createHash("sha256").update("stranger@gmail.com").digest("hex");
  const CO_UID = "preapproved_co_uid";

  const anonDb = testEnv.unauthenticatedContext().firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const coDb = testEnv.authenticatedContext(CO_UID, { email: CO_EMAIL, email_verified: true }).firestore();
  const strangerDb = testEnv.authenticatedContext("stranger_uid", { email: "stranger@gmail.com", email_verified: true }).firestore();

  // 1. Primary Owner adds approved admin email and its SHA-256 lookup hash
  await assertSucceeds(
    ownerDb.collection("admins").doc(CO_EMAIL).set({
      email: CO_EMAIL,
      displayName: "سعيد المشرف",
      phone: "+201022334455",
      suspended: false,
      accountCreated: false,
      activatedUid: "",
      addedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("approvedAdminEmails").doc(CO_HASH).set({
      active: true,
      updatedAt: now,
    })
  );

  // Unauthenticated pre-auth hash lookup works ONLY by exact 64-hex hash; listing is forbidden
  await assertSucceeds(anonDb.collection("approvedAdminEmails").doc(CO_HASH).get());
  await assertSucceeds(anonDb.collection("approvedAdminEmails").doc(UNKNOWN_HASH).get());
  await assertFails(anonDb.collection("approvedAdminEmails").get());
  await assertFails(anonDb.collection("approvedAdminEmails").doc("not_a_hash").get());
  await assertFails(anonDb.collection("admins").doc(CO_EMAIL).get());

  // Non-owner cannot write approvedAdminEmails hash
  await assertFails(
    strangerDb.collection("approvedAdminEmails").doc(UNKNOWN_HASH).set({
      active: true,
      updatedAt: now,
    })
  );
  await assertFails(
    coDb.collection("approvedAdminEmails").doc(UNKNOWN_HASH).set({
      active: true,
      updatedAt: now,
    })
  );

  // 2. Owner of approved email verifies identity and records own activation metadata (no privilege escalation)
  await assertSucceeds(
    coDb.collection("admins").doc(CO_EMAIL).update({
      accountCreated: true,
      activatedUid: CO_UID,
      firstSignInAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Cannot spoof another UID or unsuspend self
  await assertFails(
    coDb.collection("admins").doc(CO_EMAIL).update({
      activatedUid: "someone_else",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    coDb.collection("admins").doc(CO_EMAIL).update({
      suspended: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 3. Pre-approved admin immediately accesses Admin dashboard WITHOUT any adminRequests doc
  await assertSucceeds(coDb.collection("supportThreads").get());

  // 4. Unapproved stranger is strictly denied Admin access, cannot list /admins, and cannot read another admin's doc
  await assertFails(strangerDb.collection("admins").doc(CO_EMAIL).get());
  await assertFails(strangerDb.collection("admins").get());
  const strangerOwnDoc = await assertSucceeds(strangerDb.collection("admins").doc("stranger@gmail.com").get());
  if (strangerOwnDoc.exists) {
    throw new Error("Expected unapproved stranger admin doc to not exist");
  }
  await assertFails(strangerDb.collection("supportThreads").get());

  // 5. Primary Owner deletes approved admin email + hash
  await assertSucceeds(ownerDb.collection("admins").doc(CO_EMAIL).delete());
  await assertSucceeds(ownerDb.collection("approvedAdminEmails").doc(CO_HASH).delete());

  // 6. Existing session is immediately revoked on server rules
  await assertFails(coDb.collection("supportThreads").get());
});

test("Multi-conversation Live Support Chat isolates users, blocks CLOSED writes, and preserves immutable message history", async () => {
  const now = new Date(Date.now() - 5000);
  const CONV_1 = `conv_${ALICE_UID}_11111111`;
  const CONV_2 = `conv_${ALICE_UID}_22222222`;
  const CO_EMAIL = "support.agent@gmail.com";
  const CO_UID = "support_agent_uid";
  const CO2_EMAIL = "support.agent2@gmail.com";
  const CO2_UID = "support_agent2_uid";

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const coDb = testEnv.authenticatedContext(CO_UID, { email: CO_EMAIL, email_verified: true }).firestore();
  const co2Db = testEnv.authenticatedContext(CO2_UID, { email: CO2_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    ownerDb.collection("admins").doc(CO_EMAIL).set({
      email: CO_EMAIL,
      displayName: "موظف دعم 1",
      phone: "",
      suspended: false,
      addedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("admins").doc(CO2_EMAIL).set({
      email: CO2_EMAIL,
      displayName: "موظف دعم 2",
      phone: "",
      suspended: false,
      addedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  const convData = (msg) => ({
    ...validThread(ALICE_UID, now),
    userPhone: "+201001112233",
    userPhotoUrl: "https://example.com/alice.jpg",
    unreadCountForAdmin: 1,
    unreadCountForUser: 0,
    status: "WAITING",
    lastMessage: msg,
  });

  // User creates two separate conversations with unique IDs
  await assertSucceeds(aliceDb.collection("supportThreads").doc(CONV_1).set(convData("استفسار أول")));
  await assertSucceeds(aliceDb.collection("supportThreads").doc(CONV_2).set(convData("استفسار ثاني")));
  await assertSucceeds(
    aliceDb.collection("supportThreads").doc(CONV_1).collection("messages").doc("m1").set(validMessage(ALICE_UID, "USER", "استفسار أول", now))
  );

  // User can list ONLY own conversations via filtered query
  await assertSucceeds(aliceDb.collection("supportThreads").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("supportThreads").get());

  // Cross-user isolation strictly enforced
  await assertFails(bobDb.collection("supportThreads").doc(CONV_1).get());
  await assertFails(bobDb.collection("supportThreads").doc(CONV_1).collection("messages").get());
  await assertFails(bobDb.collection("supportThreads").where("userId", "==", ALICE_UID).get());

  // User cannot create a pre-CLOSED conversation or close their own conversation
  await assertFails(
    aliceDb.collection("supportThreads").doc(`conv_${ALICE_UID}_badclose`).set({
      ...convData("محاولة إغلاق"),
      status: "CLOSED",
    })
  );
  await assertFails(
    aliceDb.collection("supportThreads").doc(CONV_1).update({
      status: "CLOSED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Co-admin 1 replies & claims assignment
  await assertSucceeds(
    coDb.collection("supportThreads").doc(CONV_1).collection("messages").doc("a1").set(
      validMessage(CO_UID, "ADMIN", "تم الاستلام وجاري المتابعة", new Date(Date.now() - 2000))
    )
  );
  await assertSucceeds(
    coDb.collection("supportThreads").doc(CONV_1).update({
      lastMessage: "تم الاستلام وجاري المتابعة",
      lastMediaKind: "NONE",
      lastSenderRole: "ADMIN",
      hasUnreadForAdmin: false,
      hasUnreadForUser: true,
      unreadCountForAdmin: 0,
      unreadCountForUser: 1,
      status: "REPLIED",
      assignedAdminUid: CO_UID,
      assignedAdminName: "موظف دعم 1",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Co-admin 2 cannot hijack assignment belonging to Co-admin 1
  await assertFails(
    co2Db.collection("supportThreads").doc(CONV_1).update({
      assignedAdminUid: CO2_UID,
      assignedAdminName: "موظف دعم 2",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Primary Owner can reassign or close conversation
  await assertSucceeds(
    ownerDb.collection("supportThreads").doc(CONV_1).update({
      status: "CLOSED",
      hasUnreadForAdmin: false,
      unreadCountForAdmin: 0,
      closedAt: new Date(Date.now() - 1000),
      closedByUid: ADMIN_UID,
      closedByName: "المالك",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // User CANNOT send new messages or reopen a CLOSED conversation
  await assertFails(
    aliceDb.collection("supportThreads").doc(CONV_1).collection("messages").doc("m_after_close").set(
      validMessage(ALICE_UID, "USER", "رسالة بعد الإغلاق", new Date(Date.now() - 500))
    )
  );
  await assertFails(
    aliceDb.collection("supportThreads").doc(CONV_1).update({
      lastMessage: "إعادة فتح",
      lastSenderRole: "USER",
      hasUnreadForAdmin: true,
      status: "OPEN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // History is preserved for users and messages remain strictly immutable (even owner cannot edit)
  await assertSucceeds(aliceDb.collection("supportThreads").doc(CONV_1).collection("messages").get());
  await assertFails(aliceDb.collection("supportThreads").doc(CONV_1).collection("messages").doc("m1").delete());
  await assertFails(aliceDb.collection("supportThreads").doc(CONV_1).delete());
  await assertFails(ownerDb.collection("supportThreads").doc(CONV_1).collection("messages").doc("m1").update({ text: "edit" }));

  // User can STILL post in their second OPEN conversation (CONV_2)
  await assertSucceeds(
    aliceDb.collection("supportThreads").doc(CONV_2).collection("messages").doc("m2").set(
      validMessage(ALICE_UID, "USER", "رسالة جديدة في محادثة مفتوحة", new Date(Date.now() - 500))
    )
  );

  // Verified admin/owner can completely cancel/delete a conversation and its messages
  await assertSucceeds(ownerDb.collection("supportThreads").doc(CONV_1).collection("messages").doc("m1").delete());
  await assertSucceeds(ownerDb.collection("supportThreads").doc(CONV_1).collection("messages").doc("a1").delete());
  await assertSucceeds(ownerDb.collection("supportThreads").doc(CONV_1).delete());
});

test("Security audit logs accept Owner-only ADMIN_REVOKED and ADMIN_SUSPENDED entries with rev_ IDs", async () => {
  const now = new Date(Date.now() - 2000);
  const CO_EMAIL = "revoked.admin@gmail.com";
  const REV_ID = "rev_0123456789abcdef0123";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const coAdminDb = testEnv.authenticatedContext("co_admin_uid", {
    email: "coadmin@gmail.com",
    email_verified: true,
    admin: true,
  }).firestore();
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const revokedLog = (actorUid, actorEmail, actorRole, action = "ADMIN_REVOKED") => ({
    action,
    requestId: REV_ID,
    targetEmail: CO_EMAIL,
    targetName: "أدمن سابق",
    actorUid,
    actorEmail,
    actorRole,
    details: "تم إلغاء الصلاحية وإعادة تعيين المحادثات",
    createdAt: now,
  });

  // Non-owners cannot write ADMIN_REVOKED or ADMIN_SUSPENDED logs
  await assertFails(
    aliceDb.collection("securityAuditLogs").doc("log_rev_bad_1").set(
      revokedLog(ALICE_UID, "alice@example.com", "OWNER")
    )
  );
  await assertFails(
    coAdminDb.collection("securityAuditLogs").doc("log_rev_bad_2").set(
      revokedLog("co_admin_uid", "coadmin@gmail.com", "OWNER")
    )
  );

  // Malformed requestId rejected even for Primary Owner
  await assertFails(
    ownerDb.collection("securityAuditLogs").doc("log_rev_bad_id").set({
      ...revokedLog(ADMIN_UID, ADMIN_EMAIL, "OWNER"),
      requestId: "bad_id",
    })
  );

  // Primary Owner succeeds for both ADMIN_REVOKED and ADMIN_SUSPENDED
  await assertSucceeds(
    ownerDb.collection("securityAuditLogs").doc("log_rev_ok_1").set(
      revokedLog(ADMIN_UID, ADMIN_EMAIL, "OWNER", "ADMIN_REVOKED")
    )
  );
  await assertSucceeds(
    ownerDb.collection("securityAuditLogs").doc("log_susp_ok_1").set(
      revokedLog(ADMIN_UID, ADMIN_EMAIL, "OWNER", "ADMIN_SUSPENDED")
    )
  );
});

test("Forum posts support LINK, IMAGE, and VIDEO Firebase Storage fields while rejecting insecure URLs", async () => {
  const now = new Date(Date.now() - 2000);
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  // Valid external LINK post
  await assertSucceeds(
    ownerDb.collection("forumPosts").doc("post_link_1").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "مقال نافع",
      mediaKind: "LINK",
      linkUrl: "https://example.com/article",
      linkTitle: "اقرأ المقال كاملاً",
      createdAt: now,
    })
  );

  // Valid IMAGE post stored in Firebase Storage
  await assertSucceeds(
    ownerDb.collection("forumPosts").doc("post_img_1").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "صورة المسجد",
      mediaKind: "IMAGE",
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/forum%2Fimages%2F1.jpg?alt=media",
      mediaStoragePath: "forum/images/1.jpg",
      createdAt: now,
    })
  );

  // Valid VIDEO post stored in Firebase Storage with thumbnail & duration
  await assertSucceeds(
    ownerDb.collection("forumPosts").doc("post_vid_1").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "مقطع تلاوة",
      mediaKind: "VIDEO",
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/forum%2Fvideos%2F1.mp4?alt=media",
      mediaStoragePath: "forum/videos/1.mp4",
      thumbnailUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/forum%2Fthumbnails%2F1.jpg?alt=media",
      videoDurationMs: 45000,
      createdAt: now,
    })
  );

  // Insecure http:// linkUrl and mediaUrl rejected
  await assertFails(
    ownerDb.collection("forumPosts").doc("post_bad_http_link").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "رابط غير آمن",
      mediaKind: "LINK",
      linkUrl: "http://example.com/article",
      createdAt: now,
    })
  );
  await assertFails(
    ownerDb.collection("forumPosts").doc("post_bad_http_media").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "صورة غير آمنة",
      mediaKind: "IMAGE",
      mediaUrl: "http://example.com/img.jpg",
      mediaStoragePath: "forum/images/bad.jpg",
      createdAt: now,
    })
  );
  // Storage path outside forum/ rejected
  await assertFails(
    ownerDb.collection("forumPosts").doc("post_bad_path").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "مسار غير مسموح",
      mediaKind: "IMAGE",
      mediaUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/private%2F1.jpg?alt=media",
      mediaStoragePath: "private/1.jpg",
      createdAt: now,
    })
  );
  // Valid FILE attachment post stored in Firebase Storage under forum/files/
  await assertSucceeds(
    ownerDb.collection("forumPosts").doc("post_file_1").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "جدول الأذكار",
      mediaKind: "FILE",
      fileUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/forum%2Ffiles%2Fguide.pdf?alt=media",
      fileName: "guide.pdf",
      fileMimeType: "application/pdf",
      fileSizeBytes: 124500,
      mediaStoragePath: "forum/files/guide.pdf",
      createdAt: now,
    })
  );
  // Valid APK attachment post stored in Firebase Storage under forum/files/ (<= 100 MB)
  await assertSucceeds(
    ownerDb.collection("forumPosts").doc("post_apk_1").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "تحديث تطبيق صلاتي",
      mediaKind: "FILE",
      fileUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/forum%2Ffiles%2FSalati.apk?alt=media",
      fileName: "Salati.apk",
      fileMimeType: "application/vnd.android.package-archive",
      fileSizeBytes: 36700160,
      mediaStoragePath: "forum/files/Salati.apk",
      createdAt: now,
    })
  );
  // Insecure http:// fileUrl and oversized fileSizeBytes (> 100 MB) rejected
  await assertFails(
    ownerDb.collection("forumPosts").doc("post_bad_file_url").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "ملف غير آمن",
      mediaKind: "FILE",
      fileUrl: "http://example.com/guide.pdf",
      fileName: "guide.pdf",
      createdAt: now,
    })
  );
  await assertFails(
    ownerDb.collection("forumPosts").doc("post_huge_file").set({
      authorId: ADMIN_UID,
      authorName: "إدارة صلاتي",
      text: "ملف ضخم",
      mediaKind: "FILE",
      fileUrl: "https://firebasestorage.googleapis.com/v0/b/test/o/forum%2Ffiles%2Fbig.zip?alt=media",
      fileName: "big.zip",
      fileSizeBytes: 120000000,
      createdAt: now,
    })
  );
});

test("Extended prayerOverrides fields and prayer/Hijri audit logs stay strictly Owner-only and validated", async () => {
  const now = new Date(Date.now() - 2000);
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const coAdminDb = testEnv.authenticatedContext("co_admin_prayer", {
    email: "co.prayer@gmail.com",
    email_verified: true,
    admin: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  const fullDoc = (uid, overrides = {}) => ({
    fajrOffsetMin: -5,
    sunriseOffsetMin: 0,
    dhuhrOffsetMin: 0,
    asrOffsetMin: 0,
    maghribOffsetMin: 2,
    ishaOffsetMin: 0,
    fajrFixedTime: "",
    sunriseFixedTime: "",
    dhuhrFixedTime: "",
    asrFixedTime: "",
    maghribFixedTime: "",
    ishaFixedTime: "",
    hijriDayOffset: -1,
    gregorianDayOffset: 0,
    autoUpdateEnabled: true,
    defaultCityName: "القاهرة",
    defaultCountryName: "مصر",
    defaultCalculationMethod: "EGYPT",
    defaultAsrMadhab: "SHAFI",
    manualRefreshSeq: 3,
    updatedByUid: uid,
    updatedByEmail: ADMIN_EMAIL,
    updatedAt: now,
    ...overrides,
  });

  // Owner succeeds with all new optional fields
  await assertSucceeds(ownerDb.collection("appConfig").doc("prayerOverrides").set(fullDoc(ADMIN_UID)));

  // Reject invalid calculation method, Asr madhab, negative refresh seq, and oversized city name
  await assertFails(ownerDb.collection("appConfig").doc("prayerOverrides").set(fullDoc(ADMIN_UID, { defaultCalculationMethod: "UNKNOWN" })));
  await assertFails(ownerDb.collection("appConfig").doc("prayerOverrides").set(fullDoc(ADMIN_UID, { defaultAsrMadhab: "MALIKI_INVALID" })));
  await assertFails(ownerDb.collection("appConfig").doc("prayerOverrides").set(fullDoc(ADMIN_UID, { manualRefreshSeq: -1 })));
  await assertFails(ownerDb.collection("appConfig").doc("prayerOverrides").set(fullDoc(ADMIN_UID, { defaultCityName: "س".repeat(85) })));

  // Regular admin and user denied
  await assertFails(coAdminDb.collection("appConfig").doc("prayerOverrides").set(fullDoc("co_admin_prayer")));
  await assertFails(aliceDb.collection("appConfig").doc("prayerOverrides").set(fullDoc(ALICE_UID)));

  const cfgLog = (actorUid, action, requestId = "cfg_0123456789abcdef0123") => ({
    action,
    requestId,
    targetEmail: ADMIN_EMAIL,
    targetName: "إعدادات المواقيت والتاريخ",
    actorUid,
    actorEmail: ADMIN_EMAIL,
    actorRole: "OWNER",
    details: "تقديم الفجر -5 دقائق وتأخير التاريخ الهجري يوماً",
    createdAt: now,
  });

  // Non-owner cannot write prayer/Hijri audit log entries
  await assertFails(coAdminDb.collection("securityAuditLogs").doc("log_cfg_bad_1").set(cfgLog("co_admin_prayer", "PRAYER_SETTINGS_UPDATED")));
  await assertFails(aliceDb.collection("securityAuditLogs").doc("log_cfg_bad_2").set(cfgLog(ALICE_UID, "HIJRI_DATE_UPDATED")));

  // Bad requestId rejected even for Owner
  await assertFails(ownerDb.collection("securityAuditLogs").doc("log_cfg_bad_id").set(cfgLog(ADMIN_UID, "PRAYER_SETTINGS_UPDATED", "wrong_123")));

  // Owner succeeds for all 4 prayer/Hijri audit actions
  await assertSucceeds(ownerDb.collection("securityAuditLogs").doc("log_cfg_ok_1").set(cfgLog(ADMIN_UID, "PRAYER_SETTINGS_UPDATED")));
  await assertSucceeds(ownerDb.collection("securityAuditLogs").doc("log_cfg_ok_2").set(cfgLog(ADMIN_UID, "HIJRI_DATE_UPDATED")));
  await assertSucceeds(ownerDb.collection("securityAuditLogs").doc("log_cfg_ok_3").set(cfgLog(ADMIN_UID, "PRAYER_TIMES_RESET")));
  await assertSucceeds(ownerDb.collection("securityAuditLogs").doc("log_cfg_ok_4").set(cfgLog(ADMIN_UID, "PRAYER_MANUAL_REFRESH")));
});

test("adminProfiles allows self read/write for verified admins & Owner, denies others, and lets Owner delete on admin removal", async () => {
  const now = new Date(Date.now() - 5000);
  const CO_UID = "co_admin_profile_uid";
  const CO_EMAIL = "co.profile@gmail.com";
  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const coDb = testEnv.authenticatedContext(CO_UID, { email: CO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const anonDb = testEnv.unauthenticatedContext().firestore();

  // Owner registers co-admin
  await assertSucceeds(
    ownerDb.collection("admins").doc(CO_EMAIL).set({
      email: CO_EMAIL,
      displayName: "سارة أحمد",
      phone: "+201012345678",
      suspended: false,
      addedByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular users & unauthenticated users cannot read/write adminProfiles
  await assertFails(anonDb.collection("adminProfiles").doc(CO_UID).get());
  await assertFails(
    aliceDb.collection("adminProfiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "مستخدم عادي",
      phone: "+201012345678",
      email: "alice@example.com",
      updatedAt: now,
    })
  );

  // Co-admin creates and updates own adminProfile
  await assertSucceeds(
    coDb.collection("adminProfiles").doc(CO_UID).set({
      userId: CO_UID,
      displayName: "سارة أحمد",
      phone: "+201012345678",
      email: CO_EMAIL,
      updatedAt: now,
    })
  );
  await assertSucceeds(coDb.collection("adminProfiles").doc(CO_UID).get());
  await assertSucceeds(
    coDb.collection("adminProfiles").doc(CO_UID).update({
      displayName: "سارة محمد",
      phone: "+201099887766",
      email: CO_EMAIL,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Co-admin cannot list all adminProfiles, cannot write Owner's profile, and cannot delete
  await assertFails(coDb.collection("adminProfiles").get());
  await assertFails(
    coDb.collection("adminProfiles").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      displayName: "مخترق",
      phone: "+201011112222",
      updatedAt: now,
    })
  );
  await assertFails(coDb.collection("adminProfiles").doc(CO_UID).delete());

  // Primary Owner creates own adminProfile, reads & lists all adminProfiles
  await assertSucceeds(
    ownerDb.collection("adminProfiles").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      displayName: "محمد عماد",
      phone: "+201000001111",
      email: ADMIN_EMAIL,
      updatedAt: now,
    })
  );
  await assertSucceeds(ownerDb.collection("adminProfiles").doc(CO_UID).get());
  await assertSucceeds(ownerDb.collection("adminProfiles").get());

  // Co-admin cannot read Owner's adminProfile
  await assertFails(coDb.collection("adminProfiles").doc(ADMIN_UID).get());

  // Owner removes co-admin completely (admins + adminProfiles + adminRequests)
  await assertSucceeds(
    coDb.collection("adminRequests").doc(CO_UID).set({
      userId: CO_UID,
      email: CO_EMAIL,
      displayName: "سارة أحمد",
      phone: "+201012345678",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(ownerDb.collection("admins").doc(CO_EMAIL).delete());
  await assertSucceeds(ownerDb.collection("adminProfiles").doc(CO_UID).delete());
  await assertSucceeds(ownerDb.collection("adminRequests").doc(CO_UID).delete());
  const deletedProfile = await ownerDb.collection("adminProfiles").doc(CO_UID).get();
  if (deletedProfile.exists) {
    throw new Error("Expected removed admin profile to be deleted");
  }
});

test("3-tier roles: OWNER controls roles/removals, MANAGER adds ADMIN only and monitors, ADMIN cannot add anyone", async () => {
  const now = new Date(Date.now() - 5000);
  const MANAGER_UID = "manager_uid_1";
  const MANAGER_EMAIL = "manager.one@gmail.com";
  const MANAGER2_EMAIL = "manager.two@gmail.com";
  const SUPERVISOR_UID = "supervisor_uid_1";
  const SUPERVISOR_EMAIL = "supervisor.one@gmail.com";
  const NEW_SUPERVISOR_EMAIL = "supervisor.two@gmail.com";
  const NEW_MANAGER_EMAIL = "manager.illegal@gmail.com";
  const APPLICANT_UID = "applicant_uid_1";
  const APPLICANT_EMAIL = "applicant.one@gmail.com";
  const REJECTED_UID = "rejected_uid_1";
  const REJECTED_EMAIL = "rejected.one@gmail.com";
  const fakeHash = "a".repeat(64);
  const fakeHash2 = "b".repeat(64);

  const ownerDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const managerDb = testEnv.authenticatedContext(MANAGER_UID, { email: MANAGER_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(SUPERVISOR_UID, { email: SUPERVISOR_EMAIL, email_verified: true }).firestore();
  const applicantDb = testEnv.authenticatedContext(APPLICANT_UID, { email: APPLICANT_EMAIL, email_verified: true }).firestore();
  const rejectedDb = testEnv.authenticatedContext(REJECTED_UID, { email: REJECTED_EMAIL, email_verified: true }).firestore();

  // Owner creates Manager, second Manager, and Supervisor
  await assertSucceeds(ownerDb.collection("admins").doc(MANAGER_EMAIL).set({
    email: MANAGER_EMAIL,
    displayName: "المدير الأول",
    phone: "+201000000001",
    role: "MANAGER",
    suspended: false,
    addedByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  }));
  await assertSucceeds(ownerDb.collection("admins").doc(MANAGER2_EMAIL).set({
    email: MANAGER2_EMAIL,
    displayName: "المدير الثاني",
    phone: "+201000000002",
    role: "MANAGER",
    suspended: false,
    addedByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  }));
  await assertSucceeds(ownerDb.collection("admins").doc(SUPERVISOR_EMAIL).set({
    email: SUPERVISOR_EMAIL,
    displayName: "المشرف الأول",
    phone: "+201000000003",
    role: "ADMIN",
    suspended: false,
    addedByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  }));

  // Applicants submit PENDING requests
  await assertSucceeds(applicantDb.collection("adminRequests").doc(APPLICANT_UID).set({
    userId: APPLICANT_UID,
    email: APPLICANT_EMAIL,
    displayName: "متقدم جديد",
    phone: "+201000000010",
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
  }));
  await assertSucceeds(rejectedDb.collection("adminRequests").doc(REJECTED_UID).set({
    userId: REJECTED_UID,
    email: REJECTED_EMAIL,
    displayName: "متقدم مرفوض",
    phone: "+201000000011",
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
  }));
  await assertSucceeds(ownerDb.collection("adminRequests").doc(REJECTED_UID).update({
    status: "REJECTED",
    updatedAt: new Date(Date.now() - 1000),
  }));

  // MANAGER CAN read monitoring collections
  await assertSucceeds(managerDb.collection("admins").get());
  await assertSucceeds(managerDb.collection("adminRequests").get());
  await assertSucceeds(managerDb.collection("adminProfiles").get());
  await assertSucceeds(managerDb.collection("userDirectory").get());
  await assertSucceeds(managerDb.collection("securityAuditLogs").get());

  // MANAGER CAN add a normal ADMIN supervisor (active)
  await assertSucceeds(managerDb.collection("admins").doc(NEW_SUPERVISOR_EMAIL).set({
    email: NEW_SUPERVISOR_EMAIL,
    displayName: "مشرف جديد",
    phone: "+201000000020",
    role: "ADMIN",
    suspended: false,
    addedByUid: MANAGER_UID,
    createdAt: now,
    updatedAt: now,
  }));
  await assertSucceeds(managerDb.collection("approvedAdminEmails").doc(fakeHash).set({
    active: true,
    updatedAt: now,
  }));

  // MANAGER CAN edit normal ADMIN metadata (name/phone) without touching role/suspended
  await assertSucceeds(managerDb.collection("admins").doc(SUPERVISOR_EMAIL).update({
    displayName: "المشرف الأول المحدث",
    updatedAt: new Date(Date.now() - 1000),
  }));

  // MANAGER CAN approve a PENDING request and grant ADMIN badge
  await assertSucceeds(managerDb.collection("adminRequests").doc(APPLICANT_UID).update({
    status: "APPROVED",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertSucceeds(managerDb.collection("verifiedAdmins").doc(APPLICANT_UID).set({
    userId: APPLICANT_UID,
    role: "ADMIN",
    updatedAt: now,
  }));

  // MANAGER CAN update prayerOverrides and write MANAGER audit log
  await assertSucceeds(managerDb.collection("appConfig").doc("prayerOverrides").set({
    fajrOffsetMin: 2,
    sunriseOffsetMin: 0,
    dhuhrOffsetMin: 0,
    asrOffsetMin: 0,
    maghribOffsetMin: 0,
    ishaOffsetMin: 0,
    fajrFixedTime: "",
    sunriseFixedTime: "",
    dhuhrFixedTime: "",
    asrFixedTime: "",
    maghribFixedTime: "",
    ishaFixedTime: "",
    hijriDayOffset: 0,
    gregorianDayOffset: 0,
    updatedByUid: MANAGER_UID,
    updatedByEmail: MANAGER_EMAIL,
    updatedAt: now,
  }));
  await assertSucceeds(managerDb.collection("securityAuditLogs").doc("log_mgr_ok_1").set({
    action: "PRAYER_SETTINGS_UPDATED",
    requestId: "cfg_" + "1".repeat(20),
    targetEmail: MANAGER_EMAIL,
    targetName: "إعدادات المواقيت",
    actorUid: MANAGER_UID,
    actorEmail: MANAGER_EMAIL,
    actorRole: "MANAGER",
    details: "تحديث من المدير",
    createdAt: now,
  }));

  // MANAGER CANNOT create a MANAGER or suspended ADMIN
  await assertFails(managerDb.collection("admins").doc(NEW_MANAGER_EMAIL).set({
    email: NEW_MANAGER_EMAIL,
    displayName: "مدير غير مصرح",
    phone: "+201000000030",
    role: "MANAGER",
    suspended: false,
    addedByUid: MANAGER_UID,
    createdAt: now,
    updatedAt: now,
  }));
  await assertFails(managerDb.collection("approvedAdminEmails").doc(fakeHash2).set({
    active: false,
    updatedAt: now,
  }));

  // MANAGER CANNOT promote ADMIN to MANAGER, edit another MANAGER, or suspend anyone
  await assertFails(managerDb.collection("admins").doc(SUPERVISOR_EMAIL).update({
    role: "MANAGER",
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(managerDb.collection("admins").doc(SUPERVISOR_EMAIL).update({
    suspended: true,
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(managerDb.collection("admins").doc(MANAGER2_EMAIL).update({
    displayName: "محاولة تعديل مدير",
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(managerDb.collection("admins").doc(MANAGER2_EMAIL).update({
    role: "ADMIN",
    updatedAt: new Date(Date.now() - 500),
  }));

  // MANAGER CANNOT delete any admin, manager, approved email, request, or verified badge
  await assertFails(managerDb.collection("admins").doc(SUPERVISOR_EMAIL).delete());
  await assertFails(managerDb.collection("admins").doc(MANAGER2_EMAIL).delete());
  await assertFails(managerDb.collection("approvedAdminEmails").doc(fakeHash).delete());
  await assertFails(managerDb.collection("adminRequests").doc(REJECTED_UID).delete());
  await assertFails(managerDb.collection("verifiedAdmins").doc(APPLICANT_UID).delete());

  // MANAGER CANNOT re-approve a REJECTED request, grant MANAGER badge, or spoof OWNER audit log
  await assertFails(managerDb.collection("adminRequests").doc(REJECTED_UID).update({
    status: "APPROVED",
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(managerDb.collection("verifiedAdmins").doc(APPLICANT_UID).set({
    userId: APPLICANT_UID,
    role: "MANAGER",
    updatedAt: now,
  }));
  await assertFails(managerDb.collection("securityAuditLogs").doc("log_mgr_spoof_1").set({
    action: "PRAYER_SETTINGS_UPDATED",
    requestId: "cfg_" + "2".repeat(20),
    targetEmail: MANAGER_EMAIL,
    targetName: "تزوير",
    actorUid: MANAGER_UID,
    actorEmail: MANAGER_EMAIL,
    actorRole: "OWNER",
    details: "تزوير الدور",
    createdAt: now,
  }));
  await assertFails(managerDb.collection("securityAuditLogs").doc("log_mgr_revoke_1").set({
    action: "ADMIN_ROLE_CHANGED",
    requestId: "rev_" + "3".repeat(20),
    targetEmail: SUPERVISOR_EMAIL,
    targetName: "مشرف",
    actorUid: MANAGER_UID,
    actorEmail: MANAGER_EMAIL,
    actorRole: "MANAGER",
    details: "غير مصرح",
    createdAt: now,
  }));

  // Regular ADMIN CANNOT list monitoring collections or add anyone
  await assertFails(adminDb.collection("admins").get());
  await assertFails(adminDb.collection("adminRequests").get());
  await assertFails(adminDb.collection("adminProfiles").get());
  await assertFails(adminDb.collection("userDirectory").get());
  await assertFails(adminDb.collection("securityAuditLogs").get());
  await assertFails(adminDb.collection("admins").doc("illegal.admin@gmail.com").set({
    email: "illegal.admin@gmail.com",
    displayName: "غير مصرح",
    phone: "+201000000099",
    role: "ADMIN",
    suspended: false,
    addedByUid: SUPERVISOR_UID,
    createdAt: now,
    updatedAt: now,
  }));

  // OWNER CAN change roles, suspend, and delete both Supervisor and Manager
  await assertSucceeds(ownerDb.collection("admins").doc(SUPERVISOR_EMAIL).update({
    role: "MANAGER",
    updatedAt: new Date(Date.now() - 400),
  }));
  await assertSucceeds(ownerDb.collection("verifiedAdmins").doc(APPLICANT_UID).set({
    userId: APPLICANT_UID,
    role: "MANAGER",
    updatedAt: now,
  }));
  await assertSucceeds(ownerDb.collection("securityAuditLogs").doc("log_owner_role_1").set({
    action: "ADMIN_ROLE_CHANGED",
    requestId: "rev_" + "4".repeat(20),
    targetEmail: SUPERVISOR_EMAIL,
    targetName: "المشرف الأول",
    actorUid: ADMIN_UID,
    actorEmail: ADMIN_EMAIL,
    actorRole: "OWNER",
    details: "ترقية إلى مدير",
    createdAt: now,
  }));
  await assertSucceeds(ownerDb.collection("admins").doc(MANAGER2_EMAIL).delete());
  await assertSucceeds(ownerDb.collection("admins").doc(SUPERVISOR_EMAIL).delete());
  await assertSucceeds(ownerDb.collection("adminRequests").doc(REJECTED_UID).delete());
  await assertSucceeds(ownerDb.collection("approvedAdminEmails").doc(fakeHash).delete());
  await assertSucceeds(ownerDb.collection("verifiedAdmins").doc(APPLICANT_UID).delete());
});

