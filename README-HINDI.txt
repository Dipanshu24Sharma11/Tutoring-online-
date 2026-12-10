Tutoring by R.K. Sharma - Android WebView project

यह Android Studio/AndroidIDE में APK बनाने के लिए project source है।
इसमें आपकी standalone HTML वेबसाइट app के अंदर शामिल है।

जरूरी:
- यह ZIP तैयार APK नहीं है। इस environment में Android SDK/Gradle build tools उपलब्ध नहीं हैं, इसलिए compiled APK बनाना संभव नहीं हुआ।
- Android Studio या AndroidIDE में इस folder को project के रूप में खोलें और Gradle sync/build करें।
- Build > Build APK(s) से APK बनेगी।
- ऐप का डेटा उसी फोन में WebView local storage में रहेगा; दूसरे फोन से sync नहीं होगा।
- यह wrapper वास्तविक multi-user video meeting, cloud recording या live chat/whiteboard sync नहीं जोड़ता।
- कैमरा/माइक permissions मांगी जा सकती हैं; file:// origin पर कुछ browser APIs WebView में सीमित हो सकती हैं।

Demo login:
Admin ID: ADMIN001
Password: admin123
