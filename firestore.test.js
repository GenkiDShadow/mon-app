const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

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

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("sekai_posts").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauthDb.collection("statuses").where("allowedViewerUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("calls").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("admin_security").doc("super_session").get());
});

test("User directory with Sekai onboarding & manual friend list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(aliceDb.collection("user_directory").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      searchName: "alice",
      handle: "@alice_yami",
      photoBase64: "ZmFrZV9hdmF0YXI=",
      discoverable: true,
      sekaiSetupCompleted: true,
      friendUids: [BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("user_directory").where("discoverable", "==", true).get()
  );
  await assertFails(
    bobDb.collection("user_directory").doc(ALICE_UID).update({
      friendUids: [],
      updatedAt: pastDate(1000),
    })
  );
});

test("Personal sticker stock: owner-only create/read/delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("stickers").doc("stk_1").set({
      ownerUid: ALICE_UID,
      name: "Vibe Yami",
      shape: "CIRCLE",
      imageBase64: "c3RpY2tlcg==",
      sourceAuthorName: "Bob",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("stickers").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("stickers").get()
  );
});

test("Chat messages and group mini-games (Ludo, Undercover & Truth or Dare) enforce group membership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();

  const groupId = "grp_games";
  await assertSucceeds(
    aliceDb.collection("conversations").doc(groupId).set({
      type: "GROUP",
      title: "Team Yami",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "Créé",
      lastMessageSenderName: "Alice",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc(groupId).collection("games").doc("ludo_1").set({
      conversationId: groupId,
      gameType: "LUDO",
      status: "PLAYING",
      hostUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      playerUids: [ALICE_UID, BOB_UID],
      playerNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      currentTurnIndex: 0,
      stateJson: "{\"dice\":6}",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc(groupId).collection("games").doc("tod_1").set({
      conversationId: groupId,
      gameType: "TRUTH_OR_DARE",
      status: "PLAYING",
      hostUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      playerUids: [ALICE_UID, BOB_UID],
      playerNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      currentTurnIndex: 0,
      stateJson: "{\"theme\":\"Classique\"}",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("conversations").doc(groupId).collection("games").doc("ludo_1").update({
      currentTurnIndex: 1,
      stateJson: "{\"dice\":4}",
      updatedAt: pastDate(1000),
    })
  );

  // Non-member Charlie cannot read or join group game
  await assertFails(
    charlieDb.collection("conversations").doc(groupId).collection("games").doc("ludo_1").get()
  );
});

test("Sekai public feed & threaded comment replies work cleanly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("sekai_posts").doc("post_1").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorHandle: "@alice",
      text: "Hello Sekai !",
      visibility: "PUBLIC",
      likedByUids: [],
      commentsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("sekai_posts").doc("post_1").collection("comments").doc("c_1").set({
      postId: "post_1",
      authorUid: BOB_UID,
      authorName: "Bob",
      authorType: "USER",
      text: "Top !",
      visibility: "PUBLIC",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("sekai_posts").doc("post_1").collection("comments").doc("c_2").set({
      postId: "post_1",
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorType: "USER",
      text: "Merci Bob !",
      parentCommentId: "c_1",
      replyToAuthorName: "Bob",
      visibility: "PUBLIC",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("sekai_posts").doc("post_1").delete());
});

test("Statuses are visible strictly to friends in allowedViewerUids", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorHandle: "@alice",
      text: "Café du matin",
      backgroundHex: "#1D6FE8",
      allowedViewerUids: [ALICE_UID, BOB_UID],
      viewerUids: [],
      likedByUids: [],
      expiresAtMs: Date.now() + 86400000,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("statuses").where("allowedViewerUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").update({
      likedByUids: [BOB_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    charlieDb.collection("statuses").doc("st_1").update({
      likedByUids: [CHARLIE_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(charlieDb.collection("statuses").doc("st_1").get());
});

test("WebRTC calls & ICE candidates allow only caller and callee", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerUid: ALICE_UID,
      callerName: "Alice",
      calleeUid: BOB_UID,
      calleeName: "Bob",
      conversationId: "dm_alice_bob",
      callType: "AUDIO",
      status: "RINGING",
      offerSdp: "v=0...",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      status: "ACCEPTED",
      answerSdp: "v=0...",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(charlieDb.collection("calls").doc("call_1").get());

  // Multi-member Group Call & Mic Moderation
  await assertSucceeds(
    aliceDb.collection("calls").doc("group_call_1").set({
      callerUid: ALICE_UID,
      callerName: "Alice",
      calleeUid: "GROUP",
      calleeName: "Team Yami",
      conversationId: "group_team",
      conversationTitle: "Team Yami",
      isGroupCall: true,
      callType: "VIDEO",
      status: "RINGING",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      joinedUids: [ALICE_UID],
      selfMutedUids: [],
      hostMutedUids: [],
      participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can join and toggle his own mic, but cannot modify hostMutedUids
  await assertSucceeds(
    bobDb.collection("calls").doc("group_call_1").update({
      status: "ACCEPTED",
      joinedUids: [ALICE_UID, BOB_UID],
      selfMutedUids: [BOB_UID],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("calls").doc("group_call_1").update({
      hostMutedUids: [ALICE_UID],
      updatedAt: pastDate(1000),
    })
  );
  // Caller/host Alice CAN mute Bob via hostMutedUids
  await assertSucceeds(
    aliceDb.collection("calls").doc("group_call_1").update({
      hostMutedUids: [BOB_UID],
      updatedAt: pastDate(1000),
    })
  );
  // Mesh signal for group WebRTC
  await assertSucceeds(
    bobDb.collection("calls").doc("group_call_1").collection("meshSignals").doc("sig_1").set({
      fromUid: BOB_UID,
      toUid: ALICE_UID,
      signalType: "OFFER",
      payload: "v=0...",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: now,
    })
  );
});

test("Legacy admin collections remain strictly denied by default", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate();

  await assertFails(aliceDb.collection("admin_security").doc("super_session").get());
  await assertFails(
    aliceDb.collection("admin_security").doc("super_session").set({
      activeDeviceId: "any",
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("banned_accounts").doc(BOB_UID).set({
      uid: BOB_UID,
      displayName: "Bob",
      reason: "Test",
      bannedAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("conversations").get());
});

test("Sekai video posts and video_chunks enforce author ownership and public read", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("sekai_posts").doc("vid_post_1").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorHandle: "@alice",
      text: "Ma video",
      visibility: "PUBLIC",
      attachmentType: "VIDEO",
      attachmentName: "clip.mp4",
      attachmentSizeBytes: 120000,
      videoThumbnailBase64: "AAAA",
      localMediaUri: "file:///data/user/0/com.aistudio.yami/files/yami_videos/vid_1.mp4",
      videoChunkCount: 1,
      likedByUids: [],
      commentsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("sekai_posts").doc("vid_post_1").collection("video_chunks").doc("chunk_000").set({
      postId: "vid_post_1",
      authorUid: ALICE_UID,
      index: 0,
      dataBase64: "AAAA",
      visibility: "PUBLIC",
      createdAt: now,
    })
  );

  // Bob can read Alice's video chunk, but cannot spoof or delete it
  await assertSucceeds(bobDb.collection("sekai_posts").doc("vid_post_1").collection("video_chunks").get());
  await assertFails(
    bobDb.collection("sekai_posts").doc("vid_post_1").collection("video_chunks").doc("chunk_001").set({
      postId: "vid_post_1",
      authorUid: ALICE_UID,
      index: 1,
      dataBase64: "BBBB",
      visibility: "PUBLIC",
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("sekai_posts").doc("vid_post_1").collection("video_chunks").doc("chunk_000").delete()
  );
});

test("Phone registry enforces one account per phone number", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("phone_registry").doc("p_33611223344").set({
      phoneE164: "+33611223344",
      uid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot overwrite or claim Alice's verified phone
  await assertFails(
    bobDb.collection("phone_registry").doc("p_33611223344").set({
      phoneE164: "+33611223344",
      uid: BOB_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Users cannot list phone_registry
  await assertFails(bobDb.collection("phone_registry").get());
});

test("Two-way friend requests, group invites, read receipts and Chess mini-games", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate();

  await aliceDb.collection("user_directory").doc(ALICE_UID).set({
    uid: ALICE_UID,
    displayName: "Alice",
    searchName: "alice",
    handle: "@alice",
    discoverable: true,
    friendUids: [],
    createdAt: now,
    updatedAt: now,
  });
  await bobDb.collection("user_directory").doc(BOB_UID).set({
    uid: BOB_UID,
    displayName: "Bob",
    searchName: "bob",
    handle: "@bob",
    discoverable: true,
    friendUids: [],
    createdAt: now,
    updatedAt: now,
  });

  // Alice invites Bob
  const reqId = `${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("friend_requests").doc(reqId).set({
      fromUid: ALICE_UID,
      fromName: "Alice",
      toUid: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot read or accept Alice->Bob request
  await assertFails(charlieDb.collection("friend_requests").doc(reqId).get());

  // Bob accepts & mutually updates friendUids
  await assertSucceeds(
    bobDb.collection("friend_requests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("user_directory").doc(ALICE_UID).update({
      friendUids: [BOB_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Group with invite code, admin role, message readByUids, and CHESS
  await assertSucceeds(
    aliceDb.collection("conversations").doc("grp_chess").set({
      type: "GROUP",
      title: "Club Échecs",
      inviteCode: "YAMI8899",
      adminUids: [ALICE_UID],
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      createdBy: ALICE_UID,
      lastMessageText: "Créé",
      lastMessageSenderName: "Alice",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("group_invites").doc("YAMI8899").set({
      inviteCode: "YAMI8899",
      conversationId: "grp_chess",
      title: "Club Échecs",
      memberCount: 2,
      createdBy: ALICE_UID,
      updatedAt: now,
    })
  );
  // Charlie can look up exact invite code and self-join
  await assertSucceeds(charlieDb.collection("group_invites").doc("YAMI8899").get());
  await assertSucceeds(
    charlieDb.collection("conversations").doc("grp_chess").update({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      updatedAt: pastDate(1000),
    })
  );

  // Message read receipt
  await assertSucceeds(
    aliceDb.collection("conversations").doc("grp_chess").collection("messages").doc("m1").set({
      conversationId: "grp_chess",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderType: "USER",
      text: "Salut",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      readByUids: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc("grp_chess").collection("messages").doc("m1").update({
      readByUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Chess mini-game creation
  await assertSucceeds(
    aliceDb.collection("conversations").doc("grp_chess").collection("games").doc("chess_1").set({
      conversationId: "grp_chess",
      gameType: "CHESS",
      status: "PLAYING",
      hostUid: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      playerUids: [ALICE_UID, BOB_UID],
      playerNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      currentTurnIndex: 0,
      stateJson: "{\"turn\":\"W\",\"moves\":[]}",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Conversation pin/archive/unread, Sekai friend mentions, AI isolation & Status viewerRecords", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("conversations").doc("grp_inbox").set({
      type: "GROUP",
      title: "Amis Proches",
      memberUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageText: "Salut",
      lastMessageSenderName: "Alice",
      lastMessageSenderId: ALICE_UID,
      unreadCountsByUid: { [BOB_UID]: 1 },
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob pins, archives, and marks read
  await assertSucceeds(
    bobDb.collection("conversations").doc("grp_inbox").update({
      pinnedByUids: [BOB_UID],
      archivedByUids: [BOB_UID],
      unreadCountsByUid: { [BOB_UID]: 0 },
      lastReadAtMsByUid: { [BOB_UID]: Date.now() },
      updatedAt: pastDate(1000),
    })
  );

  // AI sender strictly blocked in GROUP conversations
  await assertFails(
    aliceDb.collection("conversations").doc("grp_inbox").collection("messages").doc("ai_spoof").set({
      conversationId: "grp_inbox",
      senderId: "ai_yami",
      senderName: "Yami IA",
      senderType: "AI",
      text: "Intrusion IA",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Sekai post with friend mention
  await assertSucceeds(
    aliceDb.collection("sekai_posts").doc("post_mention").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorHandle: "@alice",
      text: "Sortie avec @bob !",
      visibility: "PUBLIC",
      mentionedUids: [BOB_UID],
      likedByUids: [],
      commentsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Status viewerRecords recorded by friend
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_views").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorHandle: "@alice",
      text: "Nouveau statut",
      backgroundHex: "#1D6FE8",
      allowedViewerUids: [ALICE_UID, BOB_UID],
      viewerUids: [],
      viewerRecords: {},
      expiresAtMs: Date.now() + 86400000,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("statuses").doc("st_views").update({
      viewerUids: [BOB_UID],
      viewerRecords: {
        [BOB_UID]: {
          uid: BOB_UID,
          displayName: "Bob",
          handle: "@bob",
          viewedAtMs: Date.now(),
        },
      },
      updatedAt: pastDate(1000),
    })
  );
});

test("Private user fcmTokens are strictly owner-only and rejected on public user_directory", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      fcmTokens: ["fcm_token_alice_1"],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fcmTokens: ["fcm_token_alice_2", "fcm_token_alice_1"],
      updatedAt: pastDate(1000),
    })
  );

  // Oversized list (> 10 tokens) must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fcmTokens: Array.from({ length: 11 }, (_, i) => `tok_${i}`),
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/write on private /users/{uid} must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fcmTokens: ["spoof_token"],
      updatedAt: pastDate(1000),
    })
  );

  // Public directory must never accept fcmTokens
  await assertFails(
    aliceDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      searchName: "alice",
      handle: "@alice",
      discoverable: true,
      fcmTokens: ["leak_attempt"],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Private user blockedUids are strictly owner-only, capped at 200, and rejected on user_directory", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      blockedUids: [BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      blockedUids: [],
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      blockedUids: Array.from({ length: 200 }, (_, i) => `blk_${i}`),
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      blockedUids: Array.from({ length: 201 }, (_, i) => `blk_${i}`),
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      blockedUids: [],
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    aliceDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      displayName: "Alice",
      searchName: "alice",
      handle: "@alice",
      discoverable: true,
      blockedUids: [BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Silent message deletion allows sender to delete own message and refresh conversation preview", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("conversations").doc("dm_alice_bob").set({
      type: "DIRECT",
      title: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageText: "Secret",
      lastMessageSenderName: "Alice",
      lastMessageSenderId: ALICE_UID,
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("conversations").doc("dm_alice_bob").collection("messages").doc("msg_bob").set({
      conversationId: "dm_alice_bob",
      senderId: BOB_UID,
      senderName: "Bob",
      senderType: "USER",
      text: "Salut",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc("dm_alice_bob").collection("messages").doc("msg_alice").set({
      conversationId: "dm_alice_bob",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderType: "USER",
      text: "Secret",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc("dm_alice_bob").collection("messages").doc("msg_alice").delete()
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc("dm_alice_bob").update({
      lastMessageText: "Salut",
      lastMessageSenderName: "Bob",
      lastMessageSenderId: BOB_UID,
      lastMessageAt: pastDate(2000),
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc("dm_alice_bob").collection("messages").doc("msg_alice_2").set({
      conversationId: "dm_alice_bob",
      senderId: ALICE_UID,
      senderName: "Alice",
      senderType: "USER",
      text: "Encore",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("conversations").doc("dm_alice_bob").collection("messages").doc("msg_alice_2").delete()
  );
});





