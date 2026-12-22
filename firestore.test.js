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

  // Anyone can read serverStatus
  await assertSucceeds(anonDb.collection("appConfig").doc("serverStatus").get());
  await assertSucceeds(aliceDb.collection("appConfig").doc("serverStatus").get());

  // Listing appConfig or deleting serverStatus is denied
  await assertFails(ownerDb.collection("appConfig").get());
  await assertFails(ownerDb.collection("appConfig").doc("serverStatus").delete());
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





