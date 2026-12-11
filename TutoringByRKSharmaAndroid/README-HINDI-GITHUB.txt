GITHUB SE APK BANANE KE STEPS (ANDROID PHONE)

1. GitHub app ya Chrome me github.com kholen aur login karein.
2. New repository banayein. Naam: TutoringByRKSharma
   Public ya Private aapki choice hai. Create repository dabayein.
3. Is ZIP ko phone me extract karein.
4. Repository page par Add file > Upload files chunen.
5. ZIP extract karne ke baad TutoringByRKSharmaAndroid folder KE ANDAR ki saari files/folders upload karein.
   Dhyan: app, .github, build.gradle, settings.gradle, gradle.properties sab repository ke root me hone chahiye.
6. Commit changes dabayein aur branch ka naam main rakhein.
7. Repository me Actions tab kholen.
8. Build Android APK workflow chunen. Agar workflow pehli baar dikhne me der ho to page refresh karein.
9. Run workflow > Run workflow dabayein.
10. Build complete hone par green tick wale run ko kholen.
11. Neeche Artifacts me TutoringByRKSharma-debug-apk.zip download karein.
12. ZIP extract karein. app-debug.apk milegi. Use tap karke install karein.

NOTES:
- Ye debug APK hai; apne phone par test/install karne ke liye hai.
- Ye workflow online GitHub runner par build karta hai. GitHub Actions usage limits/availability account plan par depend kar sakti hai.
- APK banne se localStorage data devices ke beech sync nahi hota. Multi-user live meetings ke liye backend/meeting server alag chahiye.
- Agar build fail ho, Actions run ka error screenshot/text share karein; password/token kabhi share na karein.
