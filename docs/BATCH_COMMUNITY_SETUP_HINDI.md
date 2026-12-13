# Batch Community — setup (Hindi)

इस ऐप के Batch Community में केवल text messages भेजे और पढ़े जाते हैं।
फोटो, PDF और अन्य file attachments का विकल्प उपलब्ध नहीं है।

## Firebase setup

1. Firebase Console में सही project चुनें।
2. Firestore Database → Rules में repository की root file `firestore.rules` का reviewed content publish करें।
3. Firebase Storage के लिए कोई setup या rules deployment इस ऐप के वर्तमान workflow का हिस्सा नहीं है।
4. GitHub Actions का latest successful APK build install करें।

## इस्तेमाल

- Admin, Teacher और Student अपने approved account से sign in करें।
- User केवल अपने assigned batch की community chat इस्तेमाल करे।
- Chat में text-only messages भेजें।
- Study material, PDFs, images और homework files Google Classroom में upload करें और संबंधित Classroom link ऐप के Study Material section में share करें।

## जरूरी बातें

- Chat messages और batch membership Firestore में रहते हैं।
- Google Classroom links URL के रूप में store/open होते हैं; full Google Classroom API/OAuth integration उपलब्ध नहीं है।
- इस setup के लिए push notifications या paid cloud functions enable न करें।
- अलग Admin, Teacher और Student accounts से live permission तथा cross-batch access test करें।
