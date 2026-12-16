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
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pairId(uidA, uidB) {
  return [uidA, uidB].sort().join("_");
}

function validSettings(uid, now, overrides = {}) {
  return {
    userId: uid,
    email: "",
    username: "",
    displayName: "",
    profileSetupDone: false,
    bio: "",
    roles: "",
    location: "",
    avatarFileName: "",
    bannerMode: "grad",
    bannerFileName: "",
    bannerAH: 195,
    bannerAS: 85,
    bannerAL: 42,
    bannerBH: 275,
    bannerBS: 80,
    bannerBL: 58,
    availabilityStatus: "open",
    dawSetup: "",
    socialHandle: "",
    websiteUrl: "",
    pinnedTrackId: "",
    theme: "auto",
    fxEnabled: true,
    accentMode: "solid",
    accentAH: 195,
    accentAS: 85,
    accentAL: 42,
    accentBH: 275,
    accentBS: 80,
    accentBL: 58,
    hubSort: "modified",
    folderSort: "modified",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validPublicProfile(uid, username, displayName, now, overrides = {}) {
  return {
    userId: uid,
    username,
    displayName,
    bio: "Synthwave & alt-pop creator",
    roles: "Songwriter, Producer",
    location: "Seattle, US",
    availabilityStatus: "open",
    dawSetup: "Logic Pro",
    socialHandle: `@${username}`,
    websiteUrl: "",
    bannerMode: "grad",
    bannerAH: 195,
    bannerAS: 85,
    bannerAL: 42,
    bannerBH: 275,
    bannerBS: 80,
    bannerBL: 58,
    discoverable: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validFolder(uid, now, overrides = {}) {
  return {
    userId: uid,
    type: "album",
    name: "Midnight Echoes",
    genre: "Indie, Synthpop",
    mood: "Nocturnal",
    targetDate: "2026-12-01",
    notes: "Debut LP",
    status: "Writing",
    coverFileName: "",
    orderIndex: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validTrack(uid, folderId, now, overrides = {}) {
  return {
    userId: uid,
    folderId,
    name: "Subzero Drift",
    genre: "Indie",
    bpm: 120,
    mood: "Dreamy",
    status: "Idea",
    lyrics: "[Verse]\nCold light on the glass",
    notes: "Am - F - C - G",
    coverFileName: "",
    orderIndex: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validMemo(uid, trackId, now, overrides = {}) {
  return {
    userId: uid,
    trackId,
    name: "Memo 1",
    durationMs: 12500,
    audioFileName: "memo_1.m4a",
    createdAt: now,
    updatedAt: now,
    ...overrides,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user: cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validSettings(ALICE_UID, now)));
  await assertFails(unauth.collection("publicProfiles").where("discoverable", "==", true).get());
  await assertFails(unauth.collection("friendRequests").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("conversations").where("participantUids", "array-contains", ALICE_UID).get());
});

test("User settings & full artist profile: Google email auto-stored, owner-only access", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).set(validSettings(ALICE_UID, now, { email: "alice@gmail.com" })));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      username: "nova_zero",
      displayName: "Nova Zero",
      profileSetupDone: true,
      bio: "Electronic songwriter & producer.",
      roles: "Songwriter, Producer",
      location: "Reykjavik, IS",
      avatarFileName: "avatar_123.gif",
      bannerMode: "media",
      bannerFileName: "banner_123.gif",
      availabilityStatus: "studio",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Reject ghost fields and cross-user PII read
  await assertFails(alice.collection("users").doc(ALICE_UID).update({ isAdmin: true, updatedAt: new Date(Date.now() - 500) }));
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ theme: "light", updatedAt: new Date(Date.now() - 500) }));
});

