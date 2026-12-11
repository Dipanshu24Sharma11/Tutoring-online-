# Firestore schema — Tutoring by R.K. Sharma

## Important
The app currently has legacy browser-local demo data in `index.html`. These rules do not magically migrate that data or connect every screen to Firestore. Deploy only after the app's data layer has been migrated and tested.

## Collections

### users/{uid}
Fields:
- name: string
- email: string
- role: `admin` | `teacher` | `student`
- approved: boolean
- status: `pending` | `approved` | `rejected`
- batchIds: string[] (one teacher may have many batch IDs; students normally have one or more)
- createdAt: timestamp

The first admin profile was created manually in Firebase Console. For the rules below, it must have both `approved: true` and `status: "approved"`. Existing profile should be checked before deploying.

### batches/{batchId}
Fields:
- name, course: string
- teacherIds: string[] (supports multiple teachers per batch)
- studentIds: string[]

### Batch-scoped collections
`assignments`, `tests`, `notices`, `materials`, `classes`, `meetings`, `recordings`, `attendance`, `submissions`.

Every document must include `batchId: string`. Submission documents must also include `studentId: uid`.

## Multi-batch teacher model
A teacher's `users/{uid}.batchIds` is a list. Each corresponding `batches/{batchId}.teacherIds` must contain the same UID. Admin is the only role allowed to edit either assignment list.

## Approval flow
New authenticated users create only a pending student profile (role=student, approved=false, status=pending, batchIds=[]). Admin approval/role assignment must be done by a trusted admin workflow. Never let a client update its own role, approved flag, status, or batch membership.

## Deploy caution
The initial admin document created in the console must have `role=admin`, `approved=true`, and `status=approved`. If `status` is missing, the rules intentionally deny access until the admin document is corrected.


## Attendance privacy model (updated)
- Staff session records: `attendance/{batchId_date}/students/{studentUid}` with `batchId`, `date`, `studentId`, `status`, `markedBy`, and `updatedAt`.
- Student history mirror: `users/{studentUid}/attendance/{batchId_date}` with the same attendance fields. Students can read only their own user-scoped history; only Admin or the assigned Teacher can create, update, or delete these records.
- Admin and the assigned Teacher can read and mark attendance for their batch. A Teacher must also appear in the batch's `teacherIds`, and the student must appear in `studentIds`.
- Legacy daily documents at `attendance/{batchId_date}` remain staff-readable only. They are not automatically migrated into per-student history; migrate old records before expecting students to see historical entries that predate this change.
