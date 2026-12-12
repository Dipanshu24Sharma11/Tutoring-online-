const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { setGlobalOptions } = require("firebase-functions/v2");
const admin = require("firebase-admin");

admin.initializeApp();
setGlobalOptions({ region: "asia-south1", maxInstances: 5 });

function clean(value, fallback) {
  const text = typeof value === "string" ? value.trim() : "";
  return (text || fallback).slice(0, 180);
}

function notificationContent(kind, item) {
  if (kind === "meeting") {
    const when = clean(item.when, "সময় बाद");
    return {
      title: "नई क्लास शेड्यूल हुई",
      body: clean(item.title, "आपकी बैच मीटिंग") + " · " + when
    };
  }
  if (kind === "homework") {
    const due = clean(item.dueDate || item.deadline, "");
    return {
      title: "नया होमवर्क असाइन हुआ",
      body: clean(item.title, "आपके बैच के लिए नया होमवर्क") + (due ? " · जमा करने की तारीख: " + due : "")
    };
  }
  return {
    title: "नया नोटिस आया है",
    body: clean(item.title || item.text, "आपके बैच के लिए नया नोटिस")
  };
}

async function sendBatchNotification(kind, event) {
  const item = event.data && event.data.data();
  if (!item || !item.batchId) return;
  // Meeting creation also writes an in-app notice for the timetable. Do not
  // send a second push for that mirrored notice.
  if (kind === "notice" && item.sourceType === "meeting") return;

  const db = admin.firestore();
  const batchId = String(item.batchId);
  const batchDoc = await db.collection("batches").doc(batchId).get();
  if (!batchDoc.exists) return;

  const candidateIds = new Set();
  for (const uid of (batchDoc.get("studentIds") || [])) candidateIds.add(uid);
  for (const uid of (batchDoc.get("teacherIds") || [])) candidateIds.add(uid);

  const assigned = await db.collection("users")
    .where("batchIds", "array-contains", batchId).get();
  assigned.forEach((doc) => candidateIds.add(doc.id));

  const senderId = item.createdBy || item.teacherId || item.creatorUid || item.uid || "";
  const tokens = [];
  const tokenOwners = [];
  for (const uid of candidateIds) {
    if (!uid || uid === senderId) continue;
    const [profile, tokenDoc] = await Promise.all([
      db.collection("users").doc(uid).get(),
      db.collection("deviceTokens").doc(uid).get()
    ]);
    if (!profile.exists || profile.get("approved") !== true || profile.get("status") !== "approved") continue;
    if (!["student", "teacher"].includes(profile.get("role"))) continue;
    const token = tokenDoc.exists && tokenDoc.get("token");
    if (typeof token === "string" && token.length > 20) {
      tokens.push(token);
      tokenOwners.push(uid);
    }
  }
  if (!tokens.length) return;

  const content = notificationContent(kind, item);
  for (let i = 0; i < tokens.length; i += 500) {
    const chunk = tokens.slice(i, i + 500);
    const owners = tokenOwners.slice(i, i + 500);
    const response = await admin.messaging().sendEachForMulticast({
      tokens: chunk,
      notification: content,
      data: {
        type: "learning_update",
        eventType: kind,
        batchId,
        itemId: event.params.itemId
      },
      android: {
        priority: "high",
        notification: { channelId: "batch_chat", sound: "default" }
      }
    });
    const staleOwners = [];
    response.responses.forEach((result, index) => {
      if (!result.success && result.error &&
          ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"].includes(result.error.code)) {
        staleOwners.push(owners[index]);
      }
    });
    if (staleOwners.length) {
      const writes = db.batch();
      [...new Set(staleOwners)].forEach((uid) => writes.delete(db.collection("deviceTokens").doc(uid)));
      await writes.commit();
    }
  }
}

exports.notifyBatchChatMembers = onDocumentCreated("batchChats/{messageId}", async (event) => {
  const message = event.data && event.data.data();
  if (!message || !message.batchId || !message.uid) return;
  const db = admin.firestore();
  const batchId = String(message.batchId);
  const recipients = new Set();

  const assigned = await db.collection("users").where("batchIds", "array-contains", batchId).get();
  assigned.forEach((doc) => {
    if (doc.id !== message.uid && doc.get("approved") === true && doc.get("status") === "approved" &&
        ["student", "teacher"].includes(doc.get("role"))) recipients.add(doc.id);
  });

  const batch = await db.collection("batches").doc(batchId).get();
  const teacherIds = batch.exists && Array.isArray(batch.get("teacherIds")) ? batch.get("teacherIds") : [];
  for (const uid of teacherIds) {
    if (uid !== message.uid) {
      const profile = await db.collection("users").doc(uid).get();
      if (profile.exists && profile.get("approved") === true && profile.get("status") === "approved" &&
          profile.get("role") === "teacher") recipients.add(uid);
    }
  }

  const tokens = [];
  const tokenOwners = [];
  for (const uid of recipients) {
    const tokenDoc = await db.collection("deviceTokens").doc(uid).get();
    const token = tokenDoc.exists && tokenDoc.get("token");
    if (typeof token === "string" && token.length > 20) {
      tokens.push(token);
      tokenOwners.push(uid);
    }
  }
  if (!tokens.length) return;

  const attachmentLabel = message.fileType === "application/pdf" ? "shared a PDF" :
    (typeof message.fileType === "string" && message.fileType.startsWith("image/") ? "shared a photo" : "");
  const preview = typeof message.text === "string" ? message.text.trim().slice(0, 110) : "";
  const body = preview || (attachmentLabel ? "A batch member " + attachmentLabel + "." : "You have a new batch message.");
  const title = (message.name || "A batch member") + " · " + (batch.get("name") || "Batch Community");

  for (let i = 0; i < tokens.length; i += 500) {
    const chunk = tokens.slice(i, i + 500);
    const owners = tokenOwners.slice(i, i + 500);
    const response = await admin.messaging().sendEachForMulticast({
      tokens: chunk,
      notification: { title, body },
      data: { type: "batch_chat", batchId, messageId: event.params.messageId },
      android: { priority: "high", notification: { channelId: "batch_chat", sound: "default" } }
    });
    const staleOwners = [];
    response.responses.forEach((result, index) => {
      if (!result.success && result.error &&
          ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"].includes(result.error.code)) {
        staleOwners.push(owners[index]);
      }
    });
    if (staleOwners.length) {
      const writes = db.batch();
      [...new Set(staleOwners)].forEach((uid) => writes.delete(db.collection("deviceTokens").doc(uid)));
      await writes.commit();
    }
  }
});

exports.notifyMeetingScheduled = onDocumentCreated("meetings/{itemId}", (event) => sendBatchNotification("meeting", event));
exports.notifyHomeworkAssigned = onDocumentCreated("assignments/{itemId}", (event) => sendBatchNotification("homework", event));
exports.notifyNoticePublished = onDocumentCreated("notices/{itemId}", (event) => sendBatchNotification("notice", event));
