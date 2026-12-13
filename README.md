<div align="center">

<img src="assets/banner/lalasi-banner.png" alt="LALASI" width="100%">

# LALASI

**Your Music. Your Atmosphere. Your LALASI.**

Pemutar musik Android yang cantik, mulus, dan terasa hidup.

![Versi](https://img.shields.io/badge/versi-3.0.5-7C8CFF?style=for-the-badge)
![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)

[**Unduh**](../../releases/latest) · [**Fitur**](#-fitur) · [**Build**](#-build)

</div>

---

## ✨ Fitur

- 🎧 **Pemutar lengkap**: pemutaran latar belakang, antrean, library, playlist, dan pencarian.
- 🎤 **Lirik sinkron** dengan tiga gaya player: **LALASI iOS**, **Poster**, dan **Lyrics Coding**.
- 🫧 **Liquid Glass**: antarmuka kaca translusen dengan warna yang mengikuti sampul album.
- 🏝️ **Dynamic Island** musik, navigasi elastis, dan widget layar utama.
- 🔥 **Streak** harian dan **Recap** tahunan.
- 🖼️ **Poster Studio**: buat poster dari foto, stiker, teks, dan kartu pemutar.
- 💬 **Obrolan** pribadi dan grup untuk membagikan dan mendengarkan lagu bersama, plus **LALASI CHAT**: obrolan global untuk semua pengguna.
- 🔄 **Pembaruan dalam aplikasi**: pop-up muncul saat ada versi baru, tinggal unduh dan pasang.

## 📥 Unduh

Ambil APK terbaru di **[Releases](../../releases/latest)** dan pasang di atas versi lama (tanpa uninstall). Berikutnya aplikasi memberi tahu sendiri lewat pop-up saat ada pembaruan.

Butuh Android 7.0 (API 24) ke atas. Efek melar penuh butuh Android 13+.

## 🔨 Build

```bash
git clone https://github.com/tirtaargi-crypto/LALASI.git
cd LALASI && chmod +x gradlew
./gradlew :app:assembleArm64GmsRelease
```

JDK 21 dan Android SDK 36. GitHub Actions membangun APK dan menerbitkannya ke Releases setiap push ke `main`; naikkan `versionName` dan `versionCode` di `app/build.gradle.kts` untuk rilis baru.

## 🛠️ Teknologi

Kotlin · Jetpack Compose · AGSL · Media3 · Room · Hilt · DataStore · Ktor · Coil

## 👤 Developer

**danrey** · [Instagram](https://www.instagram.com/devreyw_/) · [TikTok](https://www.tiktok.com/@danhanzyr)

## 📄 Lisensi

GNU GPL v3, lihat [`LICENSE`](LICENSE) dan [`NOTICE`](NOTICE). LALASI memakai modul pihak ketiga dan pustaka open source yang atribusinya tetap berlaku. Layanan musik, lirik, dan media dari pihak ketiga dioperasikan secara independen; pengguna bertanggung jawab mematuhi ketentuannya.

<div align="center"><sub>Dibuat dengan ♥ oleh danrey</sub></div>
