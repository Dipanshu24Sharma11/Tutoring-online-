# Integration status

## Firebase-backed features in the current implementation
- Firebase Email/Password sign-in and student self-registration with pending approval.
- Admin approval and managed account creation.
- Firestore batch creation, batch listing, teacher/student multi-batch assignment, and guarded batch deletion.
- Homework, tests, notices, study materials, meeting schedules, and externally hosted recording links.
- Attendance is stored in Firestore; staff attendance lists resolve real student names.
- Students submit homework answers to Firestore; staff can review submissions for their batches.
- Password changes reauthenticate with Firebase Authentication.
- Classroom chat messages are stored in Firestore and refreshed for room members.
- Whiteboard snapshots are uploaded to Firebase Storage and the current board URL is stored in Firestore.
- Classroom attachments are uploaded to Firebase Storage with Firestore metadata.
- Jitsi is used for multi-user live video in the external Jitsi app/browser. The in-app room is for shared chat, whiteboard, and files.

## Setup required before classroom collaboration works
1. In Firebase Console, enable **Storage** for the same Firebase project.
2. Publish the repository's `firestore.rules` in Firestore Rules.
3. Publish the repository's `storage.rules` in Firebase Storage Rules.
4. Build and install a fresh APK after the GitHub Actions workflow succeeds.
5. Test with one admin, one assigned teacher, and one student assigned to the same batch.

## Remaining limitations / follow-up
- Homework, test, and study-material attachments are still stored as small base64 payloads in Firestore (the UI limits combined files to about 400 KB). Move these to Firebase Storage before production use.
- The class recording page publishes links to recordings hosted elsewhere. The app does not provide cloud recording of the Jitsi meeting; recording the teacher's local device is not a substitute for recording all participants.
- Google sign-in is not configured; it requires a Google OAuth web client ID and Firebase Console setup.
- Play Store release signing requires a private signing keystore controlled by the app owner. Do not put keystore passwords or private keys in the public repository.
- Progress analytics and the admin dashboard statistics still need a full server-backed calculation and end-to-end verification.
- Batch deletion is deliberately blocked while students or teachers remain assigned; associated historical content must be reviewed before deletion.

## Deployment and testing
- Firestore and Storage rules must both be deployed before classroom chat, whiteboard, and attachment operations can be tested.
- A successful APK build checks compilation and bundled JavaScript syntax, but does not prove Firebase rules, Storage bucket setup, or live multi-user behavior. Test using admin, teacher, and student accounts.
- Do not treat the app as production-complete until the end-to-end tests above pass.
