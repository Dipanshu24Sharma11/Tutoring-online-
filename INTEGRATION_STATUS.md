# Integration status

## Firebase-backed features implemented in the current code
- Firebase Email/Password sign-in and student self-registration with pending approval.
- Admin approval and managed account creation.
- Firestore batch creation, listing, teacher/student multi-batch assignment, and guarded batch deletion.
- Homework, tests, notices, study materials, meeting schedules, and recording-link publication.
- Homework, test, and study-material attachments upload to Firebase Storage; Firestore stores their metadata and download URLs.
- Attendance is stored in Firestore; admin and assigned teachers can load student names for their batch.
- Students submit homework answers to Firestore; staff can review submissions for their batches.
- Password changes reauthenticate with Firebase Authentication.
- Classroom chat messages are stored in Firestore and refreshed for room members.
- Whiteboard snapshots and classroom attachments upload to Firebase Storage.
- Dashboard admin counts and batch progress are calculated from Firebase records.
- Jitsi provides multi-user live video in the external Jitsi app/browser. The in-app classroom provides shared chat, whiteboard, and files.

## Firebase setup required
1. In Firebase Console, enable **Storage** for the same Firebase project (if not already enabled).
2. Publish the repository's `firestore.rules` in Firestore Rules.
3. Publish the repository's `storage.rules` in Firebase Storage Rules.
4. Build and install a fresh APK after the latest GitHub Actions workflow succeeds.
5. Test with one admin, one teacher assigned to a batch, and one student assigned to that batch.

## Remaining limitations / follow-up
- Jitsi video opens externally; the app does not embed its own video-conferencing server.
- Recording publication is by external hosted link. There is no automatic cloud recording of all Jitsi participants.
- Google sign-in is not configured; it requires a Google OAuth web client ID and Firebase Console setup.
- Play Store release signing requires a private signing keystore controlled by the app owner. Never place keystore passwords or private keys in the public repository.
- End-to-end Firebase behavior still needs live testing after deploying both rules files and enabling Storage. A successful APK build alone does not prove deployed rules or bucket configuration.
- Batch deletion is blocked while teachers or students remain assigned; review historical content before deleting any empty batch.

## Deployment and testing
- Firestore and Storage rules must both be deployed before testing classroom chat, whiteboard, and file uploads.
- Verify sign-in, batch creation, assignment, homework publication and submission, attendance, class chat, whiteboard sync, and attachments with separate admin, teacher, and student accounts.
- Do not treat the app as production-complete until these end-to-end tests pass.


## Master feature audit (2026-12-13)
A detailed acceptance checklist is maintained in [FEATURE_MASTER_REQUIREMENTS.md](FEATURE_MASTER_REQUIREMENTS.md).

### Additional verified from source review
- The web app already contains role-aware Home, account/batch management, homework, submissions, tests, notices, materials, meetings, calendar, attendance, progress, classroom, and community-chat screens.
- The meeting creation flow and UI enforce a 60-minute class window; this still requires server-time and live Firebase boundary testing.
- The app shares Google Classroom URLs as external study-material links. It is not currently a full Google Classroom API/OAuth integration.
- The login handler calls the Android Firebase bridge and opens the portal only after the bridge returns a successful profile. A compiled APK does not verify this live path.

### Not yet confirmed / follow-up work
- Forgot Password flow and safe profile editing are not confirmed in the current source audit.
- End-to-end role-based tests, cross-batch isolation tests, Storage Rules tests, and physical-device login tests remain outstanding.
- Calendar aggregation of every dated homework/test/notice item needs validation.
- Push notifications remain intentionally out of scope; do not add notification or billing-dependent services without separate approval.

### Release gate
Do not mark the app production-ready until the mandatory Admin/Teacher/Student/security/meeting/lifecycle test matrix in FEATURE_MASTER_REQUIREMENTS.md passes. Preserve existing Firebase data during all fixes.
