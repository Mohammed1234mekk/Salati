const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const admin = require("firebase-admin");
const { getFirestore, FieldValue, Timestamp } = require("firebase-admin/firestore");
const crypto = require("crypto");

admin.initializeApp();

const DATABASE_ID = "ai-studio-android-7c9dfa6e-c288-4819-bbd4-a6672e760fdf";
const PRIMARY_OWNER_EMAIL = "mohammedemad14112012@gmail.com";
const REQUESTS_COL = "passwordResetRequests";
const AUDIT_COL = "securityAuditLogs";
const APPROVAL_TTL_MINUTES = 15;
const PENDING_TTL_MS = 24 * 60 * 60 * 1000;

function db() {
  return getFirestore(DATABASE_ID);
}

function assertPrimaryOwner(auth) {
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const email = (auth.token.email || "").trim().toLowerCase();
  const isOwner = auth.token.owner === true ||
    (auth.token.email_verified === true && email === PRIMARY_OWNER_EMAIL);
  if (!isOwner) {
    throw new HttpsError("permission-denied", "Strictly Primary Owner only.");
  }
  return { uid: auth.uid, email };
}

function normalizeEmail(raw) {
  const email = String(raw || "").trim().toLowerCase();
  const valid = /^[a-z0-9._%+\-]+@[a-z0-9.\-]+\.[a-z]{2,}$/.test(email);
  if (!valid || email.length > 160) {
    throw new HttpsError("invalid-argument", "Invalid email address.");
  }
  return email;
}

async function writeAuditLog(entry) {
  const logId = "log_" + crypto.randomBytes(10).toString("hex");
  await db().collection(AUDIT_COL).doc(logId).set({
    ...entry,
    createdAt: FieldValue.serverTimestamp(),
  });
}

/**
 * 1) Admin submits a forgot-password request (creates PENDING request only).
 * Never stores plaintext passwords or sends a reset link before Owner approval.
 */
exports.requestAdminPasswordReset = onCall(async (request) => {
  const email = normalizeEmail(request.data?.email);
  if (email === PRIMARY_OWNER_EMAIL) {
    throw new HttpsError("failed-precondition", "Primary owner recovery must use direct console/account recovery.");
  }

  const adminDoc = await db().collection("admins").doc(email).get();
  if (!adminDoc.exists || adminDoc.data()?.suspended === true) {
    // Return uniform response to prevent account enumeration
    throw new HttpsError("failed-precondition", "Unable to create password reset request for this email.");
  }

  const requestId = "pwr_" + crypto.randomBytes(16).toString("hex");
  const adminData = adminDoc.data() || {};
  const expiresAt = Timestamp.fromMillis(Date.now() + PENDING_TTL_MS);

  await db().collection(REQUESTS_COL).doc(requestId).set({
    requestId,
    email,
    adminName: String(adminData.displayName || email.split("@")[0]).slice(0, 80),
    photoUrl: typeof adminData.photoUrl === "string" && adminData.photoUrl.startsWith("https://")
      ? adminData.photoUrl.slice(0, 500)
      : "",
    reason: "FORGOT_PASSWORD",
    status: "PENDING",
    resetLinkSent: false,
    requestedAt: FieldValue.serverTimestamp(),
    expiresAt,
    updatedAt: FieldValue.serverTimestamp(),
  });

  await writeAuditLog({
    action: "RESET_REQUESTED",
    requestId,
    targetEmail: email,
    targetName: String(adminData.displayName || email.split("@")[0]).slice(0, 80),
    actorUid: request.auth?.uid || "",
    actorEmail: email,
    actorRole: "ADMIN_APPLICANT",
    details: "طلب إعادة تعيين كلمة المرور بانتظار موافقة المالك (Cloud Function)",
  });

  return { requestId, status: "PENDING" };
});

/**
 * 2) Primary Owner approves or rejects a pending admin password reset request.
 */
