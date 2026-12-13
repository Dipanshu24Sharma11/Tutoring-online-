# Master Feature Requirements — Tutoring By R.K. Sharma

This is the acceptance checklist for the Android app. A successful Android build is not proof of live Firebase behavior.

## Existing app functionality
- [x] Firebase Email/Password sign-in and student self-registration (pending approval).
- [x] Managed account creation, role approval, and batch assignment for admin workflows.
- [x] Role-aware navigation and dashboards.
- [x] Batch management and multi-batch teacher/student assignment.
- [x] Homework, tests, notices, and study-material instructions/links; files are managed externally in Google Classroom.
- [x] Google Classroom link publishing/opening (not a full Classroom API integration).
- [x] Student homework submissions and staff review.
- [x] Attendance marking and student attendance history/percentage.
- [x] Batch community chat and classroom chat backed by Firestore; batch chat is text-only.
- [x] Meeting scheduling with a 60-minute expiry window and access validation.
- [x] Calendar/timetable view, progress summary, password change, and local backup/export.
- [x] GitHub Actions APK and AAB build workflows.

## Required acceptance criteria
### Authentication and profiles
- [ ] Verify Firebase Email/Password provider is enabled in the intended Firebase project.
- [ ] Verify valid sign-in reaches the correct approved Student/Teacher/Admin dashboard.
- [ ] Show clear errors for wrong password, missing profile, pending approval, network failure, and Firestore permission denial.
- [ ] Verify session restore and logout.
- [ ] Verify registration collects Name, Email, Password, and Mobile Number; new students remain pending until approved.
- [ ] Add/verify Forgot Password flow.
- [ ] Keep role, approval, and batch membership admin-controlled.

### Student and teacher dashboards
- [ ] Verify correct role-specific content and assigned-batch access.
- [ ] Provide loading, empty, retry, and permission-denied states for data panels.
- [ ] Enforce assigned-batch access in both UI and Firestore rules.

### Classes, calendar, and attendance
- [x] Schedule classes with a 60-minute expiry window.
- [ ] Verify meeting time boundaries and timezone behavior.
- [ ] Verify calendar aggregation of dated homework, tests, notices, and meetings.
- [ ] Verify attendance totals, filters, duplicate updates, and historical data.
- [ ] Prevent staff from marking students outside assigned batches.

### Batch community chat
- [x] Real-time text-only batch chat with sender and timestamp.
- [ ] Verify membership isolation between batches.
- [ ] Verify reconnect and listener cleanup on logout/navigation.
- [ ] Add pagination/retention limits and moderation controls before broad public use.

### Homework, materials, notices, and tests
- [x] Publish batch-scoped homework, tests, notices, and study materials.
- [x] Share Google Classroom links for study materials.
- [x] Submit homework and review submissions.
- [ ] Verify due-date display and Classroom links for the intended batch.
- [ ] Full Classroom API integration would require separate Google OAuth/API configuration.

### UI, security, cost, and release
- [ ] Verify accessibility and responsive layouts on physical devices.
- [ ] Review and deploy Firestore Rules to the correct Firebase project.
- [ ] Test Admin, Teacher, Student, cross-batch, and unauthenticated access.
- [ ] Keep optional features within free-tier constraints; do not add paid-only services without approval.
- [ ] Build APK/AAB from the final feature commit and inspect workflow logs.
- [ ] Complete physical-device end-to-end tests.
- [ ] Use owner-controlled secrets for release signing; never commit a keystore.

## Important deployment note
Do not delete Firebase Authentication users, Firestore collections, or existing student/teacher data as part of a code reset. Deploy rule changes only after reviewing them against the live schema. Never claim login is fixed solely because APK/AAB compilation succeeded.
