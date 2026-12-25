const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_uid";
const ADMIN_EMAIL = "mohammedemad14112012@gmail.com";
const CO_ADMIN_UID = "co_admin_uid";
const USER_UID = "regular_user_uid";

const [storageHost, storagePortStr] = (process.env.FIREBASE_STORAGE_EMULATOR_HOST || "127.0.0.1:9199").split(":");
const storagePort = parseInt(storagePortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./storage.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    storage: {
      rules,
      host: storageHost,
      port: storagePort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearStorage();
});

function bytesOfSize(size) {
  return Buffer.alloc(size, 0x41);
}

test("Storage rules allow owner/admin JPG, PNG, WEBP, MP4, PDF, and APK uploads while blocking unauthenticated/users/executables/oversized", async () => {
  const anon = testEnv.unauthenticatedContext().storage();
  const user = testEnv.authenticatedContext(USER_UID, { email: "user@example.com", email_verified: true }).storage();
  const owner = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).storage();
  const coAdmin = testEnv.authenticatedContext(CO_ADMIN_UID, { email: "co@example.com", email_verified: true, admin: true }).storage();

  // 1. Unauthenticated upload rejected
  await assertFails(
    anon.ref("forum/images/anon.jpg").put(bytesOfSize(1024), { contentType: "image/jpeg" }).then()
  );

  // 2. Regular signed-in user upload rejected
  await assertFails(
    user.ref("forum/images/user.jpg").put(bytesOfSize(1024), { contentType: "image/jpeg" }).then()
  );
  await assertFails(
    user.ref("forum/files/user.pdf").put(bytesOfSize(1024), { contentType: "application/pdf" }).then()
  );

  // 3. Owner & co-admin can upload JPG, PNG, WEBP images (<= 10 MB)
  await assertSucceeds(
    owner.ref("forum/images/ok1.jpg").put(bytesOfSize(2048), { contentType: "image/jpeg" }).then()
  );
  await assertSucceeds(
    owner.ref("forum/images/ok2.png").put(bytesOfSize(2048), { contentType: "image/png" }).then()
  );
  await assertSucceeds(
    coAdmin.ref("forum/images/ok3.webp").put(bytesOfSize(2048), { contentType: "image/webp" }).then()
  );

  // 4. Reject non-image in forum/images and reject image > 10 MB
  await assertFails(
    owner.ref("forum/images/bad.exe").put(bytesOfSize(1024), { contentType: "application/x-msdownload" }).then()
  );
  await assertFails(
    owner.ref("forum/images/huge.jpg").put(bytesOfSize(11 * 1024 * 1024), { contentType: "image/jpeg" }).then()
  );

  // 5. Owner can upload MP4 video (<= 100 MB) and thumbnail
  await assertSucceeds(
    owner.ref("forum/videos/recitation.mp4").put(bytesOfSize(4096), { contentType: "video/mp4" }).then()
  );
  await assertSucceeds(
    owner.ref("forum/thumbnails/thumb.jpg").put(bytesOfSize(1024), { contentType: "image/jpeg" }).then()
  );

  // 6. Owner & co-admin can upload PDF and APK files (<= 100 MB)
  await assertSucceeds(
    owner.ref("forum/files/adhkar.pdf").put(bytesOfSize(4096), { contentType: "application/pdf" }).then()
  );
  await assertSucceeds(
    coAdmin.ref("forum/files/Salati.apk").put(bytesOfSize(4096), { contentType: "application/vnd.android.package-archive" }).then()
  );

  // 7. Reject dangerous executables/scripts and reject unknown paths
  await assertFails(
    owner.ref("forum/files/bad.exe").put(bytesOfSize(1024), { contentType: "application/x-msdownload" }).then()
  );
  await assertFails(
    owner.ref("forum/files/bad.sh").put(bytesOfSize(1024), { contentType: "application/x-sh" }).then()
  );
  await assertFails(
    owner.ref("private/secret.txt").put(bytesOfSize(512), { contentType: "text/plain" }).then()
  );

  // 8. Public read works for published forum files, regular users cannot delete
  await assertSucceeds(anon.ref("forum/files/adhkar.pdf").getDownloadURL());
  await assertSucceeds(user.ref("forum/images/ok1.jpg").getDownloadURL());
  await assertFails(user.ref("forum/files/adhkar.pdf").delete());
  await assertSucceeds(owner.ref("forum/files/adhkar.pdf").delete());
});