exports.reviewAdminPasswordReset = onCall(async (request) => {
  const owner = assertPrimaryOwner(request.auth);
  const requestId = String(request.data?.requestId || "").trim();
  const decision = String(request.data?.decision || "").trim().toUpperCase();
  const rejectionNote = String(request.data?.rejectionNote || "").trim().slice(0, 200);

  if (!/^pwr_[a-f0-9]{32}$/.test(requestId)) {
    throw new HttpsError("invalid-argument", "Invalid requestId.");
  }
  if (decision !== "APPROVED" && decision !== "REJECTED") {
    throw new HttpsError("invalid-argument", "Decision must be APPROVED or REJECTED.");
  }

  const ref = db().collection(REQUESTS_COL).doc(requestId);
  const snap = await ref.get();
  if (!snap.exists) {
    throw new HttpsError("not-found", "Password reset request not found.");
  }
  const existing = snap.data();
  if (existing.status !== "PENDING") {
    throw new HttpsError("failed-precondition", "Request has already been reviewed.");
  }
  if (existing.email === owner.email) {
    throw new HttpsError("permission-denied", "Cannot self-approve password reset.");
  }

  if (decision === "APPROVED") {
    const expiresAt = Timestamp.fromMillis(Date.now() + APPROVAL_TTL_MINUTES * 60 * 1000);
    await ref.update({
      status: "APPROVED",
      reviewedByUid: owner.uid,
      reviewedByEmail: owner.email,
      reviewedAt: FieldValue.serverTimestamp(),
      expiresAt,
      updatedAt: FieldValue.serverTimestamp(),
    });
    await writeAuditLog({
      action: "RESET_APPROVED",
      requestId,
      targetEmail: existing.email,
      targetName: existing.adminName || "",
      actorUid: owner.uid,
      actorEmail: owner.email,
      actorRole: "OWNER",
      details: `وافق المالك الأساسي (صلاحية ${APPROVAL_TTL_MINUTES} دقيقة)`,
    });
    return { status: "APPROVED", expiresAtMillis: expiresAt.toMillis() };
  }

  const updates = {
    status: "REJECTED",
    reviewedByUid: owner.uid,
    reviewedByEmail: owner.email,
    reviewedAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  };
  if (rejectionNote) updates.rejectionNote = rejectionNote;
  await ref.update(updates);

  await writeAuditLog({
    action: "RESET_REJECTED",
    requestId,
    targetEmail: existing.email,
    targetName: existing.adminName || "",
    actorUid: owner.uid,
    actorEmail: owner.email,
    actorRole: "OWNER",
    details: rejectionNote
      ? `رفض المالك الأساسي الطلب: ${rejectionNote}`
      : "رفض المالك الأساسي طلب إعادة تعيين كلمة المرور",
  });
  return { status: "REJECTED" };
});

/**
 * 3) Verifies Owner approval + expiry + single-use flag and generates a Firebase Auth
 * password reset link (still requiring proof of email ownership).
 */
exports.issueApprovedPasswordResetLink = onCall(async (request) => {
  const requestId = String(request.data?.requestId || "").trim();
  if (!/^pwr_[a-f0-9]{32}$/.test(requestId)) {
    throw new HttpsError("invalid-argument", "Invalid requestId.");
  }

  const ref = db().collection(REQUESTS_COL).doc(requestId);
  const snap = await ref.get();
  if (!snap.exists) {
    throw new HttpsError("not-found", "Request not found.");
  }
  const existing = snap.data();
  if (existing.status !== "APPROVED") {
    throw new HttpsError("failed-precondition", "Owner approval is required first.");
  }
  if (existing.resetLinkSent === true) {
    throw new HttpsError("already-exists", "Reset link has already been issued.");
  }
  if (existing.expiresAt && existing.expiresAt.toMillis() < Date.now()) {
    await ref.update({ status: "EXPIRED", updatedAt: FieldValue.serverTimestamp() });
    await writeAuditLog({
      action: "RESET_EXPIRED",
      requestId,
      targetEmail: existing.email,
      targetName: existing.adminName || "",
      actorUid: "system",
      actorEmail: "",
      actorRole: "SYSTEM",
      details: "انتهت صلاحية الموافقة قبل إرسال الرابط",
    });
    throw new HttpsError("deadline-exceeded", "Approval expired. Submit a new request.");
  }

  await ref.update({
    resetLinkSent: true,
    updatedAt: FieldValue.serverTimestamp(),
  });

  const resetLink = await admin.auth().generatePasswordResetLink(existing.email);

  await writeAuditLog({
    action: "RESET_LINK_SENT",
    requestId,
    targetEmail: existing.email,
    targetName: existing.adminName || "",
    actorUid: request.auth?.uid || "",
    actorEmail: existing.email,
    actorRole: "ADMIN_APPLICANT",
    details: "تم إصدار رابط إعادة التعيين عبر Firebase Auth (Cloud Function)",
  });

  // Return status only — deliver resetLink strictly via email transport in production
  return { status: "LINK_READY", email: existing.email, hasLink: Boolean(resetLink) };
});

