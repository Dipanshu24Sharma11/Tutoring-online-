# Firebase Storage aur Rules setup (Hindi)

Classroom chat, whiteboard, homework/test/material attachments ko Firebase se chalane ke liye ye setup ek baar karein.

## 1. Firebase Storage enable karein
1. Firebase Console kholen aur wahi project select karein jiska `google-services.json` Android app mein laga hai.
2. Left menu mein **Build → Storage** kholen.
3. **Get started** dabayein.
4. Production mode select karein.
5. Location choose karte waqt Firestore ke region ke saath consistent region (is project ke setup mein `asia-south1`) select karein, agar Firebase Console allow kare.

## 2. Firestore rules publish karein
1. **Build → Firestore Database → Rules** kholen.
2. Repository ki root file `firestore.rules` ka poora content paste karein.
3. **Publish** dabayein.

## 3. Storage rules publish karein
1. **Build → Storage → Rules** kholen.
2. Repository ki root file `storage.rules` ka poora content paste karein.
3. **Publish** dabayein.

## 4. Naya APK install karein
GitHub repository → **Actions** → sabse latest successful **Build Android APK** run → Artifacts → `Tutoring-By-RK-Sharma-APK` download karein. ZIP extract karke APK install karein.

## 5. Test order
1. Admin se sign in karein.
2. Ek batch banayein.
3. Ek teacher aur ek student account banayein; dono ko usi batch mein assign karein.
4. Teacher se homework/test/material post karein aur chhoti PDF/image attachment upload karein.
5. Attendance mark karein.
6. Meeting schedule karein; in-app room mein chat, whiteboard aur attachment test karein. Live video Jitsi external app/browser mein khulega.
7. Student se sign in karke homework, files, notices, meeting link aur submissions verify karein.

## Important
- Firebase rules publish aur Storage enable kiye bina Storage upload fail ho sakta hai, chahe APK build successful ho.
- Debug APK test ke liye hai; Play Store release ke liye app owner ka private signing keystore alag se chahiye.
- Jitsi meeting ki cloud recording app automatically nahi banati. Recording link ko separately hosted recording se publish karna hota hai.
