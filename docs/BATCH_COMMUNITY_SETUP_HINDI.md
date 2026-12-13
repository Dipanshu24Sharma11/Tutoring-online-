# Batch Community — setup (Hindi)

Batch Community text-only hai. Messages aur online presence Cloud Firestore mein store hote hain. Chat mein photo, PDF ya doosre file attachments upload nahi hote.

## Firebase setup
1. Firebase project `tutoring-by-r-k-sharma` select karein.
2. Firestore Database → Rules mein repository ki root file `firestore.rules` deploy karein.
3. App mein Firebase Authentication aur Cloud Firestore use hote hain.
4. GitHub Actions ka latest successful APK build install karein.

## Chat test
- Approved student aur teacher accounts se sign in karein.
- Dono ko ek hi assigned batch mein rakhkar text message bhejein.
- Alag batch ke account se isolation verify karein.
- Network reconnect aur logout/login ke baad message loading test karein.

## Important
- Chat mein file attachment feature nahi hai.
- Study material aur homework files Google Classroom mein upload karein aur app mein relevant Classroom link share karein.
- Push notifications aur billing-dependent backend services is setup ka hissa nahi hain.
