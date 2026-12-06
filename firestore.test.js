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
const ADMIN_EMAIL = "adhamdws@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("videos").where("privacy", "==", "PUBLIC").where("status", "==", "ACTIVE").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("categories").where("active", "==", true).get());
});

test("Public profile and private PII isolation work as designed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أليس",
      username: "alice_creator",
      bio: "صانعة محتوى",
      avatarUrl: "https://example.com/a.jpg",
      subscribersCount: 0,
      videosCount: 0,
      banned: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("info").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      languageCode: "ar",
      themeMode: "DARK",
      locationConsent: false,
      blockedUserIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can read Alice public profile, NOT Alice private PII
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("info").get());

  // Alice cannot self-ban or inject ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      banned: true,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: pastDate(1000),
    })
  );
});

test("Video creation, aligned list queries, private video isolation, and votes/comments", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t = pastDate(5000);

  // Create public video
  await assertSucceeds(
    aliceDb.collection("videos").doc("vid_pub_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "تجربة فيديو بلس",
      description: "وصف الفيديو التجريبي",
      category: "tech",
      videoUrl: "https://storage.example.com/v1.mp4",
      thumbnailUrl: "https://storage.example.com/t1.jpg",
      privacy: "PUBLIC",
      shortVideo: false,
      durationSec: 120,
      viewsCount: 0,
      likesCount: 0,
      dislikesCount: 0,
      commentsCount: 0,
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Create private video
  await assertSucceeds(
    aliceDb.collection("videos").doc("vid_priv_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "فيديو خاص",
      description: "خاص",
      category: "tech",
      videoUrl: "https://storage.example.com/v2.mp4",
      thumbnailUrl: "",
      privacy: "PRIVATE",
      shortVideo: true,
      durationSec: 30,
      viewsCount: 0,
      likesCount: 0,
      dislikesCount: 0,
      commentsCount: 0,
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Bob cannot read Alice's PRIVATE video or run unfiltered list query
  await assertFails(bobDb.collection("videos").doc("vid_priv_1").get());
  await assertFails(bobDb.collection("videos").get());

  // Bob CAN run aligned PUBLIC + ACTIVE list query
  await assertSucceeds(
    bobDb.collection("videos").where("privacy", "==", "PUBLIC").where("status", "==", "ACTIVE").get()
  );

  // Bob cannot hijack Alice's video title, but can increment viewsCount by +1
  await assertFails(
    bobDb.collection("videos").doc("vid_pub_1").update({
      title: "Hacked",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("videos").doc("vid_pub_1").update({
      viewsCount: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Bob creates vote & comment
  await assertSucceeds(
    bobDb.collection("videos").doc("vid_pub_1").collection("votes").doc(BOB_UID).set({
      userId: BOB_UID,
      videoId: "vid_pub_1",
      voteType: "LIKE",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("videos").doc("vid_pub_1").collection("comments").doc("c_1").set({
      videoId: "vid_pub_1",
      authorId: BOB_UID,
      authorName: "Bob",
      text: "فيديو رائع!",
      likesCount: 0,
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

test("Admin checks enforce email_verified == true and block non-admins", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const realAdminDb = testEnv.authenticatedContext("admin_uid", { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const catPayload = {
    nameAr: "تقنية",
    nameEn: "Technology",
    slug: "tech",
    sortOrder: 1,
    active: true,
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  };

  await assertFails(bobDb.collection("categories").doc("tech").set(catPayload));
  await assertFails(spoofedAdminDb.collection("categories").doc("tech").set(catPayload));
  await assertSucceeds(realAdminDb.collection("categories").doc("tech").set(catPayload));
});

test("Monetization config, reward wallet, and payout requests enforce zero-trust rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext("admin_uid", { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const t = pastDate(3000);

  const cfgPayload = {
    ownerEmail: ADMIN_EMAIL,
    ownerSharePercent: 30,
    creatorSharePercent: 55,
    viewerSharePercent: 15,
    usdPer1000ViewsCents: 100,
    viewerPointsPerWatch: 5,
    minPayoutCents: 500,
    payoutMethodNote: "PayPal / Kuraimi",
    monetizationEnabled: true,
    updatedAt: t,
  };

  await assertFails(aliceDb.collection("monetization_config").doc("default").set(cfgPayload));
  await assertSucceeds(adminDb.collection("monetization_config").doc("default").set(cfgPayload));
  await assertSucceeds(aliceDb.collection("monetization_config").doc("default").get());

  // Alice initializes her wallet cleanly
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallet").doc("summary").set({
      userId: ALICE_UID,
      watchedCount: 0,
      viewerPoints: 0,
      bonusEarnedCents: 0,
      paidOutCents: 0,
      createdAt: t,
      updatedAt: t,
    })
  );
  // Alice cannot forge bonusEarnedCents
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallet").doc("summary").update({
      bonusEarnedCents: 99999,
      updatedAt: pastDate(1000),
    })
  );
  // Alice can increment watchedCount +1 and viewerPoints +5
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallet").doc("summary").update({
      watchedCount: 1,
      viewerPoints: 5,
      updatedAt: pastDate(1000),
    })
  );

  // Alice submits a PENDING payout request
  await assertSucceeds(
    aliceDb.collection("payout_requests").doc("pay_1").set({
      userId: ALICE_UID,
      userName: "Alice",
      userEmail: "alice@example.com",
      roleType: "CREATOR",
      amountCents: 500,
      payoutMethod: "PayPal",
      payoutDestination: "alice@example.com",
      status: "PENDING",
      createdAt: t,
      updatedAt: t,
    })
  );
  // Alice cannot self-approve, Bob cannot read Alice's payout request, Admin CAN approve/mark PAID
  await assertFails(
    aliceDb.collection("payout_requests").doc("pay_1").update({
      status: "PAID",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(bobDb.collection("payout_requests").doc("pay_1").get());
  await assertSucceeds(adminDb.collection("payout_requests").doc("pay_1").update({
    status: "PAID",
    adminNote: "Transferred",
    updatedAt: pastDate(1000),
  }));
});

test("Photo posts: HTTPS and Base64 cloud photos, aligned queries, privacy, likes & comments", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t = pastDate(4000);

  await assertFails(unauthDb.collection("photo_posts").where("privacy", "==", "PUBLIC").where("status", "==", "ACTIVE").get());

  // Create PUBLIC photo post with inline Base64 JPEG data URL (Storage fallback)
  await assertSucceeds(
    aliceDb.collection("photo_posts").doc("img_pub_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "صورة من رحلة",
      caption: "جودة عالية",
      category: "general",
      imageUrl: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      qualityLabel: "1080p HD",
      privacy: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Create PRIVATE photo post with HTTPS URL
  await assertSucceeds(
    aliceDb.collection("photo_posts").doc("img_priv_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "صورة خاصة",
      caption: "",
      category: "general",
      imageUrl: "https://storage.example.com/photo.jpg",
      qualityLabel: "720p HD",
      privacy: "PRIVATE",
      likesCount: 0,
      commentsCount: 0,
      status: "ACTIVE",
      createdAt: t,
      updatedAt: t,
    })
  );

  // Reject ghost field injection
  await assertFails(
    aliceDb.collection("photo_posts").doc("img_ghost_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      title: "Ghost",
      caption: "",
      category: "general",
      imageUrl: "https://storage.example.com/photo.jpg",
      qualityLabel: "720p HD",
      privacy: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      status: "ACTIVE",
      extraField: true,
      createdAt: t,
      updatedAt: t,
    })
  );

  // Bob cannot read private photo or run unfiltered query
  await assertFails(bobDb.collection("photo_posts").doc("img_priv_1").get());
  await assertFails(bobDb.collection("photo_posts").get());

  // Aligned PUBLIC + ACTIVE query succeeds
  await assertSucceeds(
    bobDb.collection("photo_posts").where("privacy", "==", "PUBLIC").where("status", "==", "ACTIVE").get()
  );

  // Bob likes & comments on Alice's public photo
  await assertSucceeds(
    bobDb.collection("photo_posts").doc("img_pub_1").collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      postId: "img_pub_1",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("photo_posts").doc("img_pub_1").update({
      likesCount: 1,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("photo_posts").doc("img_pub_1").collection("comments").doc("pcmt_1").set({
      postId: "img_pub_1",
      authorId: BOB_UID,
      authorName: "Bob",
      text: "لقطة رائعة!",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

test("Cloud chats: participant isolation, aligned queries, photo attachments, immutable messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_789").firestore();
  const t = pastDate(5000);
  const chatId = "chat_alice_123_bob_456";
  const participants = [ALICE_UID, BOB_UID];

  // Alice creates direct chat thread with Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      participantIds: participants,
      participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      participantAvatars: { [ALICE_UID]: "", [BOB_UID]: "" },
      lastMessage: "",
      lastSenderId: ALICE_UID,
      createdAt: t,
      updatedAt: t,
    })
  );

  // Unfiltered list fails; aligned array-contains succeeds for Alice & Bob
  await assertFails(aliceDb.collection("chats").get());
  await assertSucceeds(aliceDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get());
  await assertSucceeds(bobDb.collection("chats").where("participantIds", "array-contains", BOB_UID).get());

  // Charlie (non-participant) cannot read or query Alice/Bob's chat
  await assertFails(charlieDb.collection("chats").doc(chatId).get());
  await assertFails(charlieDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get());

  // Bob sends a chat message with optional photo attachment
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").set({
      chatId,
      senderId: BOB_UID,
      senderName: "Bob",
      participantIds: participants,
      text: "أهلاً بك في القناة!",
      imageUrl: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
      createdAt: pastDate(2000),
    })
  );

  // Aligned message query succeeds for Alice; fails for Charlie
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages")
      .where("participantIds", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages")
      .where("participantIds", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_2").set({
      chatId,
      senderId: "charlie_789",
      senderName: "Charlie",
      participantIds: [ALICE_UID, "charlie_789"],
      text: "Intruder",
      createdAt: pastDate(1000),
    })
  );

  // Messages are immutable (update rejected)
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      text: "Edited",
    })
  );

  // Bob updates thread preview cleanly
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).update({
      lastMessage: "أهلاً بك في القناة!",
      lastSenderId: BOB_UID,
      updatedAt: pastDate(1000),
    })
  );
});

