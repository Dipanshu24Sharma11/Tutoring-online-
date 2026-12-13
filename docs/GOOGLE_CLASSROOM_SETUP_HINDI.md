# Google Classroom aur Firebase setup (Hindi)

Study material ki PDFs, images aur homework attachments Google Classroom mein manage honge. App mein file upload ya attachment feature nahi hai.

## 1. Google Classroom setup
1. Google Classroom mein har batch ke liye alag class banayein.
2. Students aur teachers ko sahi Classroom mein add karein.
3. Study material, PDFs, images aur homework attachments seedhe Classroom mein upload karein.
4. App ke Study Material section mein us Classroom ya relevant post ka shareable link paste karein.
5. Homework section mein instructions, due date aur batch select karke publish karein. Zaroorat ho to Classroom assignment ka link instructions mein dein.
6. Students app mein diye gaye Classroom link ko kholkar files dekhenge.

## 2. Firebase setup
1. Firebase Console mein sahi project select karein.
2. Firestore Database → Rules mein repository ki root file `firestore.rules` ka content deploy karein.
3. Android app mein Firebase Authentication aur Cloud Firestore use hote hain. File uploads app ke andar nahi hote.
4. GitHub Actions ka latest successful APK build install karein.

## 3. Meeting workflow
1. App mein batch, meeting title aur date/time select karke meeting schedule karein.
2. Meeting 60 minutes ke liye valid hoti hai.
3. Students apne assigned batch ki meeting join karte hain. Live video Jitsi mein open hota hai.

## Important
- Google Classroom links app mein URLs ke roop mein store hote hain; full Google Classroom API/OAuth integration nahi hai.
- Purane cloud buckets ya unmein rakhi files ko is code update se delete nahi kiya jayega.
- Homework, tests, materials, batch chat ya meeting room ke liye in-app file attachment option nahi hai.
- Firebase Authentication, Firestore aur Jitsi features ka real-device end-to-end test zaroor karein.