/**
 * 4) Scheduled cleanup marking expired PENDING/APPROVED requests as EXPIRED.
 */
exports.expireStalePasswordResetRequests = onSchedule("every 15 minutes", async () => {
  const now = Timestamp.now();
  const snap = await db()
    .collection(REQUESTS_COL)
    .where("status", "in", ["PENDING", "APPROVED"])
    .where("expiresAt", "<", now)
    .get();

  const batch = db().batch();
  for (const doc of snap.docs) {
    batch.update(doc.ref, {
      status: "EXPIRED",
      updatedAt: FieldValue.serverTimestamp(),
    });
    const logRef = db().collection(AUDIT_COL).doc("log_" + crypto.randomBytes(10).toString("hex"));
    const data = doc.data();
    batch.set(logRef, {
      action: "RESET_EXPIRED",
      requestId: doc.id,
      targetEmail: data.email || "",
      targetName: data.adminName || "",
      actorUid: "system",
      actorEmail: "",
      actorRole: "SYSTEM",
      details: "انتهت صلاحية الطلب تلقائياً",
      createdAt: FieldValue.serverTimestamp(),
    });
  }
  if (!snap.empty) {
    await batch.commit();
  }
});

function sha256Hex(value) {
  return crypto.createHash("sha256").update(value).digest("hex");
}

/**
 * 5) Privacy-safe check whether an email is pre-approved by the Primary Owner.
 * Returns only { approved: boolean } without revealing any admin PII.
 */
exports.checkApprovedAdminEmail = onCall(async (request) => {
  const email = normalizeEmail(request.data?.email);
  if (email === PRIMARY_OWNER_EMAIL) {
    return { approved: true, isOwner: true };
  }
  const hash = sha256Hex(email);
  const hashSnap = await db().collection("approvedAdminEmails").doc(hash).get();
  if (!hashSnap.exists || hashSnap.data()?.active !== true) {
    return { approved: false, isOwner: false };
  }
  const adminSnap = await db().collection("admins").doc(email).get();
  const active = adminSnap.exists && adminSnap.data()?.suspended !== true;
  return { approved: active, isOwner: false };
});

/**
 * 6) After a pre-approved admin verifies their email in Firebase Auth,
 * assigns server-side custom claims { admin: true, role: "admin" } and records
 * firstSignInAt/accountCreated automatically without any Owner approval waitlist request.
 */
exports.claimApprovedAdminRole = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const email = normalizeEmail(request.auth.token.email);
  if (request.auth.token.email_verified !== true) {
    throw new HttpsError("failed-precondition", "Email verification is required first.");
  }
  if (email === PRIMARY_OWNER_EMAIL) {
    await admin.auth().setCustomUserClaims(request.auth.uid, { owner: true, admin: true, role: "owner" });
    return { role: "OWNER", activated: true };
  }

  const adminRef = db().collection("admins").doc(email);
  const snap = await adminRef.get();
  if (!snap.exists || snap.data()?.suspended === true) {
    throw new HttpsError("permission-denied", "This email is not approved for admin access.");
  }

  const existing = snap.data() || {};
  const updates = {
    accountCreated: true,
    activatedUid: request.auth.uid,
    updatedAt: FieldValue.serverTimestamp(),
  };
  if (!existing.firstSignInAt) {
    updates.firstSignInAt = FieldValue.serverTimestamp();
  }
  await adminRef.update(updates);
  await db().collection("verifiedAdmins").doc(request.auth.uid).set({
    userId: request.auth.uid,
    role: "ADMIN",
    updatedAt: FieldValue.serverTimestamp(),
  }, { merge: true });
  await admin.auth().setCustomUserClaims(request.auth.uid, { admin: true, role: "admin" });

  return { role: "ADMIN", activated: true };
});

/**
 * 7) Primary Owner-only management for approved admin emails (ADD / EDIT / DELETE).
 * On DELETE, immediately revokes Firebase Auth refresh tokens and removes custom claims.
 */
