# Google Classroom aur Firebase setup (Hindi)

Is app mein study material ki PDFs, images aur homework attachments **Google Classroom** mein manage honge. App Firebase Storage par files upload nahi karti.

## 1. Google Classroom setup
1. Google Classroom mein har batch ke liye alag class banayein.
2. Students aur teachers ko sahi Classroom mein add karein.
3. Study material, PDFs, images aur homework attachments Classroom mein upload karein.
4. App ke Study Material section mein us Classroom ya relevant post ka shareable link paste karein.
5. Homework section mein instructions, due date aur batch select karke publish karein. Agar zaroori ho to Classroom assignment ka link instructions mein likhein.

## 2. Firebase setup
1. Firebase Console mein sahi project select karein.
2. Firestore Database → Rules mein repository ki root file `firestore.rules` ka content deploy karein.
3. Is app ke liye Firebase Storage Rules deploy karne ki zaroorat nahi hai. Storage SDK aur in-app file-upload code remove kar diye gaye hain.
4. GitHub Actions ka latest successful APK build install karein.

## 3. Meeting workflow
1. App mein batch, meeting title aur date/time select karke meeting schedule karein.
2. Meeting 60 minutes ke liye valid hoti hai.
3. Students apne assigned batch ki meeting join karte hain. Live video Jitsi mein open hota hai.

## Important
- Google Classroom links app mein URLs ke roop mein store hote hain; full Google Classroom API/OAuth integration nahi hai.
- Firebase Storage bucket ko delete nahi kiya gaya. Purani stored files ya bucket data is change se delete nahi honge.
- App mein ab homework, tests, materials, batch chat ya meeting room ke liye file upload option nahi hai.
- Firebase Authentication, Firestore aur Jitsi features ka real-device end-to-end test zaroor karein.
