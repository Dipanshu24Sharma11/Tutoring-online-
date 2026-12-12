# Batch Community — Firebase deployment (Hindi)

इस अपडेट में Batch Community के लिए ये backend हिस्से जोड़े गए हैं:
- Firestore में batch-scoped messages, online presence और device tokens.
- Firebase Storage में JPG, PNG, WEBP और PDF attachment upload (अधिकतम 10 MB).
- Cloud Function जो उसी batch के approved students/teachers को FCM push notification भेजती है.
- Android FCM notification service.

## एक बार deploy करें

Repository root में Firebase CLI से login करके:

```bash
npm --prefix functions install
firebase deploy --only firestore:rules,storage,functions
```

Firebase project `tutoring-by-r-k-sharma` चुना होना चाहिए. Cloud Functions deploy करने के लिए Firebase project पर billing-enabled Blaze plan और Cloud Functions/Cloud Build APIs चालू होना जरूरी हो सकता है.

## जरूरी बातें
- Android APK को नए Firebase Messaging dependency के साथ rebuild करें.
- Users को नए APK में sign-in करना होगा ताकि उनका FCM token सुरक्षित रूप से `deviceTokens` में register हो.
- Android notification permission/notification settings device पर enabled होनी चाहिए.
- Storage और Firestore rules को deploy किए बिना attachments/presence काम नहीं करेंगे.
- Functions deploy किए बिना server-side push notifications नहीं आएँगी.
- Presence को heartbeat से refresh किया जाता है; force-stop या network loss के बाद online indicator अधिकतम लगभग 2 मिनट में stale हो जाता है.
- Attachments केवल approved batch members के लिए हैं; file limit 10 MB है.
