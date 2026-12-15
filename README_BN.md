# Aviator Analyzer Pro v0.3

## বৈশিষ্ট্য
- অ্যাপের নিজস্ব WebView browser
- কেবল HTTPS navigation
- পেজ লোডের পর এবং পেজ খোলা থাকা অবস্থায় Performance Resource Timing API দিয়ে স্বয়ংক্রিয় Resource URL সংগ্রহ
- JS/JSON/API-সদৃশ Resource URL-এর সারাংশ
- প্রতি ৪ সেকেন্ডে দৃশ্যমান পেজ টেক্সটে ফলাফলের তালিকা পর্যবেক্ষণ
- শনাক্ত করা crash multiplier ফলাফল ডিভাইসে সংরক্ষণ
- শেষ ১০, ২০, ৫০ ও ১০০টি সংরক্ষিত ফলাফলের পরিসংখ্যান, low/high বণ্টন, streak ও গড়ের প্রবণতা
- OBSERVE, WAIT, LOW RISK OBSERVATION, HIGH RISK এবং INSUFFICIENT DATA-এর বর্ণনামূলক signal
- sample size, sample adequacy এবং live monitoring / DATA UNAVAILABLE অবস্থা

## গুরুত্বপূর্ণ সীমাবদ্ধতা
- Resource Timing URL/metadata দেয়; সব Resource body বা source code দেয় না।
- ফলাফল পর্যবেক্ষণ শুধু পেজে দৃশ্যমান rendered text থেকে হয়; সাইটের অনুমতি-সীমা অতিক্রম, authentication bypass, hidden API বা সুরক্ষিত payload পড়া হয় না।
- ক্যানভাসে আঁকা, লুকানো বা সাইট দ্বারা সীমাবদ্ধ ফলাফল সংগ্রহ করা সম্ভব নাও হতে পারে; এমন ক্ষেত্রে অ্যাপ DATA UNAVAILABLE দেখায় এবং অনুপস্থিত ফলাফল অনুমান করে না।
- Cross-origin/CORS, authentication, encryption এবং server-side source সীমাবদ্ধ।
- এটি অন্য অ্যাপ/Chrome-এর private cache পড়তে পারে না।
- signal ও পরিসংখ্যান অতীতের নমুনার বর্ণনা মাত্র; এগুলো পরের round অনুমান করে না, betting recommendation নয় এবং কোনো নিশ্চয়তা দেয় না। Sample adequacy ভবিষ্যদ্বাণীর confidence নয়।
- কোনো ওয়েবসাইটে পাসওয়ার্ড, OTP, পেমেন্ট বা ব্যক্তিগত তথ্য দেবেন না।
- কেবল আইনসম্মত ও অনুমোদিত সাইট ব্যবহার করুন।

## Build
Android Studio-তে project খুলে `./gradlew assembleDebug` চালান।

Debug APK তৈরি হবে `app/build/outputs/apk/debug/app-debug.apk`-এ। GitHub Actions-এর
`Android APK Build` workflow-ও APK-টি downloadable artifact হিসেবে প্রকাশ করে।
