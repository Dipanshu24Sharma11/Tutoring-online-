# Integration status

## Current app features
- Firebase Email/Password sign-in and student self-registration with pending approval.
- Admin approval and managed account creation.
- Firestore batch management, assignments, homework instructions, tests, notices, study-material descriptions and Classroom links.
- Attendance, student text submissions, batch chat messages, room chat messages, and meeting schedules are stored in Firestore.
- Meeting schedules have a 60-minute expiry window.
- Study-material files, PDFs, images, and homework attachments are uploaded directly in Google Classroom. The app stores and opens the relevant Classroom URL.
- Jitsi provides multi-user live video in the external Jitsi app/browser.

## Firebase setup
1. Publish the repository's `firestore.rules` in Firestore Database → Rules.
2. The Android app uses Firebase Authentication and Cloud Firestore only. No Firebase file-storage SDK, upload code, or deployment rules are part of the app.
3. Existing files in any previously used bucket are not deleted by this repository change.
4. Build and install the latest APK after GitHub Actions succeeds.
5. Test with separate admin, teacher, and student accounts.

## Remaining limitations
- Jitsi video opens externally; the app does not embed its own video-conferencing server.
- Google sign-in is not configured; it requires a Google OAuth web client ID and Firebase Console setup.
- Google Classroom links are shared as URLs. Full Google Classroom API/OAuth integration is not implemented.
- End-to-end Firebase behavior still needs live testing. A successful APK build alone does not prove deployed rules or live account permissions.
- Batch deletion is blocked while teachers or students remain assigned.

## Deployment and testing
- Only Firestore Rules are part of this app's Firebase deployment configuration.
- Verify sign-in, batch creation, assignment, homework/test/notice publication, Classroom link opening, homework text submission, attendance, text chat, and 60-minute meeting expiry with separate admin, teacher, and student accounts.
- Upload study files directly in Google Classroom and share the relevant Classroom link in this app.
- Do not treat the app as production-complete until end-to-end role-based and cross-batch security tests pass.

## Release gate
Do not mark the app production-ready until the Admin/Teacher/Student/security/meeting/lifecycle test matrix passes. Preserve existing Firebase data during all fixes.
