# আমার শহর সৈয়দপুর (Amar Shohor Saidpur)

সৈয়দপুর শহরের সেবা অ্যাপ — খবর, ট্রেনের সময়, বাস, হাসপাতাল, জরুরি নম্বর,
নামাজের সময়, আবহাওয়া, বাজার দর, রক্তদাতা, স্কুল-কলেজ, চাকরির খবর,
হোটেল-রেস্টুরেন্ট, অভিযোগ, অনুষ্ঠান, শহরের ছবি, বাসা ভাড়া ও মিস্ত্রি সার্ভিস —
মোট ১৭টি ফিচার, প্রতিটা আলাদা স্ক্রিনে।

A city services Android app for Saidpur, Nilphamari, Bangladesh with 17
features, each on its own screen. No user login. Works offline with cached
data; announcements and entries sync from the admin app via Firebase
Realtime Database (REST, no SDK).

## Apps

- **User app** (`user-app/`) — আমার শহর সৈয়দপুর v2.7 (versionCode 9),
  package `com.naimbhai.saidpur`, minSdk 26 (Android 8+).
  Default in-app logo: logo #11 (golden station arch gate). The logo can be
  changed anytime from the admin app and updates live in the open user app
  (polls `logo_updated` every ~15s while foregrounded).
- **Admin app** (`admin-app/`) — সৈয়দপুর অ্যাডমিন v1.4 (versionCode 5),
  package `com.naimbhai.saidpuradmin`. Password-gated. Announcements,
  feature hide/show/reorder/rename, entries, complaints, market prices,
  WhatsApp number, backup, **statistics** (total/online/today users, page
  visitors, downloads), and **logo change** (20 preset logos or gallery
  image; saved as `logo_b64` + `logo_updated` in Firebase).

## Download page

`index.html` is the public download page (visitor + download counters
via Firebase `/stats`; APK served from Firebase `/apk_b64`).

## Build

Single-file Java `MainActivity` per app, manual build with aapt2 + javac +
d8 + apksigner (see `build.sh` in each folder). Image resources (launcher
icons, banner, preset logos) are not included in this source snapshot.

Note: `DEFAULT_ADMIN_HASH` in the admin source is replaced with a
placeholder in this public snapshot — set your own SHA-256 hash before
building.

**Created by: Naim Bhai**