exports.manageApprovedAdminEmail = onCall(async (request) => {
  const owner = assertPrimaryOwner(request.auth);
  const action = String(request.data?.action || "").trim().toUpperCase();

  if (action === "ADD") {
    const email = normalizeEmail(request.data?.email);
    if (email === PRIMARY_OWNER_EMAIL) {
      throw new HttpsError("invalid-argument", "Primary owner is already permanently authorized.");
    }
    const displayName = String(request.data?.displayName || email.split("@")[0]).trim().slice(0, 80);
    const phone = String(request.data?.phone || "").trim().slice(0, 24);
    const batch = db().batch();
    batch.set(db().collection("admins").doc(email), {
      email,
      displayName: displayName || email.split("@")[0],
      phone,
      suspended: false,
      accountCreated: false,
      addedByUid: owner.uid,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    }, { merge: true });
    batch.set(db().collection("approvedAdminEmails").doc(sha256Hex(email)), {
      active: true,
      updatedAt: FieldValue.serverTimestamp(),
    });
    await batch.commit();
    return { ok: true, email };
  }

  if (action === "EDIT") {
    const oldEmail = normalizeEmail(request.data?.oldEmail);
    const newEmail = normalizeEmail(request.data?.newEmail);
    if (oldEmail === PRIMARY_OWNER_EMAIL || newEmail === PRIMARY_OWNER_EMAIL) {
      throw new HttpsError("invalid-argument", "Cannot modify primary owner email.");
    }
    const oldRef = db().collection("admins").doc(oldEmail);
    const oldSnap = await oldRef.get();
    if (!oldSnap.exists) {
      throw new HttpsError("not-found", "Approved email not found.");
    }
    const oldData = oldSnap.data() || {};
    const displayName = String(request.data?.displayName || oldData.displayName || newEmail.split("@")[0]).trim().slice(0, 80);
    const phone = String(request.data?.phone ?? oldData.phone ?? "").trim().slice(0, 24);

    const batch = db().batch();
    batch.set(db().collection("admins").doc(newEmail), {
      ...oldData,
      email: newEmail,
      displayName,
      phone,
      updatedAt: FieldValue.serverTimestamp(),
    });
    batch.set(db().collection("approvedAdminEmails").doc(sha256Hex(newEmail)), {
      active: oldData.suspended !== true,
      updatedAt: FieldValue.serverTimestamp(),
    });
    if (newEmail !== oldEmail) {
      batch.delete(oldRef);
      batch.delete(db().collection("approvedAdminEmails").doc(sha256Hex(oldEmail)));
    }
    await batch.commit();
    return { ok: true, email: newEmail };
  }

  if (action === "DELETE") {
    const email = normalizeEmail(request.data?.email);
    const reassignToUid = String(request.data?.reassignToUid || "").trim().slice(0, 128);
    const reassignToName = String(request.data?.reassignToName || "").trim().slice(0, 80);
    return performAdminRevocation(owner, email, reassignToUid, reassignToName);
  }

  throw new HttpsError("invalid-argument", "Action must be ADD, EDIT, or DELETE.");
});

