# Aviator Analyzer Pro v0.2

## বৈশিষ্ট্য
- অ্যাপের নিজস্ব WebView browser
- কেবল HTTPS navigation
- পেজ লোডের পর এবং পেজ খোলা থাকা অবস্থায় Performance Resource Timing API দিয়ে স্বয়ংক্রিয় Resource URL সংগ্রহ
- JS/JSON/API-সদৃশ Resource URL-এর সারাংশ

## গুরুত্বপূর্ণ সীমাবদ্ধতা
- Resource Timing URL/metadata দেয়; সব Resource body বা source code দেয় না।
- Cross-origin/CORS, authentication, encryption এবং server-side source সীমাবদ্ধ।
- এটি অন্য অ্যাপ/Chrome-এর private cache পড়তে পারে না।
- এটি ভবিষ্যৎ Crash Point বলে না; কোনো গোপন বা নিশ্চিত signal তৈরি করে না।
- কোনো ওয়েবসাইটে পাসওয়ার্ড, OTP, পেমেন্ট বা ব্যক্তিগত তথ্য দেবেন না।
- কেবল আইনসম্মত ও অনুমোদিত সাইট ব্যবহার করুন।

## Build
Android Studio-তে project খুলে `./gradlew assembleDebug` চালান।

Debug APK তৈরি হবে `app/build/outputs/apk/debug/app-debug.apk`-এ। GitHub Actions-এর
`Android APK Build` workflow-ও APK-টি downloadable artifact হিসেবে প্রকাশ করে।
