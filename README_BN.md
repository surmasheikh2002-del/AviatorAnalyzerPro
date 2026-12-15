# Aviator Analyzer Pro

## লাইভ পর্যবেক্ষণ
- অ্যাপের ভেতরের HTTPS WebView-তে খোলা গেমের দৃশ্যমান পেজ প্রতি সেকেন্ডে পর্যবেক্ষণ করে।
- পেজে প্রকাশ্যে দৃশ্যমান multiplier, game state এবং সাম্প্রতিক round result শনাক্ত করার চেষ্টা করে।
- পর্দায় সংক্ষিপ্ত status দেখায়: `LIVE ANALYZING`, `LOW RISK ESTIMATE`, `POSSIBLE HIGH MULTIPLIER`, `WAIT`, `INSUFFICIENT DATA` অথবা `SCREEN NOT DETECTED`।
- ২০টি শনাক্ত করা completed round না হওয়া পর্যন্ত sample-ভিত্তিক signal দেখায় না। signal-এর সাথে সাম্প্রতিক ফলের ≥2x ঐতিহাসিক হার দেখানো হয়।
- কোনো random signal বা নিশ্চিত prediction তৈরি করা হয় না। Crash game-এর ফল স্বাধীন ও অনিশ্চিত হতে পারে; ঐতিহাসিক হার পরের round-এর সম্ভাবনা নির্ভরযোগ্যভাবে বলে না।

## সীমাবদ্ধতা
- পর্যবেক্ষণ কেবল অ্যাপের WebView-তে চলে; অন্য অ্যাপ বা Chrome-এর screen capture করা হয় না।
- কেবল rendered, দৃশ্যমান পেজের তথ্য ব্যবহৃত হয়। Canvas, inaccessible বা লুকানো game data শনাক্ত নাও হতে পারে। এমন হলে অ্যাপ `SCREEN NOT DETECTED` দেখায়।
- গেম পেজে প্রবেশাধিকার না থাকলে বা তথ্য পড়া না গেলে কোনো result অনুমান করা হয় না।
- কেবল অনুমোদিত HTTPS গেম পেজ ব্যবহার করুন। ব্যক্তিগত বা পেমেন্ট তথ্য দেবেন না।

## Build
Android Studio-তে project খুলে `./gradlew assembleDebug` চালান। APK তৈরি হবে
`app/build/outputs/apk/debug/app-debug.apk`-এ। `Android APK Build` GitHub Actions workflow
push অথবা manual dispatch-এ APK artifact তৈরি করে।
