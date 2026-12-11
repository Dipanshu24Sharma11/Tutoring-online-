# Integration status

- Firebase Android configuration is present at `TutoringByRKSharmaAndroid/app/google-services.json`.
- Android Gradle plugin includes Google Services and Firebase Auth / Firestore / Storage SDK dependencies.
- Firestore rules and a proposed batch-oriented schema are provided in this repository.
- The existing `index.html` still contains browser-local demo logic and is NOT yet a Firebase-backed production client.
- Google sign-in, Firebase email/password sign-in, pending approval UI, cloud data sync, Supabase attachment storage, live multi-user video, and Play Store release signing still require implementation and end-to-end testing.
- Do not distribute this build as a production app until those items are completed.
