const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { setGlobalOptions } = require("firebase-functions/v2");
const admin = require("firebase-admin");

admin.initializeApp();
setGlobalOptions({ region: "asia-south1", maxInstances: 5 });

exports.notifyBatchChatMembers = onDocumentCreated("batchChats/{messageId}", async (event) => {
  const message = event.data && event.data.data();
  if (!message || !message.batchId || !message.uid) return;
  const db = admin.firestore();
  const batchId = String(message.batchId);
  const recipients = new Set();

  const assigned = await db.collection("users").where("batchIds", "array-contains", batchId).get();
  assigned.forEach((doc) => {
    if (doc.id !== message.uid && doc.get("approved") === true && doc.get("status") === "approved") recipients.add(doc.id);
  });

  const batch = await db.collection("batches").doc(batchId).get();
  const teacherIds = batch.exists && Array.isArray(batch.get("teacherIds")) ? batch.get("teacherIds") : [];
  for (const uid of teacherIds) {
    if (uid !== message.uid) {
      const profile = await db.collection("users").doc(uid).get();
      if (profile.exists && profile.get("approved") === true && profile.get("status") === "approved") recipients.add(uid);
    }
  }

  const tokens = [];
  for (const uid of recipients) {
    const tokenDoc = await db.collection("deviceTokens").doc(uid).get();
    const token = tokenDoc.exists && tokenDoc.get("token");
    if (typeof token === "string" && token.length > 20) tokens.push(token);
  }
  if (!tokens.length) return;

  const attachmentLabel = message.fileType === "application/pdf" ? "shared a PDF" :
    (typeof message.fileType === "string" && message.fileType.startsWith("image/") ? "shared a photo" : "");
  const preview = typeof message.text === "string" ? message.text.trim().slice(0, 110) : "";
  const body = preview || (attachmentLabel ? "A batch member " + attachmentLabel + "." : "You have a new batch message.");
  const title = (message.name || "A batch member") + " · " + (batch.get("name") || "Batch Community");

  for (let i = 0; i < tokens.length; i += 500) {
    const chunk = tokens.slice(i, i + 500);
    const response = await admin.messaging().sendEachForMulticast({
      tokens: chunk,
      notification: { title, body },
      data: { type: "batch_chat", batchId, messageId: event.params.messageId },
      android: { priority: "high", notification: { channelId: "batch_chat", sound: "default" } }
    });
    const invalid = [];
    response.responses.forEach((result, index) => {
      if (!result.success && result.error &&
          ["messaging/registration-token-not-registered", "messaging/invalid-registration-token"].includes(result.error.code)) {
        invalid.push(chunk[index]);
      }
    });
    if (invalid.length) {
      const stale = await db.collection("deviceTokens").where("token", "in", invalid.slice(0, 30)).get();
      const batchWrite = db.batch();
      stale.forEach((doc) => batchWrite.delete(doc.ref));
      await batchWrite.commit();
    }
  }
});
