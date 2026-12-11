# Integration status

## Firebase-backed features in the current implementation
- Firebase Email/Password sign-in and student self-registration with pending approval.
- Admin approval and managed account creation.
- Firestore batch creation, batch listing, teacher/student multi-batch assignment.
- Homework, tests, notices, study materials, recordings (as external links), and meeting schedules.
- Attendance records are now written to the Firestore `attendance` collection.
- Students can submit homework answers to Firestore `submissions`; students query their own submissions and staff query submissions for their batches.
- Change Password now reauthenticates against Firebase Authentication and updates the actual account password.
- Firestore rules restrict submission access to the student who submitted, assigned teacher, or admin.

## Still incomplete / requires follow-up
- Batch deletion still needs a Firestore-backed delete flow and safe handling of assigned users/content.
- Classroom chat, whiteboard synchronization, and room attachments are still local/demo features.
- Attendance currently identifies students by their IDs in the attendance picker; a privacy-safe student-name lookup is still needed.
- Attachment files on homework/tests/materials are currently embedded in Firestore payloads with a small size limit; production use should move them to Firebase Storage.
- Live multi-user video is not implemented in the custom room UI. Meetings launch Jitsi externally; public Jitsi does not automatically provide cloud recording.
- Recording publication is a link to externally hosted recordings, not an in-app recording service.
- Google sign-in and Play Store release signing remain unimplemented.

## Deployment and testing
- After pulling the latest repository changes, build and install a fresh APK.
- Deploy the repository's updated `firestore.rules` in Firebase Console before testing submissions.
- Test with an admin, a teacher assigned to a batch, and a student assigned to the same batch.
- This project must not be treated as production-complete until the remaining items above are implemented and end-to-end tested.
