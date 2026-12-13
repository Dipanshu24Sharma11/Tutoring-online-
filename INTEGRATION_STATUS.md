# Integration status

## Current app features
- Firebase Email/Password sign-in and student self-registration with pending approval.
- Admin approval and managed account creation.
- Firestore batch creation, listing, teacher/student multi-batch assignment, and guarded batch deletion.
- Homework instructions, tests, notices, study-material descriptions and Google Classroom links are stored in Firestore.
- Attendance, student text submissions, batch chat messages, room chat messages, and meeting schedules are stored in Firestore.
- Meeting schedules have a 60-minute expiry window.
- Google Classroom is used externally for study-material files and homework attachments. The app stores and opens Classroom URLs; it does not upload files.
- Batch Community is text-only.
- Jitsi provides multi-user live video in the external Jitsi app/browser.

## Firebase setup
1. Publish the repository's `firestore.rules` in Firestore Database → Rules after reviewing them against the live schema.
2. The Android app uses Firebase Authentication and Cloud Firestore only; no file-storage SDK or upload integration is included.
3. The existing remote bucket and its data are not deleted by this repository change. The app no longer references or uses that service.
4. Build and install the latest APK after GitHub Actions succeeds.
5. Test with separate admin, teacher, and student accounts.

## Remaining limitations / follow-up
- Jitsi video opens externally; the app does not embed its own video-conferencing server.
- Recording publication is by external hosted link. There is no automatic cloud recording of all Jitsi participants.
- Google sign-in is not configured; it requires a Google OAuth web client ID and Firebase Console setup.
- Google Classroom links are shared as URLs. Full Google Classroom API/OAuth integration is not implemented.
- Play Store release signing requires a private signing keystore controlled by the app owner. Never place keystore passwords or private keys in the public repository.
- End-to-end Firebase behavior still needs live testing. A successful APK build alone does not prove deployed rules or live account permissions.
- Batch deletion is blocked while teachers or students remain assigned; review historical content before deleting any empty batch.

## Deployment and testing
- Only Firestore Rules are part of this repository's Firebase deployment configuration.
- Verify sign-in, batch creation, assignment, homework/test/notice publication, Classroom link opening, homework text submission, attendance, text chat, and 60-minute meeting expiry with separate admin, teacher, and student accounts.
- Upload study files directly in Google Classroom and share the relevant class/post link in this app.
- Do not treat the app as production-complete until end-to-end role-based and cross-batch security tests pass.

## Master feature audit (2026-12-13)
A detailed acceptance checklist is maintained in [FEATURE_MASTER_REQUIREMENTS.md](FEATURE_MASTER_REQUIREMENTS.md).

### Source-review notes
- The app contains role-aware Home, account/batch management, homework, submissions, tests, notices, materials, meetings, calendar, attendance, progress, classroom, and community-chat screens.
- The meeting creation flow and UI enforce a 60-minute class window; server-time and live Firebase boundary testing are still required.
- The login handler opens the portal only after the Android Firebase bridge returns a successful profile. A compiled APK does not verify this live path.
- Push notifications remain intentionally out of scope; do not add notification or billing-dependent services without separate approval.

### Not yet confirmed
- Forgot Password flow and safe profile editing are not confirmed in the current source audit.
- End-to-end role-based tests, cross-batch isolation tests, and physical-device login tests remain outstanding.
- Calendar aggregation of every dated homework/test/notice item needs validation.

## Release gate
Do not mark the app production-ready until the mandatory Admin/Teacher/Student/security/meeting/lifecycle test matrix in FEATURE_MASTER_REQUIREMENTS.md passes. Preserve existing Firebase data during all fixes.