test("Public profiles: searchable by discoverable/username, PII rejected, owner-only writes", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("publicProfiles").doc(ALICE_UID).set(
      validPublicProfile(ALICE_UID, "nova_zero", "Nova Zero", now)
    )
  );

  // Cannot include PII email or write someone else's profile
  await assertFails(
    alice.collection("publicProfiles").doc(ALICE_UID).update({
      email: "leak@gmail.com",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bob.collection("publicProfiles").doc(ALICE_UID).set(
      validPublicProfile(ALICE_UID, "hijack", "Hijack", now)
    )
  );

  // Valid filtered queries succeed; unfiltered list fails
  await assertSucceeds(
    bob.collection("publicProfiles").where("discoverable", "==", true).limit(25).get()
  );
  await assertSucceeds(
    bob.collection("publicProfiles").where("username", "==", "nova_zero").limit(1).get()
  );
  await assertFails(bob.collection("publicProfiles").get());

  // Shared avatarData & bannerData sync across publicProfiles (<= 240KB chars) and oversized rejected
  await assertSucceeds(
    alice.collection("publicProfiles").doc(ALICE_UID).update({
      avatarData: "YWJjZGVm",
      bannerMode: "media",
      bannerData: "MTIzNDU2",
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(
    alice.collection("publicProfiles").doc(ALICE_UID).update({
      avatarData: "a".repeat(240001),
      updatedAt: new Date(Date.now() - 600),
    })
  );
});

test("Friend requests: pre-create get(), send, accept/decline, self-request blocked, cross-user isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(alice.collection("publicProfiles").doc(ALICE_UID).set(validPublicProfile(ALICE_UID, "alice_z", "Alice", now)));
  await assertSucceeds(bob.collection("publicProfiles").doc(BOB_UID).set(validPublicProfile(BOB_UID, "bob_beats", "Bob Beats", now)));

  const reqId = pairId(ALICE_UID, BOB_UID);
  // Pre-create get() succeeds for participants and fails for non-participant Charlie
  await assertSucceeds(alice.collection("friendRequests").doc(reqId).get());
  await assertSucceeds(bob.collection("friendRequests").doc(reqId).get());
  await assertFails(charlie.collection("friendRequests").doc(reqId).get());

  const reqPayload = {
    fromUserId: ALICE_UID,
    toUserId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    fromUsername: "alice_z",
    fromDisplayName: "Alice",
    toUsername: "bob_beats",
    toDisplayName: "Bob Beats",
    status: "pending",
    createdAt: now,
    updatedAt: now,
  };

  // Alice sends pending friend request to Bob
  await assertSucceeds(alice.collection("friendRequests").doc(reqId).set(reqPayload));

  // Alice cannot self-accept her own request; Charlie cannot read or tamper
  await assertFails(alice.collection("friendRequests").doc(reqId).update({ status: "accepted", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(charlie.collection("friendRequests").doc(reqId).get());
  await assertFails(charlie.collection("friendRequests").where("participantUids", "array-contains", ALICE_UID).get());

  // Both participants can list their own friend requests
  await assertSucceeds(alice.collection("friendRequests").where("participantUids", "array-contains", ALICE_UID).get());
  await assertSucceeds(bob.collection("friendRequests").where("participantUids", "array-contains", BOB_UID).get());

  // Bob accepts the request; once accepted, cannot revert back to pending
  await assertSucceeds(
    bob.collection("friendRequests").doc(reqId).update({
      status: "accepted",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bob.collection("friendRequests").doc(reqId).update({
      status: "pending",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Message requests & Inbox chat: atomic request creation, recipient accept, messaging, non-participant denial", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(alice.collection("publicProfiles").doc(ALICE_UID).set(validPublicProfile(ALICE_UID, "alice_z", "Alice", now)));
  await assertSucceeds(bob.collection("publicProfiles").doc(BOB_UID).set(validPublicProfile(BOB_UID, "bob_beats", "Bob Beats", now)));

  const convId = pairId(ALICE_UID, BOB_UID);
  const convRef = alice.collection("conversations").doc(convId);
  const msg1Ref = convRef.collection("messages").doc("msg_1");

  // Non-friends cannot start with requestStatus = accepted
  await assertFails(
    convRef.set({
      participantUids: [ALICE_UID, BOB_UID],
      requesterId: ALICE_UID,
      recipientId: BOB_UID,
      requesterName: "Alice",
      requesterUsername: "alice_z",
      recipientName: "Bob Beats",
      recipientUsername: "bob_beats",
      requestStatus: "accepted",
      lastMessageText: "Bypass",
      lastSenderId: ALICE_UID,
      unreadByUid: BOB_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Batch create conversation (pending message request) + first message
  const batch = alice.batch();
  batch.set(convRef, {
    participantUids: [ALICE_UID, BOB_UID],
    requesterId: ALICE_UID,
    recipientId: BOB_UID,
    requesterName: "Alice",
    requesterUsername: "alice_z",
    recipientName: "Bob Beats",
    recipientUsername: "bob_beats",
    requestStatus: "pending",
    lastMessageText: "Hey Bob, down to collab on a chorus?",
    lastSenderId: ALICE_UID,
    unreadByUid: BOB_UID,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(msg1Ref, {
    conversationId: convId,
    senderId: ALICE_UID,
    participantUids: [ALICE_UID, BOB_UID],
    text: "Hey Bob, down to collab on a chorus?",
    createdAt: now,
  });
  await assertSucceeds(batch.commit());

  // Charlie cannot read Bob/Alice conversation or messages
  await assertFails(charlie.collection("conversations").doc(convId).get());
  await assertFails(charlie.collection("conversations").doc(convId).collection("messages").where("participantUids", "array-contains", ALICE_UID).get());

  // Bob cannot reply before accepting, nor can Alice accept her own request
  await assertFails(
    bob.collection("conversations").doc(convId).collection("messages").doc("msg_bad").set({
      conversationId: convId,
      senderId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      text: "Before accept",
      createdAt: new Date(Date.now() - 2000),
    })
  );
  await assertFails(
    alice.collection("conversations").doc(convId).update({
      requestStatus: "accepted",
      unreadByUid: "",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Bob accepts the message request
  await assertSucceeds(
    bob.collection("conversations").doc(convId).update({
      requestStatus: "accepted",
      unreadByUid: "",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Now Bob sends a reply in a batch updating conversation metadata + message
  const replyBatch = bob.batch();
  const bobConvRef = bob.collection("conversations").doc(convId);
  replyBatch.update(bobConvRef, {
    lastMessageText: "For sure! Send me the BPM.",
    lastSenderId: BOB_UID,
    unreadByUid: ALICE_UID,
    updatedAt: new Date(Date.now() - 1000),
  });
  replyBatch.set(bobConvRef.collection("messages").doc("msg_2"), {
    conversationId: convId,
    senderId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    text: "For sure! Send me the BPM.",
    createdAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(replyBatch.commit());

  // List queries match rules
  await assertSucceeds(alice.collection("conversations").where("participantUids", "array-contains", ALICE_UID).get());
  await assertSucceeds(
    alice.collection("conversations").doc(convId).collection("messages").where("participantUids", "array-contains", ALICE_UID).get()
  );
});

test("Folders, Tracks, and Memos: owner CRUD and isolation remain intact", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("folders").doc("f1").set(validFolder(ALICE_UID, now)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").set(validTrack(ALICE_UID, "f1", now)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("memos").doc("m1").set(validMemo(ALICE_UID, "t1", now)));

  await assertFails(bob.collection("users").doc(ALICE_UID).collection("folders").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("tracks").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("memos").get());
});

test("Collaboration: invite, role enforcement (commenter/writer/admin), 4 comment targets, team chat, kick, ban & username blacklist", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const DAVE_UID = "dave_000";
  const dave = testEnv.authenticatedContext(DAVE_UID).firestore();
  const now = new Date(Date.now() - 10000);

  // Profiles
  await assertSucceeds(alice.collection("publicProfiles").doc(ALICE_UID).set(validPublicProfile(ALICE_UID, "alice_z", "Alice", now)));
  await assertSucceeds(bob.collection("publicProfiles").doc(BOB_UID).set(validPublicProfile(BOB_UID, "bob_beats", "Bob Beats", now)));
  await assertSucceeds(charlie.collection("publicProfiles").doc(CHARLIE_UID).set(validPublicProfile(CHARLIE_UID, "charlie_vox", "Charlie Vox", now)));
  await assertSucceeds(dave.collection("publicProfiles").doc(DAVE_UID).set(validPublicProfile(DAVE_UID, "dave_banned", "Dave Banned", now)));

  // Alice creates folder f1 and track t1
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("folders").doc("f1").set(validFolder(ALICE_UID, now)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").set(validTrack(ALICE_UID, "f1", now)));

  const collabId = `folder_${ALICE_UID}_f1`;
  const collabRef = alice.collection("collabProjects").doc(collabId);
  const bobInviteId = `${collabId}_${BOB_UID}`;
  const charlieInviteId = `${collabId}_${CHARLIE_UID}`;

  // Alice creates collab room + invites Bob (writer) and Charlie (commenter)
  const inviteBatch = alice.batch();
  inviteBatch.set(collabRef, {
    ownerId: ALICE_UID,
    scopeType: "folder",
    folderId: "f1",
    trackId: "",
    trackIds: ["t1"],
    title: "Midnight Echoes",
    ownerName: "Alice",
    ownerUsername: "alice_z",
    memberUids: [ALICE_UID],
    roleMap: {},
    bannedUids: [],
    blacklistedUsernames: ["dave_banned"],
    createdAt: now,
    updatedAt: now,
  });
  inviteBatch.set(alice.collection("collabInvites").doc(bobInviteId), {
    collabId,
    scopeType: "folder",
    folderId: "f1",
    trackId: "",
    projectTitle: "Midnight Echoes",
    ownerId: ALICE_UID,
    ownerName: "Alice",
    ownerUsername: "alice_z",
    fromUserId: ALICE_UID,
    fromUsername: "alice_z",
    fromDisplayName: "Alice",
    toUserId: BOB_UID,
    toUsername: "bob_beats",
    toDisplayName: "Bob Beats",
    viewerUids: [ALICE_UID, BOB_UID],
    role: "writer",
    status: "pending",
    createdAt: now,
    updatedAt: now,
  });
  inviteBatch.set(alice.collection("collabInvites").doc(charlieInviteId), {
    collabId,
    scopeType: "folder",
    folderId: "f1",
    trackId: "",
    projectTitle: "Midnight Echoes",
    ownerId: ALICE_UID,
    ownerName: "Alice",
    ownerUsername: "alice_z",
    fromUserId: ALICE_UID,
    fromUsername: "alice_z",
    fromDisplayName: "Alice",
    toUserId: CHARLIE_UID,
    toUsername: "charlie_vox",
    toDisplayName: "Charlie Vox",
    viewerUids: [ALICE_UID, CHARLIE_UID],
    role: "commenter",
    status: "pending",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(inviteBatch.commit());

  // Pending invitee Bob can read collabProject to inspect trackIds before accepting
  await assertSucceeds(bob.collection("collabProjects").doc(collabId).get());

  // Inviting blacklisted username dave_banned must FAIL
  await assertFails(
    alice.collection("collabInvites").doc(`${collabId}_${DAVE_UID}`).set({
      collabId,
      scopeType: "folder",
      folderId: "f1",
      trackId: "",
      projectTitle: "Midnight Echoes",
      ownerId: ALICE_UID,
      ownerName: "Alice",
      ownerUsername: "alice_z",
      fromUserId: ALICE_UID,
      fromUsername: "alice_z",
      fromDisplayName: "Alice",
      toUserId: DAVE_UID,
      toUsername: "dave_banned",
      toDisplayName: "Dave Banned",
      viewerUids: [ALICE_UID, DAVE_UID],
      role: "commenter",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot self-escalate to admin while accepting a writer invite
  const badBobBatch = bob.batch();
  badBobBatch.update(bob.collection("collabInvites").doc(bobInviteId), {
    status: "accepted",
    updatedAt: new Date(Date.now() - 4000),
  });
  badBobBatch.update(bob.collection("collabProjects").doc(collabId), {
    memberUids: [ALICE_UID, BOB_UID],
    roleMap: { [BOB_UID]: "admin" },
    updatedAt: new Date(Date.now() - 4000),
  });
  await assertFails(badBobBatch.commit());

  // Bob accepts writer invite validly
  const bobAcceptBatch = bob.batch();
  bobAcceptBatch.update(bob.collection("collabInvites").doc(bobInviteId), {
    status: "accepted",
    updatedAt: new Date(Date.now() - 3500),
  });
  bobAcceptBatch.update(bob.collection("collabProjects").doc(collabId), {
    memberUids: [ALICE_UID, BOB_UID],
    roleMap: { [BOB_UID]: "writer" },
    updatedAt: new Date(Date.now() - 3500),
  });
  bobAcceptBatch.update(bob.collection("users").doc(ALICE_UID).collection("folders").doc("f1"), {
    collaboratorUids: [BOB_UID],
    collabRoles: { [BOB_UID]: "writer" },
    updatedAt: new Date(Date.now() - 3500),
  });
  bobAcceptBatch.update(bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1"), {
    collaboratorUids: [BOB_UID],
    collabRoles: { [BOB_UID]: "writer" },
    updatedAt: new Date(Date.now() - 3500),
  });
  await assertSucceeds(bobAcceptBatch.commit());

  // Charlie accepts commenter invite validly
  const charlieAcceptBatch = charlie.batch();
  charlieAcceptBatch.update(charlie.collection("collabInvites").doc(charlieInviteId), {
    status: "accepted",
    updatedAt: new Date(Date.now() - 3000),
  });
  charlieAcceptBatch.update(charlie.collection("collabProjects").doc(collabId), {
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    roleMap: { [BOB_UID]: "writer", [CHARLIE_UID]: "commenter" },
    updatedAt: new Date(Date.now() - 3000),
  });
  charlieAcceptBatch.update(charlie.collection("users").doc(ALICE_UID).collection("folders").doc("f1"), {
    collaboratorUids: [BOB_UID, CHARLIE_UID],
    collabRoles: { [BOB_UID]: "writer", [CHARLIE_UID]: "commenter" },
    updatedAt: new Date(Date.now() - 3000),
  });
  charlieAcceptBatch.update(charlie.collection("users").doc(ALICE_UID).collection("tracks").doc("t1"), {
    collaboratorUids: [BOB_UID, CHARLIE_UID],
    collabRoles: { [BOB_UID]: "writer", [CHARLIE_UID]: "commenter" },
    updatedAt: new Date(Date.now() - 3000),
  });
  await assertSucceeds(charlieAcceptBatch.commit());

  // WRITER (Bob) can update lyrics & notes, CANNOT change bpm, genre, or coverFileName
  await assertSucceeds(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      lyrics: "[Verse]\nCold light on the glass\nShadows moving fast",
      notes: "Try doubling the vocal on line 2",
      updatedAt: new Date(Date.now() - 2500),
    })
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      bpm: 140,
      updatedAt: new Date(Date.now() - 2400),
    })
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      genre: "Metal",
      updatedAt: new Date(Date.now() - 2300),
    })
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      coverFileName: "hijack.png",
      updatedAt: new Date(Date.now() - 2200),
    })
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      coverData: "hijack_base64",
      updatedAt: new Date(Date.now() - 2200),
    })
  );

  // COMMENTER (Charlie) CANNOT write lyrics, notes, or metadata — ONLY read + comment + team chat
  await assertFails(
    charlie.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      lyrics: "Unauthorized lyric change",
      updatedAt: new Date(Date.now() - 2100),
    })
  );
  await assertFails(
    charlie.collection("users").doc(ALICE_UID).collection("folders").doc("f1").update({
      notes: "Unauthorized folder note",
      updatedAt: new Date(Date.now() - 2100),
    })
  );

  // Charlie comments on all 4 target types: folder, track, structure, and highlighted lines
  const baseComment = {
    collabId,
    folderId: "f1",
    authorId: CHARLIE_UID,
    authorUsername: "charlie_vox",
    authorDisplayName: "Charlie Vox",
    authorRole: "commenter",
    resolved: false,
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    createdAt: new Date(Date.now() - 2000),
    updatedAt: new Date(Date.now() - 2000),
  };
  await assertSucceeds(
    charlie.collection("collabProjects").doc(collabId).collection("comments").doc("c_folder").set({
      ...baseComment,
      targetType: "folder",
      trackId: "",
      structureLabel: "",
      structureIndex: -1,
      lineStart: 0,
      lineEnd: 0,
      quotedText: "",
      text: "Love the cohesive atmosphere of this album!",
    })
  );
  await assertSucceeds(
    charlie.collection("collabProjects").doc(collabId).collection("comments").doc("c_track").set({
      ...baseComment,
      targetType: "track",
      trackId: "t1",
      structureLabel: "",
      structureIndex: -1,
      lineStart: 0,
      lineEnd: 0,
      quotedText: "",
      text: "Great hook energy overall.",
    })
  );
  await assertSucceeds(
    charlie.collection("collabProjects").doc(collabId).collection("comments").doc("c_struct").set({
      ...baseComment,
      targetType: "structure",
      trackId: "t1",
      structureLabel: "Verse",
      structureIndex: 0,
      lineStart: 0,
      lineEnd: 0,
      quotedText: "",
      text: "Verse pacing feels super tight.",
    })
  );
  await assertSucceeds(
    charlie.collection("collabProjects").doc(collabId).collection("comments").doc("c_lines").set({
      ...baseComment,
      targetType: "lines",
      trackId: "t1",
      structureLabel: "Verse",
      structureIndex: 0,
      lineStart: 2,
      lineEnd: 3,
      quotedText: "Cold light on the glass / Shadows moving fast",
      text: "This internal rhyme slaps!",
    })
  );

  // Team Chat
  await assertSucceeds(
    bob.collection("collabProjects").doc(collabId).collection("messages").doc("m1").set({
      collabId,
      senderId: BOB_UID,
      senderUsername: "bob_beats",
      senderDisplayName: "Bob Beats",
      senderRole: "writer",
      text: "Pushed a new verse bar!",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      createdAt: new Date(Date.now() - 1800),
    })
  );

  // Promote Bob to Admin, then Bob can change BPM, genre, cover AND kick Charlie
  await assertSucceeds(
    alice.collection("collabProjects").doc(collabId).update({
      roleMap: { [BOB_UID]: "admin", [CHARLIE_UID]: "commenter" },
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("folders").doc("f1").update({
      collabRoles: { [BOB_UID]: "admin", [CHARLIE_UID]: "commenter" },
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      collabRoles: { [BOB_UID]: "admin", [CHARLIE_UID]: "commenter" },
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      bpm: 128,
      genre: "Synthpop",
      coverFileName: "neon_cover.jpg",
      coverData: "data:image/jpeg;base64,/9j/4AAQ",
      updatedAt: new Date(Date.now() - 1200),
    })
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      coverData: "x".repeat(240001),
      updatedAt: new Date(Date.now() - 1150),
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("folders").doc("f1").update({
      coverData: "data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7",
      updatedAt: new Date(Date.now() - 1100),
    })
  );

  // Admin Bob kicks & bans Charlie (including updating comment/message memberUids)
  const kickBatch = bob.batch();
  kickBatch.update(bob.collection("collabProjects").doc(collabId), {
    memberUids: [ALICE_UID, BOB_UID],
    roleMap: { [BOB_UID]: "admin" },
    bannedUids: [CHARLIE_UID],
    blacklistedUsernames: ["dave_banned", "charlie_vox"],
    updatedAt: new Date(Date.now() - 1000),
  });
  kickBatch.update(bob.collection("users").doc(ALICE_UID).collection("folders").doc("f1"), {
    collaboratorUids: [BOB_UID],
    collabRoles: { [BOB_UID]: "admin" },
    updatedAt: new Date(Date.now() - 1000),
  });
  kickBatch.update(bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1"), {
    collaboratorUids: [BOB_UID],
    collabRoles: { [BOB_UID]: "admin" },
    updatedAt: new Date(Date.now() - 1000),
  });
  kickBatch.update(bob.collection("collabProjects").doc(collabId).collection("messages").doc("m1"), {
    memberUids: [ALICE_UID, BOB_UID],
  });
  kickBatch.update(bob.collection("collabProjects").doc(collabId).collection("comments").doc("c_track"), {
    memberUids: [ALICE_UID, BOB_UID],
  });
  await assertSucceeds(kickBatch.commit());

  // Charlie immediately loses read/write access to track, comments, and team chat
  await assertFails(charlie.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").get());
  await assertFails(charlie.collection("collabProjects").doc(collabId).collection("messages").doc("m1").get());
  await assertFails(charlie.collection("collabProjects").doc(collabId).collection("messages").get());
  await assertFails(charlie.collection("collabProjects").doc(collabId).collection("comments").doc("c_track").get());
  const emptyFiltered = await assertSucceeds(
    charlie.collection("collabProjects").doc(collabId).collection("messages").where("memberUids", "array-contains", CHARLIE_UID).get()
  );
  if (!emptyFiltered.empty) throw new Error("Expected kicked member filtered chat query to return 0 messages");
  await assertFails(
    charlie.collection("collabProjects").doc(collabId).collection("comments").doc("c_after_kick").set({
      ...baseComment,
      targetType: "track",
      trackId: "t1",
      structureLabel: "",
      structureIndex: -1,
      lineStart: 0,
      lineEnd: 0,
      quotedText: "",
      text: "Should be blocked",
      memberUids: [ALICE_UID, BOB_UID],
    })
  );

  // Admin Bob CANNOT kick or ban Host Alice
  await assertFails(
    bob.collection("collabProjects").doc(collabId).update({
      memberUids: [BOB_UID],
      bannedUids: [ALICE_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Public spotlights and Showcase publicReleases enforce owner, like, save, and comment parity", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const anon = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  // Unauthenticated reads blocked
  await assertFails(anon.collection("publicReleases").doc("rel_1").get());
  await assertFails(
    anon.collection("publicProfiles").doc(ALICE_UID).collection("spotlights").doc("track").get()
  );

  // Alice writes her pinned spotlight track & folder
  await assertSucceeds(
    alice.collection("publicProfiles").doc(ALICE_UID).collection("spotlights").doc("track").set({
      userId: ALICE_UID,
      trackId: "t1",
      folderId: "f1",
      folderName: "Midnight Echoes",
      name: "Subzero Drift",
      genre: "Indie",
      bpm: 120,
      mood: "Dreamy",
      status: "Idea",
      lyrics: "[Verse]\nCold light on the glass",
      coverData: "",
      updatedAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("publicProfiles").doc(ALICE_UID).collection("spotlights").doc("folder").set({
      userId: ALICE_UID,
      folderId: "f1",
      type: "album",
      name: "Midnight Echoes",
      genre: "Indie",
      mood: "Nocturnal",
      status: "Writing",
      notes: "Debut LP",
      coverData: "",
      tracks: [{ trackId: "t1", name: "Subzero Drift" }],
      updatedAt: now,
    })
  );

  // Bob can read Alice's spotlights, but cannot overwrite them
  await assertSucceeds(
    bob.collection("publicProfiles").doc(ALICE_UID).collection("spotlights").doc("track").get()
  );
  await assertSucceeds(
    bob.collection("publicProfiles").doc(ALICE_UID).collection("spotlights").doc("folder").get()
  );
  await assertFails(
    bob.collection("publicProfiles").doc(ALICE_UID).collection("spotlights").doc("track").set({
      userId: ALICE_UID,
      trackId: "t1",
      folderId: "f1",
      folderName: "Hacked",
      name: "Hacked",
      genre: "",
      bpm: 0,
      mood: "",
      status: "Idea",
      lyrics: "",
      updatedAt: now,
    })
  );

  // Alice publishes a public release
  await assertSucceeds(
    alice.collection("publicReleases").doc("rel_1").set({
      ownerId: ALICE_UID,
      ownerUsername: "alice_zero",
      ownerDisplayName: "Alice Zero",
      ownerAvatarData: "",
      releaseType: "folder",
      projectType: "album",
      sourceFolderId: "f1",
      sourceTrackId: "",
      title: "Midnight Echoes",
      genre: "Indie",
      mood: "Nocturnal",
      releaseTag: "Final",
      description: "Full release",
      credits: "Produced by Alice",
      coverData: "",
      tracks: [{ trackId: "t1", name: "Subzero Drift" }],
      likedByUids: [],
      likeCount: 0,
      savedByUids: [],
      commentCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot spoof title or edit Alice's release
  await assertFails(
    bob.collection("publicReleases").doc("rel_1").update({
      title: "Hijacked Title",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob can like & save the release properly
  await assertSucceeds(
    bob.collection("publicReleases").doc("rel_1").update({
      likedByUids: [BOB_UID],
      likeCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bob.collection("publicReleases").doc("rel_1").update({
      savedByUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Bob posts a comment and bumps commentCount
  const cBatch = bob.batch();
  cBatch.set(bob.collection("publicReleases").doc("rel_1").collection("comments").doc("c1"), {
    releaseId: "rel_1",
    authorId: BOB_UID,
    authorUsername: "bob_beats",
    authorDisplayName: "Bob Beats",
    authorAvatarData: "",
    text: "Incredible chorus!",
    createdAt: new Date(Date.now() - 800),
  });
  cBatch.update(bob.collection("publicReleases").doc("rel_1"), {
    commentCount: 1,
    updatedAt: new Date(Date.now() - 800),
  });
  await assertSucceeds(cBatch.commit());
});

test("Multi-track folder invite (12 tracks), Admin invites/re-invites, track collab creation, and collaborator queries", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 10000);

  await assertSucceeds(alice.collection("publicProfiles").doc(ALICE_UID).set(validPublicProfile(ALICE_UID, "alice_z", "Alice", now)));
  await assertSucceeds(bob.collection("publicProfiles").doc(BOB_UID).set(validPublicProfile(BOB_UID, "bob_beats", "Bob Beats", now)));
  await assertSucceeds(charlie.collection("publicProfiles").doc(CHARLIE_UID).set(validPublicProfile(CHARLIE_UID, "charlie_vox", "Charlie Vox", now)));

  // Alice creates folder f_big and 12 tracks
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("folders").doc("f_big").set(validFolder(ALICE_UID, now, { name: "Big LP" })));
  const trackIds = [];
  for (let i = 1; i <= 12; i++) {
    const tid = `track_${i}`;
    trackIds.push(tid);
    await assertSucceeds(
      alice.collection("users").doc(ALICE_UID).collection("tracks").doc(tid).set(
        validTrack(ALICE_UID, "f_big", now, { name: `Song ${i}`, orderIndex: i })
      )
    );
  }

  const fCollabId = `folder_${ALICE_UID}_f_big`;
  const bobInvId = `${fCollabId}_${BOB_UID}`;
  const charlieInvId = `${fCollabId}_${CHARLIE_UID}`;

  // Alice invites Bob as admin and Charlie as commenter
  const initBatch = alice.batch();
  initBatch.set(alice.collection("collabProjects").doc(fCollabId), {
    ownerId: ALICE_UID,
    scopeType: "folder",
    folderId: "f_big",
    trackId: "",
    trackIds,
    title: "Big LP",
    ownerName: "Alice",
    ownerUsername: "alice_z",
    memberUids: [ALICE_UID],
    roleMap: {},
    bannedUids: [],
    blacklistedUsernames: [],
    createdAt: now,
    updatedAt: now,
  });
  initBatch.set(alice.collection("collabInvites").doc(bobInvId), {
    collabId: fCollabId,
    scopeType: "folder",
    folderId: "f_big",
    trackId: "",
    projectTitle: "Big LP",
    ownerId: ALICE_UID,
    ownerName: "Alice",
    ownerUsername: "alice_z",
    fromUserId: ALICE_UID,
    fromUsername: "alice_z",
    fromDisplayName: "Alice",
    toUserId: BOB_UID,
    toUsername: "bob_beats",
    toDisplayName: "Bob Beats",
    viewerUids: [ALICE_UID, BOB_UID],
    role: "admin",
    status: "pending",
    createdAt: now,
    updatedAt: now,
  });
  initBatch.set(alice.collection("collabInvites").doc(charlieInvId), {
    collabId: fCollabId,
    scopeType: "folder",
    folderId: "f_big",
    trackId: "",
    projectTitle: "Big LP",
    ownerId: ALICE_UID,
    ownerName: "Alice",
    ownerUsername: "alice_z",
    fromUserId: ALICE_UID,
    fromUsername: "alice_z",
    fromDisplayName: "Alice",
    toUserId: CHARLIE_UID,
    toUsername: "charlie_vox",
    toDisplayName: "Charlie Vox",
    viewerUids: [ALICE_UID, CHARLIE_UID],
    role: "commenter",
    status: "pending",
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(initBatch.commit());

  // Bob accepts 12-track folder invite in one atomic batch (must stay well below 20-doc rule cap)
  const bobJoinBatch = bob.batch();
  const joinTime = new Date(Date.now() - 5000);
  bobJoinBatch.update(bob.collection("collabInvites").doc(bobInvId), {
    status: "accepted",
    updatedAt: joinTime,
  });
  bobJoinBatch.update(bob.collection("collabProjects").doc(fCollabId), {
    memberUids: [ALICE_UID, BOB_UID],
    roleMap: { [BOB_UID]: "admin" },
    updatedAt: joinTime,
  });
  bobJoinBatch.update(bob.collection("users").doc(ALICE_UID).collection("folders").doc("f_big"), {
    collaboratorUids: [BOB_UID],
    collabRoles: { [BOB_UID]: "admin" },
    updatedAt: joinTime,
  });
  for (const tid of trackIds) {
    bobJoinBatch.update(bob.collection("users").doc(ALICE_UID).collection("tracks").doc(tid), {
      collaboratorUids: [BOB_UID],
      collabRoles: { [BOB_UID]: "admin" },
      updatedAt: joinTime,
    });
  }
  await assertSucceeds(bobJoinBatch.commit());

  // Collaborator queries (used by Shared With Me) succeed for Bob
  const bobFoldersSnap = await assertSucceeds(
    bob.collection("users").doc(ALICE_UID).collection("folders")
      .where("collaboratorUids", "array-contains", BOB_UID)
      .get()
  );
  if (bobFoldersSnap.size !== 1) throw new Error("Expected Bob to see 1 shared folder");

  const bobTracksSnap = await assertSucceeds(
    bob.collection("users").doc(ALICE_UID).collection("tracks")
      .where("collaboratorUids", "array-contains", BOB_UID)
      .get()
  );
  if (bobTracksSnap.size !== 12) throw new Error(`Expected Bob to see 12 shared tracks, got ${bobTracksSnap.size}`);

  // Admin Bob can read Host-created pending invite for Charlie and update/resend it to writer
  await assertSucceeds(bob.collection("collabInvites").doc(charlieInvId).get());
  await assertSucceeds(
    bob.collection("collabInvites").doc(charlieInvId).update({
      fromUserId: BOB_UID,
      fromUsername: "bob_beats",
      fromDisplayName: "Bob Beats",
      projectTitle: "Big LP",
      viewerUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      role: "writer",
      status: "pending",
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // Admin Bob creates a track-level collab room on track_1 and invites Charlie
  const tCollabId = `track_${ALICE_UID}_track_1`;
  const tCharlieInvId = `${tCollabId}_${CHARLIE_UID}`;
  await assertSucceeds(bob.collection("collabProjects").doc(tCollabId).get());
  await assertSucceeds(bob.collection("collabInvites").doc(tCharlieInvId).get());

  const adminTrackCollabBatch = bob.batch();
  const tTime = new Date(Date.now() - 3000);
  adminTrackCollabBatch.set(bob.collection("collabProjects").doc(tCollabId), {
    ownerId: ALICE_UID,
    scopeType: "track",
    folderId: "f_big",
    trackId: "track_1",
    trackIds: ["track_1"],
    title: "Song 1",
    ownerName: "Alice",
    ownerUsername: "alice_z",
    memberUids: [ALICE_UID, BOB_UID],
    roleMap: { [BOB_UID]: "admin" },
    bannedUids: [],
    blacklistedUsernames: [],
    createdAt: tTime,
    updatedAt: tTime,
  });
  adminTrackCollabBatch.set(bob.collection("collabInvites").doc(tCharlieInvId), {
    collabId: tCollabId,
    scopeType: "track",
    folderId: "f_big",
    trackId: "track_1",
    projectTitle: "Song 1",
    ownerId: ALICE_UID,
    ownerName: "Alice",
    ownerUsername: "alice_z",
    fromUserId: BOB_UID,
    fromUsername: "bob_beats",
    fromDisplayName: "Bob Beats",
    toUserId: CHARLIE_UID,
    toUsername: "charlie_vox",
    toDisplayName: "Charlie Vox",
    viewerUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    role: "writer",
    status: "pending",
    createdAt: tTime,
    updatedAt: tTime,
  });
  await assertSucceeds(adminTrackCollabBatch.commit());

  // Unsynced track added to f_big can be read and self-synced by folder collaborator Bob, and Bob can self-leave
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("tracks").doc("track_late").set(
      validTrack(ALICE_UID, "f_big", now, { name: "Late Addition", orderIndex: 13 })
    )
  );
  await assertSucceeds(bob.collection("users").doc(ALICE_UID).collection("tracks").doc("track_late").get());
  await assertSucceeds(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("track_late").update({
      collaboratorUids: [BOB_UID],
      collabRoles: { [BOB_UID]: "admin" },
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("track_late").update({
      collaboratorUids: [],
      collabRoles: {},
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Atomic first-time folder & track commenting by owner without prior collab room succeeds", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 4000);

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("folders").doc("f_solo").set(validFolder(ALICE_UID, now)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t_solo").set(validTrack(ALICE_UID, "f_solo", now)));

  // First folder comment atomically creates folder collabProject + comment in one batch
  const fCollabId = `folder_${ALICE_UID}_f_solo`;
  const fBatch = alice.batch();
  fBatch.set(alice.collection("collabProjects").doc(fCollabId), {
    ownerId: ALICE_UID,
    scopeType: "folder",
    folderId: "f_solo",
    trackId: "",
    trackIds: ["t_solo"],
    title: "Midnight Echoes",
    ownerName: "Alice",
    ownerUsername: "alice_z",
    memberUids: [ALICE_UID],
    roleMap: {},
    bannedUids: [],
    blacklistedUsernames: [],
    createdAt: now,
    updatedAt: now,
  });
  fBatch.set(alice.collection("collabProjects").doc(fCollabId).collection("comments").doc("fc_1"), {
    collabId: fCollabId,
    targetType: "folder",
    folderId: "f_solo",
    trackId: "",
    structureLabel: "",
    structureIndex: -1,
    lineStart: 0,
    lineEnd: 0,
    quotedText: "",
    authorId: ALICE_UID,
    authorUsername: "alice_z",
    authorDisplayName: "Alice",
    authorRole: "host",
    text: "Keep the synths cohesive across every track.",
    resolved: false,
    memberUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(fBatch.commit());

  // First track comment from folder tracklist view atomically creates track collabProject + comment in one batch
  const tCollabId = `track_${ALICE_UID}_t_solo`;
  const tBatch = alice.batch();
  tBatch.set(alice.collection("collabProjects").doc(tCollabId), {
    ownerId: ALICE_UID,
    scopeType: "track",
    folderId: "f_solo",
    trackId: "t_solo",
    trackIds: ["t_solo"],
    title: "Subzero Drift",
    ownerName: "Alice",
    ownerUsername: "alice_z",
    memberUids: [ALICE_UID],
    roleMap: {},
    bannedUids: [],
    blacklistedUsernames: [],
    createdAt: now,
    updatedAt: now,
  });
  tBatch.set(alice.collection("collabProjects").doc(tCollabId).collection("comments").doc("tc_1"), {
    collabId: tCollabId,
    targetType: "track",
    folderId: "f_solo",
    trackId: "t_solo",
    structureLabel: "",
    structureIndex: -1,
    lineStart: 0,
    lineEnd: 0,
    quotedText: "",
    authorId: ALICE_UID,
    authorUsername: "alice_z",
    authorDisplayName: "Alice",
    authorRole: "host",
    text: "Remember to double the pre-chorus harmony.",
    resolved: false,
    memberUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(tBatch.commit());

  // Non-member Bob still cannot read or comment
  await assertFails(bob.collection("collabProjects").doc(tCollabId).collection("comments").doc("tc_1").get());
  await assertFails(
    bob.collection("collabProjects").doc(tCollabId).collection("comments").doc("tc_bad").set({
      collabId: tCollabId,
      targetType: "track",
      folderId: "f_solo",
      trackId: "t_solo",
      structureLabel: "",
      structureIndex: -1,
      lineStart: 0,
      lineEnd: 0,
      quotedText: "",
      authorId: BOB_UID,
      authorUsername: "bob_beats",
      authorDisplayName: "Bob Beats",
      authorRole: "commenter",
      text: "Unauthorized comment",
      resolved: false,
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Collaborative track voice memos: all collaborators can listen, writers/admins can record/edit, commenters are blocked", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const DAVE_UID = "dave_outsider";
  const dave = testEnv.authenticatedContext(DAVE_UID).firestore();
  const now = new Date(Date.now() - 8000);

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("folders").doc("f1").set(
    validFolder(ALICE_UID, now, {
      collaboratorUids: [BOB_UID, CHARLIE_UID],
      collabRoles: { [BOB_UID]: "writer", [CHARLIE_UID]: "commenter" },
    })
  ));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").set(
    validTrack(ALICE_UID, "f1", now, {
      collaboratorUids: [BOB_UID, CHARLIE_UID],
      collabRoles: { [BOB_UID]: "writer", [CHARLIE_UID]: "commenter" },
    })
  ));

  const memosRef = alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos");
  const baseMemo = (uid, username, displayName, overrides = {}) => ({
    userId: ALICE_UID,
    trackId: "t1",
    folderId: "f1",
    name: "Chorus Hook Take 1",
    structureLabel: "Chorus",
    authorId: uid,
    authorUsername: username,
    authorDisplayName: displayName,
    durationMs: 14200,
    audioFileName: "memo_hook.m4a",
    audioData: "AAAAHGZ0eXBNNEEgAAAAAE00QSBtcDQyaXNvbQ==",
    createdAt: new Date(Date.now() - 3000),
    updatedAt: new Date(Date.now() - 3000),
    ...overrides,
  });

  // Host Alice records a memo on "Entire Track"
  await assertSucceeds(
    memosRef.doc("vm_host").set(
      baseMemo(ALICE_UID, "alice_z", "Alice", {
        name: "Full Rough Idea",
        structureLabel: "",
      })
    )
  );

  // Writer Bob records a memo categorized under "Chorus"
  await assertSucceeds(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").doc("vm_writer").set(
      baseMemo(BOB_UID, "bob_beats", "Bob Beats")
    )
  );

  // Commenter Charlie CANNOT record a voice memo
  await assertFails(
    charlie.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").doc("vm_commenter").set(
      baseMemo(CHARLIE_UID, "charlie_vox", "Charlie Vox")
    )
  );

  // Non-collaborator Dave CANNOT read or record voice memos
  await assertFails(dave.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").get());
  await assertFails(
    dave.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").doc("vm_dave").set(
      baseMemo(DAVE_UID, "dave_outsider", "Dave")
    )
  );

  // ALL collaborators (Host, Writer, Commenter) CAN list and get all memos
  const charlieList = await assertSucceeds(
    charlie.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").get()
  );
  if (charlieList.size !== 2) throw new Error(`Expected Commenter to see 2 memos, got ${charlieList.size}`);
  await assertSucceeds(
    charlie.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").doc("vm_writer").get()
  );

  // Writer Bob can rename / recategorize his own memo, NOT Alice's memo
  await assertSucceeds(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").doc("vm_writer").update({
      name: "Chorus Hook Take 2",
      structureLabel: "Pre-Chorus",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").doc("vm_host").update({
      name: "Tampered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Commenter Charlie CANNOT update or delete any memo
  await assertFails(
    charlie.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").doc("vm_writer").update({
      name: "Unauthorized Rename",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    charlie.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").doc("vm_writer").delete()
  );

  // Promote Charlie to admin -> now Charlie can delete any memo
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").update({
      collabRoles: { [BOB_UID]: "writer", [CHARLIE_UID]: "admin" },
      updatedAt: new Date(Date.now() - 900),
    })
  );
  await assertSucceeds(
    charlie.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").collection("memos").doc("vm_writer").delete()
  );
});

test("Legacy memo structureLabel updates, Account Deleted DM anonymization & Close DM deletion", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(alice.collection("publicProfiles").doc(ALICE_UID).set(validPublicProfile(ALICE_UID, "alice_z", "Alice", now)));
  await assertSucceeds(bob.collection("publicProfiles").doc(BOB_UID).set(validPublicProfile(BOB_UID, "bob_beats", "Bob Beats", now)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("folders").doc("f1").set(validFolder(ALICE_UID, now)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t1").set(validTrack(ALICE_UID, "f1", now)));

  // Legacy memo with structureLabel can be created & recategorized
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("memos").doc("m_leg").set(
      validMemo(ALICE_UID, "t1", now, { structureLabel: "Verse" })
    )
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("memos").doc("m_leg").update({
      name: "Bridge Take",
      structureLabel: "Bridge",
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Conversation anonymized to Account Deleted, and Close DM removes conversation + messages
  const convId = pairId(ALICE_UID, BOB_UID);
  const convRef = alice.collection("conversations").doc(convId);
  const msgRef = convRef.collection("messages").doc("m1");
  const initBatch = alice.batch();
  initBatch.set(convRef, {
    participantUids: [ALICE_UID, BOB_UID],
    requesterId: ALICE_UID,
    recipientId: BOB_UID,
    requesterName: "Alice",
    requesterUsername: "alice_z",
    recipientName: "Bob Beats",
    recipientUsername: "bob_beats",
    requestStatus: "pending",
    lastMessageText: "Hello",
    lastSenderId: ALICE_UID,
    unreadByUid: BOB_UID,
    createdAt: now,
    updatedAt: now,
  });
  initBatch.set(msgRef, {
    conversationId: convId,
    senderId: ALICE_UID,
    participantUids: [ALICE_UID, BOB_UID],
    text: "Hello",
    createdAt: now,
  });
  await assertSucceeds(initBatch.commit());

  await assertSucceeds(
    alice.collection("conversations").doc(convId).update({
      requesterName: "Account Deleted",
      requesterUsername: "",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const closeBatch = bob.batch();
  closeBatch.delete(bob.collection("conversations").doc(convId).collection("messages").doc("m1"));
  closeBatch.delete(bob.collection("conversations").doc(convId));
  await assertSucceeds(closeBatch.commit());
});

test("Username lookup directory: exact unauth get for login, list denied, hijack denied", async () => {
  const user = testEnv.authenticatedContext(ALICE_UID).firestore();
  const other = testEnv.authenticatedContext(BOB_UID).firestore();
  const anon = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(user.collection("users").doc(ALICE_UID).set(validSettings(ALICE_UID, now, { username: "alice_z", displayName: "Alice" })));
  await assertSucceeds(other.collection("users").doc(BOB_UID).set(validSettings(BOB_UID, now, { username: "bob_beats", displayName: "Bob" })));

  // /usernames/{username}: create, exact unauth get for login, list denied, hijack denied
  await assertSucceeds(user.collection("usernames").doc("alice_z").set({
    userId: ALICE_UID,
    username: "alice_z",
    authEmail: "alice_z@users.absolutezero.app",
    createdAt: now,
    updatedAt: now,
  }));
  await assertSucceeds(anon.collection("usernames").doc("alice_z").get());
  await assertFails(anon.collection("usernames").get());
  await assertFails(user.collection("usernames").get());
  await assertFails(other.collection("usernames").doc("alice_z").set({
    userId: BOB_UID,
    username: "alice_z",
    authEmail: "hijack@users.absolutezero.app",
    createdAt: now,
    updatedAt: now,
  }));
});

test("Account deletion frees username & email; orphaned claims after Firebase deletion are reclaimable safely", async () => {
  const OLD_UID = "old_user_1";
  const REBORN_SAME_EMAIL_UID = "reborn_same_email_2";
  const OTHER_UID = "other_user_3";
  const TERM_UID = "terminated_user_4";
  const now = new Date(Date.now() - 5000);

  const oldCtx = testEnv.authenticatedContext(OLD_UID, { email: "Alice@Example.com" }).firestore();
  const rebornSameEmail = testEnv.authenticatedContext(REBORN_SAME_EMAIL_UID, { email: "alice@example.com" }).firestore();
  const otherDiffEmail = testEnv.authenticatedContext(OTHER_UID, { email: "other@example.com" }).firestore();
  const termCtx = testEnv.authenticatedContext(TERM_UID, { email: "term@example.com" }).firestore();

  // 1. Seed active user A with email Alice@Example.com and username alice_free
  await assertSucceeds(oldCtx.collection("users").doc(OLD_UID).set(validSettings(OLD_UID, now, { email: "alice@example.com", username: "alice_free", displayName: "Alice" })));
  await assertSucceeds(oldCtx.collection("publicProfiles").doc(OLD_UID).set(validPublicProfile(OLD_UID, "alice_free", "Alice", now)));
  await assertSucceeds(oldCtx.collection("publicProfiles").doc(OLD_UID).collection("spotlights").doc("track").set({
    userId: OLD_UID,
    trackId: "t1",
    folderId: "f1",
    folderName: "Album",
    name: "Song 1",
    genre: "Pop",
    bpm: 110,
    mood: "Bright",
    status: "Idea",
    lyrics: "",
    updatedAt: now,
  }));
  await assertSucceeds(oldCtx.collection("usernames").doc("alice_free").set({
    userId: OLD_UID,
    username: "alice_free",
    authEmail: "alice@example.com",
    createdAt: now,
    updatedAt: now,
  }));

  // 2. Active user's handle & profile CANNOT be stolen or deleted by another user with a different email
  await assertFails(otherDiffEmail.collection("usernames").doc("alice_free").update({
    userId: OTHER_UID,
    authEmail: "other@example.com",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(otherDiffEmail.collection("usernames").doc("alice_free").delete());
  await assertFails(otherDiffEmail.collection("publicProfiles").doc(OLD_UID).delete());
  await assertFails(otherDiffEmail.collection("publicProfiles").doc(OLD_UID).collection("spotlights").doc("track").delete());

  // 3. Re-signing up with same email after deleting user from Firebase Auth (new UID, same email, users/{OLD_UID} still present):
  //    batch atomically cleans stale spotlight/profile & reclaims /usernames/alice_free
  const reclaimBatch = rebornSameEmail.batch();
  reclaimBatch.delete(rebornSameEmail.collection("publicProfiles").doc(OLD_UID).collection("spotlights").doc("track"));
  reclaimBatch.delete(rebornSameEmail.collection("publicProfiles").doc(OLD_UID));
  reclaimBatch.set(rebornSameEmail.collection("users").doc(REBORN_SAME_EMAIL_UID), validSettings(REBORN_SAME_EMAIL_UID, now, { email: "alice@example.com", username: "alice_free", displayName: "Alice" }));
  reclaimBatch.set(rebornSameEmail.collection("publicProfiles").doc(REBORN_SAME_EMAIL_UID), validPublicProfile(REBORN_SAME_EMAIL_UID, "alice_free", "Alice", now));
  reclaimBatch.update(rebornSameEmail.collection("usernames").doc("alice_free"), {
    userId: REBORN_SAME_EMAIL_UID,
    authEmail: "alice@example.com",
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(reclaimBatch.commit());

  // 4. If user's /users/{uid} doc is deleted from Firestore Console without ban/termination,
  //    another user CAN reclaim the orphaned handle & delete stale publicProfile
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(REBORN_SAME_EMAIL_UID).delete();
  });
  const orphanTakeoverBatch = otherDiffEmail.batch();
  orphanTakeoverBatch.delete(otherDiffEmail.collection("publicProfiles").doc(REBORN_SAME_EMAIL_UID));
  orphanTakeoverBatch.set(otherDiffEmail.collection("users").doc(OTHER_UID), validSettings(OTHER_UID, now, { email: "other@example.com", username: "alice_free", displayName: "Other" }));
  orphanTakeoverBatch.set(otherDiffEmail.collection("publicProfiles").doc(OTHER_UID), validPublicProfile(OTHER_UID, "alice_free", "Other", now));
  orphanTakeoverBatch.update(otherDiffEmail.collection("usernames").doc("alice_free"), {
    userId: OTHER_UID,
    authEmail: "other@example.com",
    updatedAt: new Date(Date.now() - 200),
  });
  await assertSucceeds(orphanTakeoverBatch.commit());

  // 5. Self-delete clears publicProfile, usernames claim, and user doc cleanly
  await assertSucceeds(otherDiffEmail.collection("publicProfiles").doc(OTHER_UID).delete());
  await assertSucceeds(otherDiffEmail.collection("usernames").doc("alice_free").delete());
  await assertSucceeds(otherDiffEmail.collection("users").doc(OTHER_UID).delete());
});

test("Public profile email privacy: hidden by default, publicEmail rejected when showEmailOnProfile is false", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // 1. Valid private profile (showEmailOnProfile = false, publicEmail = "")
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).set(
    validSettings(ALICE_UID, now, { email: "alice@studio.dev", showEmailOnProfile: false })
  ));
  await assertSucceeds(alice.collection("publicProfiles").doc(ALICE_UID).set(
    validPublicProfile(ALICE_UID, "alice_hidden", "Alice", now, {
      showEmailOnProfile: false,
      publicEmail: "",
    })
  ));

  // 2. Exposing publicEmail while showEmailOnProfile is false FAILS
  await assertFails(alice.collection("publicProfiles").doc(ALICE_UID).update({
    showEmailOnProfile: false,
    publicEmail: "alice@studio.dev",
    updatedAt: now,
  }));

  // 3. Invalid email format in publicEmail FAILS even when showEmailOnProfile is true
  await assertFails(alice.collection("publicProfiles").doc(ALICE_UID).update({
    showEmailOnProfile: true,
    publicEmail: "not-an-email",
    updatedAt: now,
  }));

  // 4. Opting in with valid publicEmail SUCCEEDS
  await assertSucceeds(alice.collection("publicProfiles").doc(ALICE_UID).update({
    showEmailOnProfile: true,
    publicEmail: "alice@studio.dev",
    updatedAt: now,
  }));

  // 5. Hiding email clears publicEmail cleanly
  await assertSucceeds(alice.collection("publicProfiles").doc(ALICE_UID).update({
    showEmailOnProfile: false,
    publicEmail: "",
    updatedAt: now,
  }));
});

test("accentAngleDeg gradient angle, folder upgrade (EP->Album), Viewer role & Version History rules", async () => {
  const OWNER = ALICE_UID;
  const ADMIN = BOB_UID;
  const VIEWER = CHARLIE_UID;
  const WRITER = "writer_999";

  const owner = testEnv.authenticatedContext(OWNER).firestore();
  const admin = testEnv.authenticatedContext(ADMIN).firestore();
  const viewer = testEnv.authenticatedContext(VIEWER).firestore();
  const writer = testEnv.authenticatedContext(WRITER).firestore();
  const now = new Date(Date.now() - 5000);

  // 1. UserSettings accentAngleDeg validation (0..360 allowed, outside fails)
  await assertSucceeds(owner.collection("users").doc(OWNER).set(
    validSettings(OWNER, now, { accentMode: "grad", accentAngleDeg: 135 })
  ));
  await assertSucceeds(owner.collection("users").doc(OWNER).update({
    accentAngleDeg: 360,
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(owner.collection("users").doc(OWNER).update({
    accentAngleDeg: 361,
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(owner.collection("users").doc(OWNER).update({
    accentAngleDeg: -1,
    updatedAt: new Date(Date.now() - 500),
  }));

  // 2. Seed EP folder, track, and collabProject with Admin + Writer + Viewer roles
  const collabId = `folder_${OWNER}_ep1`;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(OWNER).collection("folders").doc("ep1").set(
      validFolder(OWNER, now, {
        type: "ep",
        name: "Northwind EP",
        collaboratorUids: [ADMIN, VIEWER, WRITER],
        collabRoles: {
          [ADMIN]: "admin",
          [VIEWER]: "viewer",
          [WRITER]: "writer",
        },
      })
    );
    await db.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").set(
      validTrack(OWNER, "ep1", now, {
        collaboratorUids: [ADMIN, VIEWER, WRITER],
        collabRoles: {
          [ADMIN]: "admin",
          [VIEWER]: "viewer",
          [WRITER]: "writer",
        },
      })
    );
    await db.collection("collabProjects").doc(collabId).set({
      ownerId: OWNER,
      scopeType: "folder",
      folderId: "ep1",
      trackId: "",
      trackIds: ["t_ep1"],
      title: "Northwind EP",
      ownerName: "Alice",
      ownerUsername: "alice_z",
      memberUids: [OWNER, ADMIN, VIEWER, WRITER],
      roleMap: {
        [ADMIN]: "admin",
        [VIEWER]: "viewer",
        [WRITER]: "writer",
      },
      bannedUids: [],
      blacklistedUsernames: [],
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").collection("memos").doc("memo_1").set({
      userId: OWNER,
      trackId: "t_ep1",
      folderId: "ep1",
      name: "Acoustic Hook",
      structureLabel: "Chorus",
      authorId: OWNER,
      authorUsername: "alice_z",
      authorDisplayName: "Alice",
      durationMs: 4200,
      audioFileName: "hook.m4a",
      audioData: "AAAA",
      createdAt: now,
      updatedAt: now,
    });
  });

  // 3. Viewer CAN read folder, track, memos; CANNOT write track, record memo, comment, or chat
  await assertSucceeds(viewer.collection("users").doc(OWNER).collection("folders").doc("ep1").get());
  await assertSucceeds(viewer.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").get());
  await assertSucceeds(viewer.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").collection("memos").get());

  await assertFails(viewer.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").update({
    lyrics: "Viewer overwrite",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(viewer.collection("users").doc(OWNER).collection("folders").doc("ep1").update({
    notes: "Viewer notes",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(viewer.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").collection("memos").doc("m_v").set({
    userId: OWNER,
    trackId: "t_ep1",
    folderId: "ep1",
    name: "Blocked",
    structureLabel: "",
    authorId: VIEWER,
    authorUsername: "viewer_u",
    authorDisplayName: "Viewer",
    durationMs: 1000,
    audioFileName: "m.m4a",
    audioData: "AAAA",
    createdAt: now,
    updatedAt: now,
  }));
  await assertFails(viewer.collection("collabProjects").doc(collabId).collection("comments").doc("c_v").set({
    collabId,
    targetType: "track",
    folderId: "ep1",
    trackId: "t_ep1",
    structureLabel: "",
    structureIndex: -1,
    lineStart: 0,
    lineEnd: 0,
    quotedText: "",
    authorId: VIEWER,
    authorUsername: "viewer_u",
    authorDisplayName: "Viewer",
    authorRole: "viewer",
    text: "Viewer cannot comment",
    resolved: false,
    memberUids: [OWNER, ADMIN, VIEWER, WRITER],
    createdAt: now,
    updatedAt: now,
  }));
  await assertFails(viewer.collection("collabProjects").doc(collabId).collection("messages").doc("msg_v").set({
    collabId,
    senderId: VIEWER,
    senderUsername: "viewer_u",
    senderDisplayName: "Viewer",
    senderRole: "viewer",
    text: "Viewer cannot chat",
    memberUids: [OWNER, ADMIN, VIEWER, WRITER],
    createdAt: now,
  }));

  // 4. Folder type upgrade (ep -> album) allowed for Owner & Admin, denied for Writer & Viewer
  await assertFails(writer.collection("users").doc(OWNER).collection("folders").doc("ep1").update({
    type: "album",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertFails(viewer.collection("users").doc(OWNER).collection("folders").doc("ep1").update({
    type: "album",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertSucceeds(admin.collection("users").doc(OWNER).collection("folders").doc("ep1").update({
    type: "album",
    updatedAt: new Date(Date.now() - 1000),
  }));
  await assertSucceeds(owner.collection("users").doc(OWNER).collection("folders").doc("ep1").update({
    type: "ep",
    updatedAt: new Date(Date.now() - 500),
  }));

  // 5. Folder & Track Version History: Host/Owner & Admin can create/get/list/delete; update denied; Writer/Viewer denied
  const folderVerDoc = {
    scopeType: "folder",
    ownerId: OWNER,
    folderId: "ep1",
    trackId: "",
    label: "Manual Save v1",
    saveKind: "manual",
    authorId: ADMIN,
    authorUsername: "bob_beats",
    authorDisplayName: "Bob",
    folderType: "ep",
    folderName: "Northwind EP",
    folderGenre: "Indie",
    folderMood: "Nocturnal",
    folderTargetDate: "2026-12-01",
    folderNotes: "Debut",
    folderStatus: "Writing",
    folderCoverFileName: "",
    folderCoverData: "",
    trackName: "",
    trackGenre: "",
    trackBpm: 0,
    trackMood: "",
    trackStatus: "",
    trackLyrics: "",
    trackNotes: "",
    trackCoverFileName: "",
    trackCoverData: "",
    tracks: [],
    createdAt: now,
  };
  await assertSucceeds(admin.collection("users").doc(OWNER).collection("folders").doc("ep1").collection("versions").doc("v_f1").set(folderVerDoc));
  await assertSucceeds(owner.collection("users").doc(OWNER).collection("folders").doc("ep1").collection("versions").get());
  await assertFails(owner.collection("users").doc(OWNER).collection("folders").doc("ep1").collection("versions").doc("v_f1").update({ label: "Tampered" }));
  await assertFails(writer.collection("users").doc(OWNER).collection("folders").doc("ep1").collection("versions").get());
  await assertFails(viewer.collection("users").doc(OWNER).collection("folders").doc("ep1").collection("versions").get());
  await assertFails(writer.collection("users").doc(OWNER).collection("folders").doc("ep1").collection("versions").doc("v_fw").set({ ...folderVerDoc, authorId: WRITER }));
  await assertSucceeds(admin.collection("users").doc(OWNER).collection("folders").doc("ep1").collection("versions").doc("v_f1").delete());

  const trackVerDoc = {
    ...folderVerDoc,
    scopeType: "track",
    folderId: "ep1",
    trackId: "t_ep1",
    label: "Auto-save on close",
    saveKind: "auto",
    authorId: OWNER,
    authorUsername: "alice_z",
    authorDisplayName: "Alice",
    folderType: "",
    folderName: "",
    folderGenre: "",
    folderMood: "",
    folderTargetDate: "",
    folderNotes: "",
    folderStatus: "",
    trackName: "Subzero Drift",
    trackGenre: "Indie",
    trackBpm: 120,
    trackMood: "Dreamy",
    trackStatus: "Idea",
    trackLyrics: "[Verse]\nCold light",
    trackNotes: "",
  };
  await assertSucceeds(owner.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").collection("versions").doc("v_t1").set(trackVerDoc));
  await assertSucceeds(admin.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").collection("versions").get());
  await assertFails(writer.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").collection("versions").get());
  await assertFails(viewer.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").collection("versions").get());
  await assertFails(owner.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").collection("versions").doc("v_t1").update({ label: "Tampered" }));
  await assertSucceeds(admin.collection("users").doc(OWNER).collection("tracks").doc("t_ep1").collection("versions").doc("v_t1").delete());
});

test("Legacy createdAt backfill on users/publicProfiles & stale publicEmail cleanup", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 4000);
  const newer = new Date(Date.now() - 1000);

  // Seed legacy user & publicProfile missing createdAt and having stale publicEmail while hidden
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const { createdAt: _omit1, ...legacyUser } = validSettings(ALICE_UID, now, {
      username: "alice_legacy",
      displayName: "Alice",
      showEmailOnProfile: false,
    });
    await db.collection("users").doc(ALICE_UID).set(legacyUser);

    const { createdAt: _omit2, ...legacyPub } = validPublicProfile(ALICE_UID, "alice_legacy", "Alice", now, {
      showEmailOnProfile: false,
      publicEmail: "stale@example.com",
    });
    await db.collection("publicProfiles").doc(ALICE_UID).set(legacyPub);
  });

  // Backfilling missing createdAt and clearing stale publicEmail succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set(
      validSettings(ALICE_UID, newer, {
        username: "alice_legacy",
        displayName: "Alice",
        showEmailOnProfile: false,
        theme: "dark",
      })
    )
  );
  await assertSucceeds(
    alice.collection("publicProfiles").doc(ALICE_UID).set(
      validPublicProfile(ALICE_UID, "alice_legacy", "Alice", newer, {
        showEmailOnProfile: false,
        publicEmail: "",
      })
    )
  );

  // Once createdAt exists, tampering with createdAt fails
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    alice.collection("publicProfiles").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Collab suggestions restricted to Host, Admin, and Writer (Commenter/Viewer blocked)", async () => {
  const OWNER = ALICE_UID;
  const ADMIN = BOB_UID;
  const COMMENTER = CHARLIE_UID;
  const WRITER = "writer_sugg_1";
  const VIEWER = "viewer_sugg_2";

  const owner = testEnv.authenticatedContext(OWNER).firestore();
  const admin = testEnv.authenticatedContext(ADMIN).firestore();
  const writer = testEnv.authenticatedContext(WRITER).firestore();
  const commenter = testEnv.authenticatedContext(COMMENTER).firestore();
  const viewer = testEnv.authenticatedContext(VIEWER).firestore();
  const now = new Date(Date.now() - 5000);
  const collabId = `folder_${OWNER}_f_sugg`;
  const members = [OWNER, ADMIN, WRITER, COMMENTER, VIEWER];

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(OWNER).collection("folders").doc("f_sugg").set(
      validFolder(OWNER, now, {
        collaboratorUids: [ADMIN, WRITER, COMMENTER, VIEWER],
        collabRoles: { [ADMIN]: "admin", [WRITER]: "writer", [COMMENTER]: "commenter", [VIEWER]: "viewer" },
      })
    );
    await db.collection("users").doc(OWNER).collection("tracks").doc("t_sugg").set(
      validTrack(OWNER, "f_sugg", now, {
        collaboratorUids: [ADMIN, WRITER, COMMENTER, VIEWER],
        collabRoles: { [ADMIN]: "admin", [WRITER]: "writer", [COMMENTER]: "commenter", [VIEWER]: "viewer" },
      })
    );
    await db.collection("collabProjects").doc(collabId).set({
      ownerId: OWNER,
      scopeType: "folder",
      folderId: "f_sugg",
      trackId: "",
      trackIds: ["t_sugg"],
      title: "Midnight Echoes",
      ownerName: "Alice",
      ownerUsername: "alice_z",
      memberUids: members,
      roleMap: { [ADMIN]: "admin", [WRITER]: "writer", [COMMENTER]: "commenter", [VIEWER]: "viewer" },
      bannedUids: [],
      blacklistedUsernames: [],
      createdAt: now,
      updatedAt: now,
    });
  });

  const makeSuggestion = (uid, role) => ({
    collabId,
    targetType: "lines",
    folderId: "f_sugg",
    trackId: "t_sugg",
    structureLabel: "Verse",
    structureIndex: 0,
    lineStart: 0,
    lineEnd: 0,
    quotedText: "Cold light on the glass",
    proposedText: "Neon glow on the glass",
    note: "Punchier imagery",
    status: "open",
    authorId: uid,
    authorUsername: `${role}_u`,
    authorDisplayName: `${role} User`,
    authorRole: role,
    reviewedByUid: "",
    reviewedByName: "",
    memberUids: members,
    createdAt: now,
    updatedAt: now,
  });

  const suggCol = (ctx) => ctx.collection("collabProjects").doc(collabId).collection("suggestions");

  // Host, Admin, and Writer CAN create suggestions
  await assertSucceeds(suggCol(owner).doc("s_host").set(makeSuggestion(OWNER, "host")));
  await assertSucceeds(suggCol(admin).doc("s_admin").set(makeSuggestion(ADMIN, "admin")));
  await assertSucceeds(suggCol(writer).doc("s_writer").set(makeSuggestion(WRITER, "writer")));

  // Commenter and Viewer CANNOT create suggestions (even if forging authorRole)
  await assertFails(suggCol(commenter).doc("s_comm").set(makeSuggestion(COMMENTER, "commenter")));
  await assertFails(suggCol(commenter).doc("s_comm_forge").set(makeSuggestion(COMMENTER, "writer")));
  await assertFails(suggCol(viewer).doc("s_view").set(makeSuggestion(VIEWER, "viewer")));
  await assertFails(suggCol(viewer).doc("s_view_forge").set(makeSuggestion(VIEWER, "writer")));

  // Writer CANNOT accept someone else's suggestion; Admin CAN accept Writer's suggestion
  await assertFails(
    suggCol(writer).doc("s_host").update({
      status: "accepted",
      reviewedByUid: WRITER,
      reviewedByName: "Writer User",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    suggCol(admin).doc("s_writer").update({
      status: "accepted",
      reviewedByUid: ADMIN,
      reviewedByName: "Admin User",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Song references on tracks (including writer updates)", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const writer = testEnv.authenticatedContext(BOB_UID).firestore();
  const commenter = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("folders").doc("f_ref").set(
      validFolder(ALICE_UID, now, {
        collaboratorUids: [BOB_UID, CHARLIE_UID],
        collabRoles: { [BOB_UID]: "writer", [CHARLIE_UID]: "commenter" },
      })
    )
  );

  const sampleRef = (idx) => ({
    spotifyUrl: `https://open.spotify.com/track/track_${idx}`,
    spotifyTrackId: `track_${idx}`,
    title: `Reference Song ${idx}`,
    artist: "Artist Name",
    albumId: "alb_1",
    albumName: "Album Name",
    coverUrl: "https://i.scdn.co/image/sample",
    releaseType: "album",
  });

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t_ref").set(
      validTrack(ALICE_UID, "f_ref", now, {
        collaboratorUids: [BOB_UID, CHARLIE_UID],
        collabRoles: { [BOB_UID]: "writer", [CHARLIE_UID]: "commenter" },
        references: [sampleRef(1), sampleRef(2)],
      })
    )
  );

  // Writer CAN update track references
  await assertSucceeds(
    writer.collection("users").doc(ALICE_UID).collection("tracks").doc("t_ref").update({
      references: [sampleRef(1), sampleRef(2), sampleRef(3)],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Commenter CANNOT update track references
  await assertFails(
    commenter.collection("users").doc(ALICE_UID).collection("tracks").doc("t_ref").update({
      references: [sampleRef(9)],
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Exceeding 60 references FAILS
  const tooManyRefs = Array.from({ length: 61 }, (_, i) => sampleRef(i));
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t_ref").update({
      references: tooManyRefs,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Full 51-field UserSettings create & settings updates stay within Firestore rules limits", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const fullUser = validSettings(ALICE_UID, now, {
    email: "alice@example.com",
    username: "alice_full",
    displayName: "Alice Full",
    profileSetupDone: true,
    bio: "Songwriter & producer",
    roles: "Producer",
    location: "NYC",
    avatarFileName: "a.jpg",
    avatarData: "YWJj",
    bannerData: "ZGVm",
    showEmailOnProfile: false,
    pinnedTrackId: "t1",
    pinnedFolderId: "f1",
    theme: "dark",
    fxEnabled: true,
    accentMode: "grad",
    accentAngleDeg: 135,
    profileThemeMode: "grad",
    profileThemeAH: 195,
    profileThemeAS: 85,
    profileThemeAL: 42,
    profileThemeBH: 275,
    profileThemeBS: 80,
    profileThemeBL: 58,
    profileThemeAngleDeg: 135,
    customStatusText: "In studio",
    customStatusExpiresAtMs: 123456,
    hideStudioMiniCover: true,
  });

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).set(fullUser));
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      theme: "light",
      fxEnabled: false,
      accentMode: "solid",
      accentAngleDeg: 45,
      hideStudioMiniCover: false,
      hubSort: "alpha",
      folderSort: "custom",
      customStatusText: "Mixing",
      customStatusExpiresAtMs: 999999,
      profileThemeMode: "solid",
      profileThemeAngleDeg: 90,
      showEmailOnProfile: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      role: "owner",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Voice memo audio overwrite succeeds for author/admin and fails for viewer/commenter", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const writer = testEnv.authenticatedContext(BOB_UID).firestore();
  const commenter = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("folders").doc("f_memo_edit").set(validFolder(ALICE_UID, now));
    await db.collection("users").doc(ALICE_UID).collection("tracks").doc("t_memo_edit").set(
      validTrack(ALICE_UID, "f_memo_edit", now, {
        collaboratorUids: [BOB_UID, CHARLIE_UID],
        collabRoles: { [BOB_UID]: "writer", [CHARLIE_UID]: "commenter" },
      })
    );
  });

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t_memo_edit").collection("memos").doc("m1").set({
      userId: ALICE_UID,
      trackId: "t_memo_edit",
      folderId: "f_memo_edit",
      name: "Chorus Hook",
      structureLabel: "Chorus",
      authorId: ALICE_UID,
      authorUsername: "alice",
      authorDisplayName: "Alice",
      durationMs: 12000,
      audioFileName: "hook.m4a",
      audioData: "AAAA",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Author can overwrite audioData and durationMs (Save to Existing)
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("tracks").doc("t_memo_edit").collection("memos").doc("m1").update({
      audioFileName: "hook_trim.m4a",
      audioData: "BBBB",
      durationMs: 8500,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Commenter cannot overwrite or record
  await assertFails(
    commenter.collection("users").doc(ALICE_UID).collection("tracks").doc("t_memo_edit").collection("memos").doc("m1").update({
      audioData: "CCCC",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Writer cannot overwrite someone else's memo audio
  await assertFails(
    writer.collection("users").doc(ALICE_UID).collection("tracks").doc("t_memo_edit").collection("memos").doc("m1").update({
      audioData: "CCCC",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Friend Group Chat (<=10 members) and DM/Group pinning rules", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Group chat with > 10 members fails
  const eleven = Array.from({ length: 11 }, (_, i) => `u_${i}`);
  eleven[0] = ALICE_UID;
  await assertFails(
    alice.collection("conversations").doc("grp_too_big").set({
      groupChat: true,
      groupName: "Big Room",
      adminUid: ALICE_UID,
      participantUids: eleven,
      requestStatus: "accepted",
      lastMessageText: "Hi all",
      lastSenderId: ALICE_UID,
      unreadByUids: eleven.slice(1),
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid 3-member group chat succeeds
  await assertSucceeds(
    alice.collection("conversations").doc("grp_writers").set({
      groupChat: true,
      groupName: "Late Night Writers",
      groupIconData: "YWJj",
      adminUid: ALICE_UID,
      participantUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob", [CHARLIE_UID]: "Charlie" },
      participantUsernames: { [ALICE_UID]: "alice", [BOB_UID]: "bob", [CHARLIE_UID]: "charlie" },
      requestStatus: "accepted",
      lastMessageText: "Group created",
      lastSenderId: ALICE_UID,
      unreadByUid: "",
      unreadByUids: [BOB_UID, CHARLIE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can send message in group chat & mention @charlie
  await assertSucceeds(
    bob.collection("conversations").doc("grp_writers").collection("messages").doc("msg1").set({
      conversationId: "grp_writers",
      senderId: BOB_UID,
      senderName: "Bob",
      senderUsername: "bob",
      participantUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      mentions: ["charlie"],
      text: "Yo @charlie check this hook",
      createdAt: now,
    })
  );

  // Any member can mark self read and pin a message
  await assertSucceeds(
    charlie.collection("conversations").doc("grp_writers").update({
      unreadByUids: [BOB_UID],
      updatedAt: new Date(Date.now() - 3000),
    })
  );
  await assertSucceeds(
    bob.collection("conversations").doc("grp_writers").update({
      pinnedMessageId: "msg1",
      pinnedMessageText: "Yo @charlie check this hook",
      pinnedSenderName: "Bob",
      pinnedByUid: BOB_UID,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Non-admin Bob cannot rename the group
  await assertFails(
    bob.collection("conversations").doc("grp_writers").update({
      groupName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("MentionAlerts, Collab Presence, Collab Bounties, Lyric Vault, and Setlists rules enforce least privilege", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("publicProfiles").doc(BOB_UID).set(validPublicProfile(BOB_UID, "bob", "Bob", now));
    await db.collection("publicProfiles").doc(ALICE_UID).set(validPublicProfile(ALICE_UID, "alice", "Alice", now));
    await db.collection("collabProjects").doc("folder_alice_123_f_live").set({
      ownerId: ALICE_UID,
      scopeType: "folder",
      folderId: "f_live",
      trackId: "",
      trackIds: ["t1"],
      title: "Live Album",
      ownerName: "Alice",
      ownerUsername: "alice",
      memberUids: [ALICE_UID, BOB_UID],
      roleMap: { [BOB_UID]: "writer" },
      bannedUids: [],
      blacklistedUsernames: [],
      createdAt: now,
      updatedAt: now,
    });
  });

  // Mention alerts
  await assertSucceeds(
    alice.collection("mentionAlerts").doc("ma1").set({
      targetUid: BOB_UID,
      senderId: ALICE_UID,
      senderUsername: "alice",
      senderDisplayName: "Alice",
      sourceType: "dm",
      sourceId: "conv_1",
      secondaryId: "",
      contextTitle: "Direct Message",
      previewText: "Hey @bob listen to this",
      read: false,
      createdAt: now,
    })
  );
  // Self-mention fails; Charlie reading Bob's alert fails; Bob marks read succeeds
  await assertFails(
    alice.collection("mentionAlerts").doc("ma_self").set({
      targetUid: ALICE_UID,
      senderId: ALICE_UID,
      senderUsername: "alice",
      senderDisplayName: "Alice",
      sourceType: "dm",
      sourceId: "conv_1",
      secondaryId: "",
      contextTitle: "DM",
      previewText: "@alice",
      read: false,
      createdAt: now,
    })
  );
  await assertFails(charlie.collection("mentionAlerts").doc("ma1").get());
  await assertSucceeds(bob.collection("mentionAlerts").doc("ma1").update({ read: true }));

  // Live session presence
  await assertSucceeds(
    bob.collection("collabProjects").doc("folder_alice_123_f_live").collection("presence").doc(BOB_UID).set({
      collabId: "folder_alice_123_f_live",
      userId: BOB_UID,
      username: "bob",
      displayName: "Bob",
      role: "writer",
      activeScope: "track",
      folderId: "f_live",
      activeTrackId: "t1",
      activeTrackTitle: "Track 1",
      lastActiveMs: Date.now(),
      updatedAt: now,
    })
  );
  // Non-member Charlie cannot write presence
  await assertFails(
    charlie.collection("collabProjects").doc("folder_alice_123_f_live").collection("presence").doc(CHARLIE_UID).set({
      collabId: "folder_alice_123_f_live",
      userId: CHARLIE_UID,
      username: "charlie",
      displayName: "Charlie",
      role: "viewer",
      activeScope: "folder",
      folderId: "f_live",
      activeTrackId: "",
      activeTrackTitle: "",
      lastActiveMs: Date.now(),
      updatedAt: now,
    })
  );

  // Collab Bounties with custom tag
  await assertSucceeds(
    alice.collection("collabBounties").doc("bounty_1").set({
      ownerId: ALICE_UID,
      ownerUsername: "alice",
      ownerDisplayName: "Alice",
      ownerAvatarData: "",
      targetType: "track",
      sourceFolderId: "f_live",
      sourceTrackId: "t1",
      projectTitle: "Track 1",
      customTag: "Need Brass Section & Synth",
      description: "Looking for horn arrangement and bridge vocals.",
      status: "open",
      applicantUids: [],
      applicantCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bob.collection("collabBounties").doc("bounty_1").update({
      applicantUids: [BOB_UID],
      applicantCount: 1,
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    bob.collection("collabBounties").doc("bounty_1").collection("applications").doc(BOB_UID).set({
      bountyId: "bounty_1",
      bountyOwnerId: ALICE_UID,
      applicantUid: BOB_UID,
      applicantUsername: "bob",
      applicantDisplayName: "Bob",
      applicantAvatarData: "",
      note: "I play trumpet and synth!",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Charlie cannot read Bob's application
  await assertFails(
    charlie.collection("collabBounties").doc("bounty_1").collection("applications").doc(BOB_UID).get()
  );
  // Owner Alice marks application as messaged
  await assertSucceeds(
    alice.collection("collabBounties").doc("bounty_1").collection("applications").doc(BOB_UID).update({
      status: "messaged",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Lyric Vault & Live Setlists (owner only)
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("vault").doc("v1").set({
      userId: ALICE_UID,
      trackId: "t1",
      category: "Chorus 2",
      text: "Neon mirrors in the rain",
      note: "Keep falsetto",
      pinned: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("vault").doc("v1").get());

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("setlists").doc("s1").set({
      userId: ALICE_UID,
      name: "Autumn Acoustic Night",
      venue: "Crocodile Lounge",
      eventDate: "2026-10-14",
      notes: "Acoustic guitar tuned half step down",
      sortMode: "custom",
      trackIds: ["t1", "t2"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("setlists").doc("s1").get());
});







