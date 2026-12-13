# Master Feature Requirements — Tutoring By R.K. Sharma

This document is the acceptance checklist for the Android app. It distinguishes existing code paths from features that still require configuration or end-to-end verification. A successful Android build is not proof that Firebase behavior works.

## Existing app functionality found in the repository
- [x] Firebase Email/Password sign-in and student self-registration (pending approval).
- [x] Managed account creation, role approval, and batch assignment for admin workflows.
- [x] Separate role-aware navigation and dashboards.
- [x] Batch management and multi-batch teacher/student assignment.
- [x] Homework, tests, notices, and study-material instructions/links; file uploads are intentionally handled in Google Classroom, not inside the app.
- [x] Google Classroom-compatible study-material links (external URL publishing/opening; not a full Google Classroom API integration).
- [x] Student homework submissions and staff review.
- [x] Attendance marking and student attendance history/percentage.
- [x] Batch community chat and classroom chat backed by Firestore.
- [x] Meeting scheduling with a 60-minute expiry window and access validation.
- [x] Calendar/timetable view, progress summary, password change, and local backup/export.
- [x] GitHub Actions APK and AAB build workflows.

## Required acceptance criteria

### 1. Authentication and profiles
- [ ] Verify Firebase Email/Password provider is enabled in the intended Firebase project.
- [ ] Verify valid sign-in reaches the correct approved Student/Teacher/Admin dashboard.
- [ ] Show clear, actionable errors for wrong password, unverified/missing profile, pending approval, network failure, and Firestore permission denial.
- [ ] Verify app restart restores a valid Firebase session and logout clears it.
- [ ] Verify registration collects Name, Email, Password, and Mobile Number; new student accounts remain pending until approved.
- [ ] Add/verify Forgot Password flow.
- [ ] Keep role, approval, and batch membership changes admin-controlled; never trust client-selected roles.
- [ ] Add a profile screen with safe editable fields only (name/mobile); never allow self-edit of role, approval, or batch membership.

### 2. Student dashboard
- [ ] Show profile identity, today's classes, upcoming meetings, homework, notices, attendance summary, study-material links, and batch chat.
- [ ] Provide loading, empty, retry, and permission-denied states for every data panel.

### 3. Teacher dashboard
- [ ] Show assigned batches, student lists, attendance tools, class scheduling, homework, notices, and batch chat.
- [ ] Enforce assigned-batch access in both UI and Firestore rules.

### 4. Classes and calendar
- [x] Schedule a class for a batch.
- [x] Enforce a maximum 60-minute meeting window in app/backend access validation.
- [ ] Verify start/end boundary behavior against server time, including early join, exact expiry, timezone, and offline device clock.
- [ ] Show upcoming, active, completed, and expired classes clearly.
- [ ] Calendar should include classes, homework due dates, tests, and notices when those records have dates.

### 5. Attendance
- [x] Staff mark Present/Absent for assigned batches.
- [x] Students see their own history and percentage.
- [ ] Verify monthly totals, batch filters, duplicate updates, and historical migration.
- [ ] Prevent unauthorized staff from marking students outside their assigned batch.

### 6. Batch community chat
- [x] Real-time batch chat with sender and timestamp.
- [ ] Verify membership isolation with two batches and unauthorized accounts.
- [ ] Add pagination/retention limits and report/ moderation controls before broad public use.
- [ ] Verify reconnect and listener cleanup on logout/navigation.

### 7. Homework, materials, notices, and tests
- [x] Publish batch-scoped homework, tests, notices, and study materials.
- [x] Share Google Classroom links for study materials; no Firebase Storage upload integration is included in the app.
- [x] Submit homework and review submissions.
- [ ] Verify due-date display, late submissions, and that Google Classroom links open for the intended batch.
- [ ] Google Classroom support currently means sharing/opening Classroom URLs; a full Classroom API integration needs Google Cloud OAuth and API configuration.

### 8. UI, accessibility, and reliability
- [x] Responsive light-blue/white visual system and role-aware navigation.
- [ ] Verify on small Android screens, large screens, keyboard-only navigation, and slow/offline network.
- [ ] Add consistent confirmation for destructive actions and clear success/error feedback.
- [ ] Verify accessibility labels, contrast, touch target sizes, and text scaling.

### 9. Firebase security and cost
- [ ] Review and deploy Firestore Rules to the correct Firebase project. Firebase Storage Rules are not required by the current app.
- [ ] Test rules using separate Admin, Teacher, Student, cross-batch, and unauthenticated identities.
- [ ] Confirm no secrets, service-account private keys, signing keys, or passwords are committed.
- [ ] Keep optional features within the free-tier constraint; do not add paid-only services without explicit approval.
- [ ] Do not enable push notifications or billing-dependent services unless separately requested.

### 10. Release pipeline
- [x] GitHub Actions workflows exist for APK and AAB.
- [ ] Build from the final feature commit and inspect both workflow logs.
- [ ] Install APK on a physical Android device and complete the end-to-end test matrix below.
- [ ] AAB release signing must use owner-controlled secrets; never commit a keystore.

## Mandatory end-to-end test matrix
1. Admin: sign in, approve a student, create a batch, assign teacher and student.
2. Teacher: sign in, confirm only assigned batch appears, publish homework/notice/material instructions and Classroom links, schedule a class, mark attendance.
3. Student: sign in, confirm correct dashboard and assigned batch, view content, submit homework, view attendance, join batch chat.
4. Security: attempt cross-batch reads/writes and role/approval self-escalation; all must be denied.
5. Meeting: verify join is blocked before start and at/after the 60-minute expiry.
6. Lifecycle: force close/reopen, reconnect network, sign out, and sign in again.
7. Release: install the generated APK and verify the same scenarios on-device.

## Important deployment note
Do not delete Firebase Authentication users, Firestore collections, or existing student/teacher data as part of a code reset. Deploy rule changes only after reviewing them against the live schema. Never claim login is fixed solely because APK/AAB compilation succeeded.
