# Admin account and batch management

The Android app now creates admin-managed users through Firebase Authentication using a secondary Firebase app instance, preserving the signed-in administrator session. Each new account receives a matching `users/{uid}` Firestore profile. Optional initial batch assignment updates the matching batch membership array.

From the Admin dashboard:

1. Open **Accounts** to create Teacher, Student, or additional Admin accounts. Use an email address as the login ID and a password of at least six characters.
2. Open **Batch Management** to create additional batches and assign teachers or students to multiple batches.
3. Open **Meetings** to schedule a virtual class for a selected batch. The meeting record and its batch notice are stored in Firestore.

Newly created accounts are approved immediately. Students who self-register still follow the separate administrator approval flow.

The public Jitsi meeting link opens outside the app. This does not provide an authenticated private meeting room or automatic cloud recording.