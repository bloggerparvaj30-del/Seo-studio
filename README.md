<div align="center">

<img src="app/src/main/res/drawable/seo_studio_icon_1797094175878.jpg" alt="SEO Studio App Icon" width="112" height="112" />

# SEO Studio

**Offline-First Android SEO Writing, Auditing & Multi-Platform Publishing Suite**  
*বাংলা ও ইংরেজি কন্টেন্টের জন্য ১৬-স্তরের রুল-ভিত্তিক SEO অ্যানালাইজার, অডিটর এবং সরাসরি পাবলিশিং অ্যাপ*

[![Build SEO Studio APK](https://github.com/bloggerparvaj30-del/Seo-studio/actions/workflows/build-apk.yml/badge.svg)](https://github.com/bloggerparvaj30-del/Seo-studio/actions/workflows/build-apk.yml)
[![Latest Release](https://img.shields.io/github/v/release/bloggerparvaj30-del/Seo-studio?label=Download%20APK&color=2ea44f&style=flat)](https://github.com/bloggerparvaj30-del/Seo-studio/releases/latest)
![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9336)-3DDC84?logo=android&logoColor=white)
![Tech](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20%7C%20M3-7F52FF?logo=kotlin&logoColor=white)
![Engine](https://img.shields.io/badge/SEO%20Engine-100%25%20Deterministic%20%E2%80%A2%20Zero%20AI-0A7EA4)

[Download Latest APK](https://github.com/bloggerparvaj30-del/Seo-studio/releases/latest) • [View Build Workflows](https://github.com/bloggerparvaj30-del/Seo-studio/actions) • [Features](#key-features) • [Architecture](#architecture--tech-stack)

</div>

---

## Download & Install APK (অ্যাপ ডাউনলোড করুন)

প্রতিবার কোড পুশ করার সাথে সাথে **GitHub Actions** স্বয়ংক্রিয়ভাবে ইউনিট/রোবোলেকট্রিক টেস্ট চালিয়ে নতুন APK তৈরি করে **Releases** পেজে পাবলিশ করে।

1. ডান পাশের **[Releases](https://github.com/bloggerparvaj30-del/Seo-studio/releases/latest)** সেকশনে যান।
2. সর্বশেষ ভার্সনের নিচে **`SEO-Studio-Release.apk`** (অথবা `SEO-Studio-Debug.apk`) ফাইলটিতে ট্যাপ করে সরাসরি ডাউনলোড করুন।
3. ডাউনলোড শেষে আপনার Android (8.0+) ফোনে ইনস্টল করুন।

> বিকল্প হিসেবে **[Actions](https://github.com/bloggerparvaj30-del/Seo-studio/actions)** ট্যাবের সর্বশেষ সবুজ রান থেকে **`SEO-Studio-Release-APK`** বা **`SEO-Studio-Debug-APK`** আর্টিফ্যাক্ট (`.zip` আনজিপ করে `.apk`) ডাউনলোড করা যাবে।

---

## Key Features

### 1. 16-Point Deterministic SEO Engine (Zero AI / Offline)
সম্পূর্ণ অফলাইনে কাজ করা রুল-ভিত্তিক SEO অ্যানালাইজার—কোনো এক্সটার্নাল AI বা API খরচ ছাড়াই তাৎক্ষণিক স্কোর ও অ্যাকশনযোগ্য পরামর্শ দেয়:

| Category | Analyzers Included |
| :--- | :--- |
| **Title & Meta** | Title Length & Power Score, Meta Description Length & CTA, URL Slug Structure, Canonical URL |
| **Keyword Intelligence** | Focus Keyword Presence, Keyword Density (EN & বাংলা স্টেমিং/ম্যাচিং), Strategic Keyword Placement |
| **Content & Readability** | Heading Hierarchy (`H1–H6`), Content Structure & Word Count, Paragraph Balance, Sentence Length, Readability Score |
| **Links & Media** | Internal Links, External Authority Links, Image `alt` Text Coverage, Technical SEO Checklist |

### 2. Dual-Mode Article Studio & Revision History
- **Rich Text & HTML Source Editor**: লাইভ প্রিভিউ, ফরম্যাটিং টুলবার এবং অটো-সেভ (কনফিগারযোগ্য ২–৩০ সেকেন্ড ইন্টারভ্যাল)।
- **Version History**: প্রতিটি সেভে অটোমেটিক রিভিশন স্ন্যাপশট (`Room` ডাটাবেসে `CASCADE` সুরক্ষা সহ)।
- **Bilingual UI & Analysis**: সম্পূর্ণ **English** ও **বাংলা** ইউজার ইন্টারফেস এবং বাংলা স্ক্রিপ্ট-সচেতন ওয়ার্ড/রিডেবিলিটি হিসাব।

### 3. Dedicated SEO Tools Suite
- **Keyword Analyzer**: টার্গেট কীওয়ার্ড ডেনসিটি, প্লেসমেন্ট ও পজিশন অ্যানালাইসিস।
- **Image SEO Analyzer**: ইমেজের `alt` অ্যাট্রিবিউট, ডাইমেনশন এবং অপ্টিমাইজেশন চেক।
- **Technical SEO Engine**: স্কিমা/মেটা ট্যাগ, ক্যানোনিকাল এবং ক্রলিং রেডিনেস যাচাই।
- **Live Website Auditor**: `Jsoup` ব্যবহার করে যেকোনো লাইভ ওয়েবপেজ স্ক্র্যাপ ও রিয়েল-টাইম অন-পেজ অডিট।

### 4. Multi-Platform CMS Publishing
- **Blogger API v3**: নিরাপদ **OAuth 2.0 (PKCE)** ও কাস্টম ক্লায়েন্ট আইডি সাপোর্ট সহ সরাসরি ড্রাফট ও পাবলিশিং।
- **WordPress REST API v2**: অ্যাপ পাসওয়ার্ড সহ একাধিক সাইট কানেকশন, ক্যাটাগরি/ট্যাগ ও SEO মেটা আপডেট।
- **Offline Queue (`WorkManager`)**: ইন্টারনেট না থাকলে পোস্ট কিউ হয়ে থাকে এবং অনলাইনে এলেই স্বয়ংক্রিয়ভাবে পাবলিশ হয়।
- **Hardware-Backed Security**: সব টোকেন ও পাসওয়ার্ড **Android Keystore (AES-256-GCM)** দিয়ে এনক্রিপ্টেড।

### 5. Backup, Export & Optional Cloud Sync
- **Local JSON & HTML Backup**: যেকোনো সময় সম্পূর্ণ আর্টিকেল, রিপোর্ট ও রিভিশন JSON বা স্ট্যান্ডঅ্যালোন HTML ফাইলে এক্সপোর্ট/ইমপোর্ট।
- **Cloud Firestore Sync** *(ঐচ্ছিক)*: Google Sign-In (`Credential Manager`) এর মাধ্যমে একাধিক ডিভাইসে আর্টিকেল সিঙ্ক ও রিস্টোর।

---

## Architecture & Tech Stack

```text
app/src/main/java/com/example/
├── core/        # Room DB, DataStore Preferences, Keystore AES-256-GCM, Design System (M3)
├── data/        # Repositories, Blogger API v3, WordPress REST v2, Cloud Firestore Sync
├── domain/      # 16 SEO Analyzers, Technical/Image SEO Engines, Publishing Use Cases
└── feature/     # Jetpack Compose Screens & ViewModels (Home, Editor, Tools, Articles, Settings)
```

| Layer | Technologies |
| :--- | :--- |
| **UI & Navigation** | Jetpack Compose, Material Design 3 (`Light` / `Dark` / `AMOLED`), Type-Safe Navigation Compose |
| **Architecture & DI** | Clean Architecture + MVVM, Kotlin Coroutines & `StateFlow`, Dagger Hilt, WorkManager |
| **Local Persistence** | Room (SQLite with Migrations), Jetpack DataStore Preferences |
| **Networking & Parsing** | Retrofit 2, OkHttp 4, Moshi, Kotlinx Serialization, Jsoup, Coil |
| **Cloud & Auth (Optional)** | Firebase Authentication (Credential Manager Google Sign-In), Cloud Firestore |
| **Testing** | JUnit 4, Robolectric (API 36), Compose UI Test, OkHttp MockWebServer |

---

## Automated GitHub Builds & Optional Secrets

বিল্ড ও অটো-রিলিজ ওয়ার্কফ্লো [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)-এ কনফিগার করা আছে। কোনো সিক্রেট ছাড়াই প্রতিটি পুশে অফলাইন-রেডি `SEO-Studio-Debug.apk` তৈরি ও রিলিজ হয়।

অতিরিক্ত ফিচার সক্রিয় করতে রিপোজিটরির **Settings → Secrets and variables → Actions**-এ নিচের অপশনাল সিক্রেটগুলো যোগ করতে পারেন:

| Secret Name | Purpose |
| :--- | :--- |
| `GOOGLE_SERVICES_JSON` | GitHub-এ তৈরি APK-তে Firebase Google Sign-In ও Cloud Firestore Sync চালু করতে `google-services.json`-এর সম্পূর্ণ JSON |
| `BLOGGER_OAUTH_CLIENT_ID` | Blogger OAuth 2.0 ডিফল্ট Client ID বিল্ডের সময় যুক্ত করতে (অ্যাপের *Settings → Blogger Accounts* থেকেও দেওয়া যায়) |
| `DEBUG_KEYSTORE_BASE64` | কাস্টম ডিবাগ কীস্টোর দিয়ে সাইন করতে চাইলে (না দিলে CI অটোমেটিক `keytool` দিয়ে তৈরি করে নেয়) |
| `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` | প্লে-স্টোর/প্রোডাকশন `app-release.apk` ও `app-release.aab` বিল্ড করতে চাইলে |

---

<div align="center">

Built with **Kotlin & Jetpack Compose** • **SEO Studio v1.0.0**

</div>
