# Changelog

## 3.0.5 - Pembaruan dari dalam aplikasi
- "Periksa pembaruan" dan pop-up update di Home aktif: membaca Releases repo tirtaargi-crypto/LALASI, unduh dan pasang APK dari aplikasi. Workflow GitHub Actions membuat Release `v<versionName>` otomatis.

## 3.0.1 - 3.0.4 - Akun, obrolan
- Ganti akun: opsi "Keluar ke Welcome" (data akun tetap tersimpan), akun Google tersimpan langsung pulih dari Welcome, login chat disimpan terenkripsi per akun dan masuk otomatis saat berpindah akun.
- Obrolan: tombol play pada pesan lagu yang dibagikan menyala mengikuti pemutar (play / jeda / lanjut).
- Fitur Guitar Chord Player sempat dibuat (3.0.2 - 3.0.3) lalu dihapus di 3.0.4 atas permintaan.

## 2.4.17
- Animated Art di LALASI iOS (pengaturan di Tampilan > Pemain), antrean LALASI iOS berfungsi, navbar lebih ringkas dan simetris.


## LALASI 2.4.10 — Gaya player "LALASI iOS" dan equalizer di samping judul
- Gaya player baru "LALASI iOS" (`LalasiIosPlayerStyle.kt`), kini default: sampul penuh di atas yang memudar, judul + equalizer, tombol suka dan •••, bilah progres dengan waktu dan lencana format, transport, volume, baris lirik / output / antrean. Instalasi yang masih Flagship dipindah sekali. Tanpa mode landscape: selalu tegak, menu "Rotate" disembunyikan.
- `TitleEqualizer` (`TitleEqualizer.kt`): batang equalizer di samping judul di LALASI iOS dan Flagship, saklar di Customise > Player.

## LALASI 2.4.8 — Pemutar iOS 26: lirik satu baris, menu tidak terpotong
- Kartu "Pemutar iOS 26" di Bagikan lagu: lirik di bawah sampul tampil satu baris, katanya menyala satu per satu, memudar sebelum baris berikutnya; sampul selalu persegi dengan garis tepi tipis; waktu kiri dan kanan selalu tampil.
- Tombol "Ubah latar" pindah ke dalam bingkai gambar; panel Foto Poster Studio membungkus tombolnya dan punya ruang di bawah.

## LALASI 1.0.8 — Liquid Glass widget collection and minimal loading
- Added 10 home-screen widgets (compact, square, wide, expanded, large, live lyrics, compact lyrics, wide lyrics, minimal, artwork) with per-widget picker previews.
- Added Shuffle/Repeat widget actions, a synchronized Live Lyrics widget, shared artwork darkening/vignette.
- Rebuilt the loading animation (logo + "LALASI menulis" only) and unified the splash colour.

## LALASI 1.0.0 — Remaining redesign continuation
- Applied the shared Liquid Glass surface treatment to Settings category/recommended cards and Library tab tracks/chips.
- Corrected Settings official logo rendering to preserve its original aspect ratio using `ContentScale.Fit`.
- Preserved the existing Home, Search, Collection, Profile, Now Playing, Lyrics, Ambient, and Settings feature implementations.
- Retained the previously applied Home painter-resource crash fix.
-
