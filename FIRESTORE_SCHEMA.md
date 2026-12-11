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
