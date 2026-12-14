<div align="center">

<img src="app/src/main/res/drawable/seo_studio_icon_1797094175878.jpg" alt="SEO Studio App Icon" width="112" height="112" />

# SEO Studio

**Offline-First Android SEO Writing, AI Article Studio & Multi-Platform Publishing Suite**  
*বাংলা ও ইংরেজি কন্টেন্টের জন্য ১৬-পয়েন্ট ডিটারমিনিস্টিক SEO ইঞ্জিন, AI আর্টিকেল রাইটার ও অ্যাসিস্ট্যান্ট, রিচ টেক্সট এডিটর এবং সরাসরি পাবলিশিং অ্যাপ*

[![Build SEO Studio APK](https://github.com/bloggerparvaj30-del/Seo-studio/actions/workflows/build-apk.yml/badge.svg)](https://github.com/bloggerparvaj30-del/Seo-studio/actions/workflows/build-apk.yml)
[![Latest Release](https://img.shields.io/github/v/release/bloggerparvaj30-del/Seo-studio?label=Download%20APK&color=2ea44f&style=flat)](https://github.com/bloggerparvaj30-del/Seo-studio/releases/latest)
![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9336)-3DDC84?logo=android&logoColor=white)
![Tech](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20%7C%20M3-7F52FF?logo=kotlin&logoColor=white)
![Engine](https://img.shields.io/badge/SEO%20%2B%20AI-16--Point%20Deterministic%20%2B%20Optional%20AI-0A7EA4)

[Download Latest APK](https://github.com/bloggerparvaj30-del/Seo-studio/releases/latest) • [View Build Workflows](https://github.com/bloggerparvaj30-del/Seo-studio/actions) • [Features](#key-features) • [Backend Proxy Setup](#ai-backend-proxy-setup) • [Architecture](#architecture--tech-stack)

</div>

---

## Download & Install APK (অ্যাপ ডাউনলোড করুন)

প্রতিবার কোড পুশ করার সাথে সাথে **GitHub Actions** স্বয়ংক্রিয়ভাবে ইউনিট/রোবোলেকট্রিক টেস্ট এবং Android Lint চালিয়ে নতুন APK তৈরি করে **Releases** পেজে পাবলিশ করে।

1. ডান পাশের **[Releases](https://github.com/bloggerparvaj30-del/Seo-studio/releases/latest)** সেকশনে যান।
2. সর্বশেষ ভার্সনের নিচে **`SEO-Studio-Release.apk`** (অথবা `SEO-Studio-Debug.apk`) ফাইলটিতে ট্যাপ করে সরাসরি ডাউনলোড করুন।
3. ডাউনলোড শেষে আপনার Android (8.0+) ফোনে ইনস্টল করুন।

---

## Key Features

### 1. 16-Point Deterministic SEO Engine (100% Local & Offline)
সম্পূর্ণ অফলাইনে কাজ করা রুল-ভিত্তিক SEO অ্যানালাইজার—কোনো এক্সটার্নাল AI বা API কল ছাড়াই তাৎক্ষণিক এডিটোরিয়াল স্কোর ও অ্যাকশনযোগ্য পরামর্শ দেয়:

| Category | Analyzers Included |
| :--- | :--- |
| **Title & Meta** | Title Length & Power Score, Meta Description Length & CTA, URL Slug Structure, Canonical URL |
| **Keyword Intelligence** | Focus Keyword Presence, Keyword Density (EN & বাংলা স্টেমিং/ম্যাচিং), Strategic Keyword Placement |
| **Content & Readability** | Heading Hierarchy (`H1–H6`), Content Structure & Word Count, Paragraph Balance, Sentence Length, Readability Score |
| **Links & Media** | Internal Links, External Authority Links, Image `alt` Text Coverage, Technical SEO Checklist |

### 2. AI Article Writer & In-Editor Contextual AI Assistant *(Optional & Consent-Gated)*
- **Dedicated AI Writer (`বাংলা` & `English`)**: টপিক, প্রাইমারি/সেকেন্ডারি কীওয়ার্ড, টার্গেট ওয়ার্ড কাউন্ট (`500`–`3000` বা কাস্টম), টোন, রাইটিং স্টাইল এবং অডিয়েন্স অনুযায়ী SEO-অপ্টিমাইজড সম্পূর্ণ আর্টিকেল (H2/H3, তালিকা, FAQ, SEO Title, Meta Description ও Slug) তৈরি করে।
- **Word Count Validation & Refinement Controls**: `Regenerate`, `Expand Article` (ওয়ার্ড কাউন্ট কম হলে অটো-সাজেশন সহ), `Continue Writing` (শেষের কনটেক্সট ধরে রেখে), `Expand/Shorten/Rewrite Section`, `Improve Intro`, `Conclusion`, `FAQ`, `Outline`, `SEO Title` ও `Meta Description`।
- **In-Editor AI Assistant**: এডিটরের ভেতর থেকে সিলেক্টেড টেক্সট বা প্যারাগ্রাফে `Rewrite`, `Improve`, `Expand`, `Shorten`, `Fix Grammar`, `Bengali ↔ English` অনুবাদ, `Professional`, `Simplify`—সবকিছু প্রিভিউ-বিফোর-অ্যাপ্লাই ও স্টেল-সিলেকশন প্রোটেকশন সহ।
- **Multi-Provider Support & Security**:
  - **Built-in Gemini via Firebase AI Logic** (`gemini-4-hydrogen`, `gemini-3.5-flash-lite`, `gemini-3.8-flash`, `gemini-4-argon`) App Check সুরক্ষাসহ।
  - **Custom HTTPS Backend Proxy** (`Gemini` ও `OpenAI` `gpt-4o-mini` / `gpt-4o` / `gpt-4.1`), বাস্তব `text/event-stream` SSE স্ট্রিমিং, Firebase ID Token যাচাই ও `401` টোকেন-রিফ্রেশ রিট্রাই।
  - **Destination-Aware Consent**: প্রোভাইডার বা ব্যাকএন্ড হোস্ট পরিবর্তন করলে আগের সম্মতি স্বয়ংক্রিয়ভাবে রিসেট হয় এবং *Settings* থেকে যেকোনো সময় সম্মতি বাতিল (`Revoke AI Consent`) করা যায়।

### 3. Advanced Manual Rich Text Editor, HTML Source & Live Preview Emulator
- **Rich Text Block Editor**: `H1`–`H3`, `Blockquote`, `Bullet/Numbered Lists` (নেস্টিং ও Enter-স্প্লিটে Inline Span সংরক্ষণ), `Tables`, `Images` (Photo Picker), `Divider`, `Bold`/`Italic`/`Underline`/`Strikethrough`/`Link` ও অ্যালাইনমেন্ট।
- **HTML Source Mode**: ফরম্যাটিং, Find & Replace, ট্যাগ ভ্যালিডেশন এবং ডুয়াল-মোড সিঙ্ক।
- **XSS-Safe Preview & Export**: ডকুমেন্ট ও প্রিভিউতে `javascript:`/`<script>`/ইভেন্ট হ্যান্ডলার স্যানিটাইজেশন এবং Blogger-স্টাইল মোবাইল/ওয়াইড ও পেপার/নাইট এমুলেটর।
- **Auto-Save, Undo/Redo & Revision History**: `Room` ডাটাবেসে `CASCADE` সুরক্ষাসহ অটোমেটিক রিভিশন স্ন্যাপশট।

### 4. Dedicated SEO Tools, Multi-Platform Publishing & Backup
- **SEO Tools**: Keyword Analyzer, Image SEO Analyzer, Technical SEO JSON-LD Schema Engine, Live HTTP Website Auditor (`Jsoup`)।
- **Publishing**: **Blogger API v3** (`OAuth 2.0 PKCE`), **WordPress REST API v2** (Application Passwords), `WorkManager` অফলাইন কিউ, এবং **Android Keystore (AES-256-GCM)** টোকেন এনক্রিপশন।
- **Backup & Sync**: লোকাল JSON/HTML এক্সপোর্ট-ইমপোর্ট + Google Sign-In (`Credential Manager`) ও Cloud Firestore সিঙ্ক।

---

## AI Backend Proxy Setup

OpenAI বা কাস্টম Gemini সার্ভার-সাইড প্রক্সি ব্যবহার করতে [`backend/`](backend/README.md)-এ থাকা TypeScript Cloud Run / Node.js সার্ভিসটি ডিপ্লয় করুন:

- `POST /v1/ai/generate` (SSE `text/event-stream` এবং unary JSON সাপোর্ট করে)
- `GET /health`
- Firebase Auth ID Token যাচাই + ঐচ্ছিক Firebase App Check যাচাই + প্রতি-ব্যবহারকারী রেট লিমিটিং (`429`)

বিস্তারিত কনফিগারেশন, এনভায়রনমেন্ট ভ্যারিয়েবল ও Cloud Run ডিপ্লয়মেন্ট নির্দেশনার জন্য [`backend/README.md`](backend/README.md) দেখুন।

---

## Architecture & Tech Stack

```text
app/src/main/java/com/example/
├── core/        # Room DB (+ Migrations), DataStore Preferences, Keystore AES-256-GCM, Design System
├── data/        # Repositories, AI Remote/SSE DataSource, Blogger API v3, WordPress REST v2, Firestore Sync
├── domain/      # 16 SEO Analyzers, AI Model Catalog/Generator/Assistant, RichTextHtmlConverter, SEO Tools
└── feature/     # Compose Screens & ViewModels (Dashboard, Editor, AI Writer, Tools, Articles, Settings)
backend/         # Deployable TypeScript AI Proxy (Firebase Auth, Rate Limiter, OpenAI & Gemini SSE/JSON)
```

| Layer | Technologies |
| :--- | :--- |
| **UI & Navigation** | Jetpack Compose, Material Design 3 (`Light` / `Dark` / `AMOLED`), Type-Safe Navigation Compose |
| **Architecture & DI** | Clean Architecture + MVVM, Kotlin Coroutines & `StateFlow`, Dagger Hilt, WorkManager |
| **AI & Streaming** | Firebase AI Logic (`Firebase.ai`), Retrofit `@Streaming` SSE (`text/event-stream`), Backend Node/TS Proxy |
| **Local Persistence** | Room (SQLite with Migrations v1→v3), Jetpack DataStore Preferences |
| **Networking & Parsing** | Retrofit 2, OkHttp 4, Moshi, Kotlinx Serialization, Jsoup, Coil |
| **Testing** | JUnit 4, Robolectric (API 36), Compose UI Test, OkHttp `MockWebServer`, Node `node:test` |

---

## Build, Test & GitHub Actions Secrets

```bash
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

রিপোজিটরির **Settings → Secrets and variables → Actions**-এ অপশনাল সিক্রেটসমূহ (`.github/workflows/build-apk.yml`):

| Secret Name | Purpose |
| :--- | :--- |
| `GOOGLE_SERVICES_JSON` | Firebase Google Sign-In, App Check, Firebase AI Logic ও Firestore Sync চালু করতে `google-services.json` |
| `BLOGGER_OAUTH_CLIENT_ID` | Blogger OAuth 2.0 ডিফল্ট Client ID বিল্ডের সময় যুক্ত করতে |
| `DEBUG_KEYSTORE_BASE64` | কাস্টম ডিবাগ কীস্টোর দিয়ে সাইন করতে চাইলে |
| `KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD` | প্লে-স্টোর/প্রোডাকশন `app-release.apk` ও `app-release.aab` বিল্ড করতে চাইলে |

---

<div align="center">

Built with **Kotlin & Jetpack Compose** • **SEO Studio v1.0.0**

</div>