async function performAdminRevocation(owner, email, reassignToUid, reassignToName) {
  if (email === PRIMARY_OWNER_EMAIL) {
    throw new HttpsError("permission-denied", "Cannot revoke primary owner.");
  }

  const adminRef = db().collection("admins").doc(email);
  const snap = await adminRef.get();
  const adminData = snap.exists ? snap.data() || {} : {};
  const targetName = String(adminData.displayName || email.split("@")[0]).slice(0, 80);
  let targetUid = String(adminData.activatedUid || "").trim();

  const reqSnap = await db()
    .collection("adminRequests")
    .where("email", "==", email)
    .get();
  if (!targetUid && !reqSnap.empty) {
    targetUid = reqSnap.docs[0].id;
  }

  const safeReassignUid = reassignToUid && reassignToUid !== targetUid ? reassignToUid : "";
  const safeReassignName = safeReassignUid ? (reassignToName || "أدمن") : "";

  let reassignedCount = 0;
  if (targetUid) {
    const threadsSnap = await db()
      .collection("supportThreads")
      .where("assignedAdminUid", "==", targetUid)
      .get();
    const openThreads = threadsSnap.docs.filter((doc) => doc.data()?.status !== "CLOSED");

    // Batch updates safely (max 450 per batch to leave room under Firestore's 500 limit)
    for (let i = 0; i < openThreads.length; i += 450) {
      const chunk = openThreads.slice(i, i + 450);
      const tBatch = db().batch();
      for (const doc of chunk) {
        tBatch.update(doc.ref, {
          assignedAdminUid: safeReassignUid,
          assignedAdminName: safeReassignName,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
      await tBatch.commit();
      reassignedCount += chunk.length;
    }
  }

  const revokeBatch = db().batch();
  revokeBatch.delete(adminRef);
  revokeBatch.delete(db().collection("approvedAdminEmails").doc(sha256Hex(email)));
  if (targetUid) {
    revokeBatch.delete(db().collection("verifiedAdmins").doc(targetUid));
  }
  for (const rDoc of reqSnap.docs) {
    revokeBatch.update(rDoc.ref, {
      status: "SUSPENDED",
      updatedAt: FieldValue.serverTimestamp(),
    });
  }
  await revokeBatch.commit();

  if (targetUid) {
    try {
      await admin.auth().setCustomUserClaims(targetUid, {});
      await admin.auth().revokeRefreshTokens(targetUid);
    } catch (err) {
      // User may not have signed in / may have been removed from Auth already.
      console.warn("Auth revocation warning for", targetUid, err?.message || err);
    }
  }

  const revId = "rev_" + crypto.randomBytes(12).toString("hex");
  const reassignNote = safeReassignUid
    ? `نقل ${reassignedCount} محادثة مفتوحة إلى ${safeReassignName}`
    : `نقل ${reassignedCount} محادثة مفتوحة إلى قائمة غير معيّنة`;
  await writeAuditLog({
    action: "ADMIN_REVOKED",
    requestId: revId,
    targetEmail: email,
    targetName,
    actorUid: owner.uid,
    actorEmail: owner.email,
    actorRole: "OWNER",
    details: `ألغى المالك صلاحية الأدمن وأبطل جلساته (${reassignNote})`,
  });

  return {
    ok: true,
    revokedUid: targetUid || null,
    reassignedCount,
    reassignedTo: safeReassignUid || null,
  };
}

/**
 * 8) Dedicated Owner-only callable to revoke an approved admin, immediately invalidate
 * custom claims & sessions, preserve & reassign open support conversations, and log audit entry.
 */
exports.revokeAdminRole = onCall(async (request) => {
  const owner = assertPrimaryOwner(request.auth);
  const email = normalizeEmail(request.data?.email);
  const reassignToUid = String(request.data?.reassignToUid || "").trim().slice(0, 128);
  const reassignToName = String(request.data?.reassignToName || "").trim().slice(0, 80);
  return performAdminRevocation(owner, email, reassignToUid, reassignToName);
});

const ALLOWED_CALC_METHODS = new Set([
  "", "EGYPT", "UMM_AL_QURA", "MWL", "ISNA", "KARACHI", "DUBAI", "KUWAIT",
]);
const ALLOWED_ASR_MADHABS = new Set(["", "SHAFI", "HANAFI"]);
const ALLOWED_PRAYER_AUDIT_ACTIONS = new Set([
  "PRAYER_SETTINGS_UPDATED",
  "HIJRI_DATE_UPDATED",
  "PRAYER_TIMES_RESET",
  "PRAYER_MANUAL_REFRESH",
]);
const FIXED_TIME_REGEX = /^([01][0-9]|2[0-3]):[0-5][0-9]$/;

function parseBoundedInt(raw, min, max, fallback = 0) {
  if (raw === undefined || raw === null) return fallback;
  const n = Number(raw);
  if (!Number.isInteger(n) || n < min || n > max) {
    throw new HttpsError("invalid-argument", `Value must be an integer between ${min} and ${max}.`);
  }
  return n;
}

function parseOptionalFixedTime(raw) {
  const val = String(raw || "").trim();
  if (val === "") return "";
  if (!FIXED_TIME_REGEX.test(val)) {
    throw new HttpsError("invalid-argument", "Invalid fixed time format. Expected HH:mm.");
  }
  return val;
}

/**
 * 9) Primary Owner-only callable to update global prayer time adjustments, Hijri date offset,
 * default calculation method/madhab/city context, auto-update toggle, and manual refresh trigger.
 * Writes /appConfig/prayerOverrides and appends an immutable securityAuditLogs entry atomically.
 */
exports.updatePrayerAndHijriSettings = onCall(async (request) => {
  const owner = assertPrimaryOwner(request.auth);
  const data = request.data || {};

  const defaultCalculationMethod = String(data.defaultCalculationMethod || "").trim();
  if (!ALLOWED_CALC_METHODS.has(defaultCalculationMethod)) {
    throw new HttpsError("invalid-argument", "Invalid calculation method.");
  }

  const defaultAsrMadhab = String(data.defaultAsrMadhab || "").trim();
  if (!ALLOWED_ASR_MADHABS.has(defaultAsrMadhab)) {
    throw new HttpsError("invalid-argument", "Invalid Asr madhab.");
  }

  const defaultCityName = String(data.defaultCityName || "").trim().slice(0, 80);
  const defaultCountryName = String(data.defaultCountryName || "").trim().slice(0, 80);
  const autoUpdateEnabled = data.autoUpdateEnabled === undefined ? true : Boolean(data.autoUpdateEnabled);
  const manualRefreshSeq = Math.max(0, parseBoundedInt(data.manualRefreshSeq, 0, 1_000_000_000, 0));

  const auditActionRaw = String(data.auditAction || "PRAYER_SETTINGS_UPDATED").trim();
  const auditAction = ALLOWED_PRAYER_AUDIT_ACTIONS.has(auditActionRaw)
    ? auditActionRaw
    : "PRAYER_SETTINGS_UPDATED";
  const auditSummary = String(data.auditSummary || "تحديث إعدادات مواقيت الصلاة والتاريخ الهجري")
    .trim()
    .slice(0, 280);

  const payload = {
    fajrOffsetMin: parseBoundedInt(data.fajrOffsetMin, -180, 180, 0),
    sunriseOffsetMin: parseBoundedInt(data.sunriseOffsetMin, -180, 180, 0),
    dhuhrOffsetMin: parseBoundedInt(data.dhuhrOffsetMin, -180, 180, 0),
    asrOffsetMin: parseBoundedInt(data.asrOffsetMin, -180, 180, 0),
    maghribOffsetMin: parseBoundedInt(data.maghribOffsetMin, -180, 180, 0),
    ishaOffsetMin: parseBoundedInt(data.ishaOffsetMin, -180, 180, 0),
    fajrFixedTime: parseOptionalFixedTime(data.fajrFixedTime),
    sunriseFixedTime: parseOptionalFixedTime(data.sunriseFixedTime),
    dhuhrFixedTime: parseOptionalFixedTime(data.dhuhrFixedTime),
    asrFixedTime: parseOptionalFixedTime(data.asrFixedTime),
    maghribFixedTime: parseOptionalFixedTime(data.maghribFixedTime),
    ishaFixedTime: parseOptionalFixedTime(data.ishaFixedTime),
    hijriDayOffset: parseBoundedInt(data.hijriDayOffset, -30, 30, 0),
    gregorianDayOffset: parseBoundedInt(data.gregorianDayOffset, -365, 365, 0),
    autoUpdateEnabled,
    defaultCityName,
    defaultCountryName,
    defaultCalculationMethod,
    defaultAsrMadhab,
    manualRefreshSeq,
    updatedByUid: owner.uid,
    updatedByEmail: owner.email.slice(0, 160),
    updatedAt: FieldValue.serverTimestamp(),
  };

  const hex = crypto.randomBytes(10).toString("hex");
  const cfgId = `cfg_${hex}`;
  const logRef = db().collection(AUDIT_COL).doc(`log_cfg_${hex}`);
  const overridesRef = db().collection("appConfig").doc("prayerOverrides");

  const batch = db().batch();
  batch.set(overridesRef, payload);
  batch.set(logRef, {
    action: auditAction,
    requestId: cfgId,
    targetEmail: owner.email,
    targetName: "إعدادات المواقيت والتاريخ",
    actorUid: owner.uid,
    actorEmail: owner.email,
    actorRole: "OWNER",
    details: auditSummary,
    createdAt: FieldValue.serverTimestamp(),
  });
  await batch.commit();

  return { ok: true, requestId: cfgId };
});
