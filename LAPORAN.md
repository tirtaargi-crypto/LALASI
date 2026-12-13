# Laporan terbaru - LALASI 6.1.8

## Catatan untuk AI agent (baca dulu sebelum mengubah apa pun)

Baca `RELEASE_NOTES.md` (isi popup "Yang baru"), `CHANGELOG.md` dan laporan ini lebih dulu. Banyak hal di bawah sudah diputuskan dan dikerjakan; jangan dibuat ulang, dibalik, atau diganti total.

1. **Playlist / force close baris terakhir: sudah selesai.** Sistem antrean playlist di `MusicService.kt` sama persis dengan 6.1.5 (tanpa `keepPlaylistTogether`, `playlistIds`, `setShuffleOrderSafely`). Jangan menambahkan lagi penyusunan ulang "playlist sampai habis". Satu-satunya tambahan di `MusicService` sejak 6.1.5 adalah tiga override foreground service (poin 5).
2. **Versi sekarang 6.1.8 (versionCode 618).** Jangan menaikkan versi kecuali pemilik meminta.
3. **Poster Studio:** depth subjek foto (`PosterRender.drawBgPop`) sudah utuh satu objek dengan bayangan yang makin blur mengikuti Kedalaman. ML Kit tetap `segmentation-selfie` (`PosterStudioSegmentation.kt`), jangan diganti subject-segmentation dan jangan menimpa seluruh kode LALASI dengan kode Rift; Rift hanya referensi.
4. **Popup update:** daftar "Yang baru" dibaca dari `RELEASE_NOTES.md`, format `- **Judul**: isi.` per baris. Perbarui file itu setiap ada perubahan yang terlihat pengguna, bukan membuat ulang popup.
5. **Foreground service: sudah diperbaiki di 6.1.8.** `MusicService` meng-override `startForegroundService` dan `startForeground` (dua versi) dengan `try/catch` untuk `ForegroundServiceStartNotAllowedException`. Jangan dihapus. `IllegalArgumentException` tanpa pesan di log tidak bisa dipetakan karena R8 tanpa `mapping.txt`; minta `mapping.txt` build yang sama bila muncul lagi.
6. Lingkungan agent tidak punya Kotlin/Gradle: semua perubahan **belum dikompilasi**. Jangan menyatakan "sudah dites".

| Area | Perubahan |
|---|---|
| Force close | **Sudah diselesaikan dengan mengembalikan sistem playlist `MusicService` ke 6.1.5** (fitur `keepPlaylistTogether()` dicopot). Jangan dibuat ulang. Detail di bagian "Catatan untuk AI agent". |
| Story Recap | Semua slide selain pembuka kini seragam dengan pembuka: rata bawah, judul gradien yang sama, baris Top 5 tanpa kotak (garis tipis tumbuh). Slide pembuka tidak diubah. |
| Latar Recap | `StoryBackdrop`: aurora + dinding sampul redup, terpisah dari slide, terus bergerak dan berpindah warna antar slide. |
| Backsound | Lagu nomor 1 disiapkan sejak story dibuka, jadi bunyi langsung (fade-in 0,45 detik). Artis nomor 1 kini punya backsound dari lagunya yang paling sering diputar. |
| Miniplayer | Sudut kaca disamakan dengan potongan sheet (kapsul penuh), sehingga rim highlight tidak terpotong. |
| Versi | 6.1.8 (versionCode 618) |

Status: **belum dikompilasi dan belum diuji di perangkat**.


| Area | Perubahan |
|---|---|
| Recap | Pintu story baru di halaman Statistik (sampul lagu teratas, kipas sampul, nama bulan besar). Slide pembuka: dinding sampul miring bergerak, nama bulan huruf demi huruf. |
| Playlist | ~~`keepPlaylistTogether()`~~ **dicopot** (penyebab force close baris terakhir). Playlist memakai sistem 6.1.5 apa adanya. |
| Streak | Api digambar (`FlameArt.kt`), warna berubah per tingkat. Popup 3, 10, 30, 60, 100-1000 dibuat ulang. Tonggak 60 ditambahkan. |

Status: **belum dikompilasi**.

## LALASI 6.1.5

## Recap: tanpa miniplayer, tampilan baru, genre, backsound lagu nomor 1 (6.1.5, versionCode 615)
| Area | Perubahan |
|---|---|
| Miniplayer | Tidak muncul di halaman Recap: rute `stats*`, `recap*` (termasuk `recap_story/...`). Kedua pemanggil `BottomSheetPlayer` dilewati dan padding bawah tidak lagi menambah tinggi miniplayer di sana. Di halaman lain tidak berubah. |
| Tampilan story | Dibuat ulang di `RecapStoryScreen.kt`: aurora dari warna sampul, angka hitung naik, bar tumbuh, baris Top 5 dengan bar, cincin berputar di artis nomor 1, header LALASI + penghitung slide. Urutan: Intro, Waktu, Genre, Lagu nomor 1, Top 5 lagu, Artis nomor 1, Top 5 artis, Ritme, Penutup. |
| Genre | Slide donat + daftar (5 teratas + Lainnya) dari `RecapGenres.shares`; label genre di lagu dan artis nomor 1 dari `RecapGenres.genreOf`. Dicari lewat nama artis saja; story menunggu maks. ±3,5 detik. Tanpa jawaban: slide genre dilewati. |
| Backsound | Lagu nomor 1 diputar di pemutar kecil sendiri (`RecapSnippetPlayer`, antrean utama tidak disentuh) mulai dari refrain: `RecapHooks` membaca lirik bertanda waktu, memilih baris yang paling sering dinyanyikan, mundur ke awal refrain, dan menampilkannya di slide. Tanpa lirik bertanda waktu: diputar dari awal. Tahan layar = jeda suara. |
| Acak playlist | `MusicService`: lagu yang belum pernah diputar tetap ikut diacak saat acak dinyalakan di tengah playlist (`playedInQueue` menggantikan anggapan "semua di atas lagu sekarang sudah diputar"); `ShufflePlaylistFirstKey` bawaan jadi aktif, sehingga lagu di luar playlist (tambahan dan Autoplay) selalu setelah seluruh playlist. Perlu dicoba: mulai playlist dari lagu di tengah, nyalakan acak, pastikan semua lagu playlist keluar sebelum lagu luar. |
| Versi | 6.1.4 → 6.1.5 (versionCode 615). |
Status: **belum dikompilasi dan belum dijalankan di lingkungan penyusun**; kirim log bila ada error. Yang perlu dicoba di HP: slide lagu nomor 1 (suara mulai di refrain, berhenti saat pindah slide, antrean utama lanjut setelah ditutup), lagu tanpa lirik, dan akun tanpa jaringan (genre dilewati).

## Sebelumnya: LALASI 6.1.3

## Bagikan lagu: warna pemutar dan durasi video sampul (6.1.3, versionCode 613)
- Video sampul tidak lagi dibatasi 10 detik: diputar sepanjang rentang lirik (rentang bagian lagu yang dibagikan). Bila videonya lebih pendek dari rentang itu, videonya diulang dari awal; bila lebih panjang, dipotong di akhir rentang.
- Warna pemutar diukur dari video referensi dan diterapkan: kaca datar abu-gelap netral (tanpa kilau atas dan tanpa garis tepi terang), judul putih penuh, artis/nama/waktu ±42%, tombol kontrol ±88%, ikon AirPlay ±40%, bar ±40% di atas jalur ±14%, ikon speaker volume ±18%.
- Opacity dan blur tetap berfungsi: slider opacity mengatur kekuatan tint kaca, slider blur mengatur blur latar di belakang kartu. Warna kaca bawaan kini bagian dari pilihan warna kartu (abu-gelap pertama bertanda terpilih).
- Belum diuji build/perangkat di lingkungan ini.


## Sebelumnya: LALASI 6.1.2

## Bagikan lagu: sampul terpisah dari latar (6.1.2, versionCode 612)
- Lirik kembali ke bawah sampul seperti semula (subtitle di atas sampul dibatalkan). Subtitle hanya ada di dalam video sampul bila video itu memang membawanya.
- Sampul pemutar kini punya sumber sendiri, tidak lagi mengikuti latar: Asli (sampul lagu), Sampul animasi, Video musik (bila ditemukan), Video galeri, dan Foto galeri. Latar statis boleh punya sampul video, dan sebaliknya. Menu "Sampul pemutar" ada di bagian Gaya pemutar dan di pengaturan kartu.
- Video/foto galeri terakhir diingat selama editor terbuka: ketuk chip untuk memakainya lagi, ketuk lagi untuk mengganti.
- Ekspor: video sampul dimasukkan ke lubang di kartu sendiri-sendiri; latar bisa berupa gambar (digambar Compose, lubang dipotong menembus semuanya) atau video. Berbagi dengan sampul video otomatis diekspor sebagai video.
- Dari 6.1.1 tetap: ukuran kartu, sudut, ikon AirPlay, baris waktu satu baris, kontrol dan volume mengikuti video referensi. Saklar "Video jadi sampul" (6.1.1) diganti menu sumber sampul ini.
- Belum diuji build/perangkat di lingkungan ini: perlu dicoba langsung di ponsel (ekspor video dengan sampul video + latar statis dan latar video, dan foto dari galeri).


## Sebelumnya: LALASI 6.1.1

## Bagikan lagu: kartu pemutar gaya video referensi (6.1.1, versionCode 611)
- Kartu pemutar (gaya iOS 26) di Bagikan lagu: ukuran kartu ±320 satuan, sudut kartu 36 (sebelumnya 40), sampul persegi dengan sudut kecil (7), jarak tepi 20. Isi diurutkan seperti kartu media sistem: sampul, nama aplikasi (italic kecil), judul, artis (lebih redup), satu baris waktu berlalu - bar - sisa waktu, kontrol, lalu bar volume tanpa knob.
- Ikon AirPlay baru (dua cincin terbuka di bawah + segitiga) di ujung kanan baris kontrol; rewind/pause/forward dikecilkan dan dirapatkan di tengah.
- Lirik pindah dari bawah sampul menjadi subtitle di kaki sampul (rata tengah, italic, bayangan lembut, dasar gelap tipis); animasi kata demi kata tetap ada.
- Sampul bisa video: bila latar berupa video, video yang sama diputar di dalam sampul (pratinjau langsung). Saklar baru "Video jadi sampul" di editor (muncul hanya saat latar video). Ekspor video: kartu menyisakan lubang bersudut di sampul, video dimasukkan ke lubang itu oleh exporter (urutan lapisan: latar, video sampul, kartu), dan blur kaca kartu tidak mengenai area sampul.
- Belum diuji build/perangkat di lingkungan ini: perlu dicoba ekspor video langsung di ponsel (posisi video sampul di hasil ekspor dan kehalusan pemutaran dua pemutar sekaligus).


## Sebelumnya: LALASI 6.1.0

## Tema Terang "Pure White" (6.1.0, versionCode 610)
Hanya palet warna yang berubah. Liquid Glass, blur, transparansi, refleksi, animasi, tata letak, navbar, mini player, full player, Dynamic Island, widget, launcher, notifikasi, lock screen, artwork, ikon, ukuran, spacing, dan tipografi tidak disentuh.
| Area | Perubahan |
|---|---|
| Tema | `AppThemeStyle` kini `IOS, DARK, LIGHT`. **Terang** muncul di Pengaturan > Tema (kartu dengan pratinjau mini) dan berlaku langsung lewat `ThemeTransition` yang sudah ada, tanpa buka ulang aplikasi. Nilai tersimpan yang tak dikenal tetap jatuh ke Gelap. |
| Palet | `LalasiPalette.light` = (tema == Terang). Skema Material: latar dan permukaan **putih bersih**, teks **hitam**, aksen **abu-abu lembut** (primary 6E6E73, wadah EAEAEC/F2F2F4, garis D8D8DC; acuan Metro: jendela dan kartu putih, tinta 202124, abu DDDDDD/D8D8D8). Kontras teks abu >= 4,5:1 di atas putih. |
| Helper | `LalasiInk` = hitam, `LalasiBlack` = putih, `LalasiMuted`/`LalasiSubtle` abu netral, `lalasiAdapt` membalik abu gelap jadi putih/abu terang tanpa rona biru; `LalasiTokens` (latar, permukaan, perak, redup) ikut. Komponen kaca yang sudah punya cabang terang (navbar, mini player, switch, kaca beku) otomatis memakai palet ini. |
| Sistem | Ikon bilah status/navigasi gelap di Terang, splash dan layar muat putih berlogo hitam (`LaunchTheme`, `lalasi_launch_background_light`), editor widget putih. Tipografi tetap bawaan LALASI (bobot ringan hanya untuk iOS). |
| Dibiarkan | Teks putih di atas sampul/foto (carousel, halaman detail imersif, avatar berwarna, Dynamic Island) tetap putih karena latarnya gelap oleh desain. |
Status: **belum dikompilasi dan belum dijalankan di lingkungan penyusun**; kontras tiap halaman perlu dicek langsung di HP. Kirim log atau tangkapan layar bila ada bagian yang terbaca buruk.

## Lirik: loading dan sumber (6.0.0)
| Area | Perubahan |
|---|---|
| Loading | Gaya LALASI iOS menampilkan tiga titik beranimasi (`LyricsLoadingDots`, sama dengan halaman lirik player lain; kini punya parameter `color`) saat lirik dicari, bukan teks "Memuat lirik...". "Lirik tidak tersedia" hanya muncul setelah pencarian selesai. |
| Sumber lirik | Menu panah melayang di gaya LALASI iOS punya baris **"Sumber lirik"** (`StyleActions.onLyricsSource`, `StyleMenu(showLyricsSource = true)`), membuka `LyricsProviderSheet` yang sama dengan player lain: tiap sumber diperiksa, ketuk sumber yang punya lirik untuk mengganti. Gaya lain tidak berubah. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Terjemahan dan lirik lengkap (6.0.0)
| Area | Perubahan |
|---|---|
| Terjemahan | Bahasa tujuan bawaan kini **Indonesia** (sebelumnya Inggris) di `LyricsReadings` dan menu lirik; pengaturan pengguna tetap menang. Lagu yang sudah berbahasa Indonesia **tidak diterjemahkan** (`LyricsLanguageGuess.looksIndonesian`, hanya bila yakin: cukup kata, porsi kata Indonesia jelas; ragu = diterjemahkan seperti biasa). Lagu bahasa lain diterjemahkan ke Indonesia. |
| Lirik | Dikembalikan ke **satu** tampilan lirik biasa (sinkron): tombol lirik di navigasi hanya membuka/menutup lirik. Tampilan ganda dan halaman lirik tersendiri dihapus. **Lirik lengkap** dibuka dari menu panah melayang, baris "Lirik" (`actions.onLyrics`, halaman lirik yang sama dengan player lain); baris itu dikembalikan di gaya LALASI iOS. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Player LALASI iOS: navigasi dan antrean ala Apple Music (6.0.0)
| Area | Perubahan |
|---|---|
| Navigasi | `IosCapsuleNav` mengikuti foto referensi: tanpa kapsul, tiga ikon (lirik, output, antrean) tersebar rata; halaman yang terbuka (lirik atau antrean) menyala di kotak membulat, dengan pegas saat ditekan. |
| Antrean | `IosQueuePage`: menekan ikon antrean membuka antrean **di dalam halaman player** (bukan halaman terpisah). Atas: artwork kecil (tekan = kembali ke sampul), judul/artis, suka, tombol •••. Lalu nama daftar putar + jumlah lagu + tombol acak dan ulang, lalu daftar lagu (ketuk = putar, yang sedang diputar menyala, yang sudah lewat redup). Seek bar, transport, volume, dan navigasi tetap di bawah. Baris judul kontrol minggir selama antrean tampil. Menu panah naik dari tombol ••• di header. Lirik dan antrean tidak tampil bersamaan; tombol back menutup keduanya. |
| Menu panah | Baris "Lirik" dihapus di gaya LALASI iOS (halaman sudah punya tombol sendiri). Baris "Lirik" di gaya lain kini memakai ikon lirik LALASI iOS (`ios_lyrics`). |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Player LALASI iOS: lirik lengkap, terjemah, navigasi (6.0.0)
| Area | Perubahan |
|---|---|
| Terjemah | `IosTranslateFab`: tombol kaca melayang di margin kanan, tepat di atas kontrol, hanya di mode lirik. Ketuk = terjemahkan (bahasa dari menu lirik, mesin sama dengan menu lain: `LyricsTranslationHelper`), ikon jadi spinner saat bekerja, ketuk lagi = matikan. Terjemahan muncul di bawah tiap baris dan di halaman lirik lengkap. |
| Navigasi | `IosCapsuleNav` / `IosNavItem`: kapsul kaca melayang ala Apple Music (bayangan lembut, tepi terang, tiga ikon merata), item aktif menyala dengan fade, pegas saat ditekan. |
| Tampilan | Judul lebih tebal dan besar, sampul kecil di mode lirik berbayang dan lebih bundar, sampul besar turun dan mengecil halus saat lirik muncul, scrim lembut di bawah status bar. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Perbaikan lanjutan (6.0.0)
| Area | Perubahan |
|---|---|
| Foto Live | Gerak kartu, kamera, dan irama kilau kini **sama persis dengan Loop** (`PosterMotion.at` + `camera` mode loop + `PosterSparkle` mode loop) selama bagian geraknya, dengan aturan siklus utuh yang sama (`PosterMotion.liveCycles`). Yang tetap khas Live: melebur dari foto kunci di awal (~0,5 dtk, `liveBlendInFraction`) dan melebur kembali ke foto kunci di akhir (`liveMix`). `PosterMotion.live` ditandai deprecated. Berlaku di pratinjau dan ekspor. |
| Kilau, gaya Tajam | Bintang 4 titik kartu kini ikut gaya: Tajam = sinar runcing tanpa blur, inti kecil rapat, pusat putih keras (`sharpFlare`). Inti panas per frame juga lebih kecil. |
| Kilau, gaya Halo | Bintang 4 titik kartu kini ikut gaya: bintang lembut + cincin cahaya, cincin tipis tajam, dan cincin luar samar (`haloRing`). Sprite di-cache per gaya (kunci ditambah `style`). |
| Patah-patah | (1) Pratinjau memakai jadwal frame tetap 30 fps (bukan "jeda setelah frame"), dan posisi gerak dihitung untuk saat frame tampil di layar. (2) Lapisan sapuan cahaya (`saveLayer`) hanya seluas jalur miring yang disentuh pita, bukan seluruh kartu: gambar sama, alokasi/composite per frame jauh lebih kecil. Resolusi tidak diturunkan. |
| Versi | 6.0.0, versionCode 600. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.


## Yang berubah di 5.0.9
| Area | Perubahan |
|---|---|
| Pratinjau ekspor | `ExportDialog`: render kerja maks `PreviewMaxPx` 720 px, turun x0,8 bila rata-rata frame > `PreviewFrameBudgetMs` 30 ms (min. `PreviewMinPx` 360). Gambar dipasang lewat `Canvas` (state dibaca di fase gambar saja). |
| Kilau | `PosterSparkle.drawFlare`: `starFlare` di-cache sebagai sprite (`LruCache` 24 MB, kunci ukuran-bucket/warna/kekuatan), tiap frame cuma diskalakan + alpha. Bintang SHAPE_STAR4 selalu bintang lensa kartu; warna hanya `tint` (pelangi dikuantisasi 24 langkah). |
| Suara lagu | File baru `PosterAudio.kt`: `lyrics()` (sama seperti share lagu), `renderClip()` (Media3 Transformer, audio saja, `ShareAudioFade`, harus di main thread), `mux()` (MediaExtractor + MediaMuxer, sampel diselang-seling, suara dipotong di akhir gambar). Popup ♪ di ekspor; pratinjau pakai `SongPreviewPlayer` milik share lagu dan musik aplikasi dijeda lalu dilanjutkan saat dialog ditutup. |
| Versi | 5.0.9, versionCode 509. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Yang berubah di 5.0.2
| Area | Perubahan |
|---|---|
| Bintang sudut | `Layer.starBaked` (tidak disimpan) + `PosterDoc.withAnimatedStar`: di video, kartu digambar tanpa bintang diam; `PosterSparkle` menggambar satu bintang (starFlare + inti) di titik `glintPoint` yang sama. |
| Tempo | `beat` per siklus: sapuan 0,06-0,64, bintang naik 0,58, puncak 0,70, hilang 0,93, lalu jeda. Berlaku Loop dan Foto Live. |
| Bagikan Lagu | Label Ambient / Player, `LyricsPanel` + `LyricsPage` layar penuh, `ShareExportDialog` saat ekspor. |
| Versi | 5.0.2, versionCode 502. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Yang berubah di 5.0.1

## Yang berubah di 5.0.1
| Area | Perubahan |
|---|---|
| Poster Studio | `ExportDurations` = 3, 5, 10, 15, 20, 25, 30 dtk untuk Loop dan Foto Live (baris chip bisa digeser). Bawaan 5 dtk. |
| Mini player | `PillCornerRadius` = `PillHeight / 2` (kapsul tetap); radius lensa di `MorphingCover` = setengah tinggi mini. |
| PopupSheet | Parameter baru `tall`: sheet setinggi layar di bawah status bar. |
| Bagikan Lagu | `showEditor` / `showSharePage` satu halaman `tall`: pratinjau ~52% tinggi layar, tombol Ubah latar penuh lebar, chip gaya, kartu iOS (warna, opasitas, blur) di halaman, Pilih lirik untuk semua gaya (`ensurePick`), garis waktu, lalu blok ekspor (`ShareExportBlock`: sebagai video, aplikasi, kualitas, progres). Tombol bawah = Ekspor. |
| Versi | versionName 5.0.1, versionCode 501. |
Catatan: pemilih latar (video / diam) tetap halaman tersendiri karena punya pager sendiri, tapi kini dibuka dari tombol Ubah latar di halaman yang sama.
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Yang berubah di 5.0.0

Satu-satunya laporan di repo ini. Laporan lama (2.x dan sebelumnya) sudah dihapus; ringkasannya ada di `CHANGELOG.md`.
Status: **belum dikompilasi di lingkungan penyusun**, build pertama lewat GitHub Actions; kirim log bila ada error.

## Yang berubah di 5.0.0 (mini player = kaca navbar)
| Area | Perubahan |
|---|---|
| Ukuran | `MiniPlayerHeight` 64 -> 76 dp = `LiquidBarHeight`: pil dan lingkaran navbar yang menciut sama tinggi. `PillHeight` dan `miniHeight` (MorphingCover) mengikuti konstanta itu; sampul mini 48 -> 56 dp. `MiniPlayerCollapsedDrop` dihitung dari tinggi keduanya (14 + 38 + 38 = 90 dp) supaya pil sejajar tengah dengan lingkaran. |
| Kaca | Mini player memakai `drawBackdrop` yang sama dengan navbar (`SheetPillBarGlass`): backdrop halaman yang sama (`LocalNavGlassBackdrop`), warna `liquidGlassContainerColor`, vibrancy + blur 8 dp + lens 24 dp, rim = highlight library. Garis rim lama (`drawChromeOutline`, `drawCalmRim`) tidak digambar lagi di atasnya. Tanpa navbar liquid, kaca lama tetap jadi cadangan. |
| Fungsi | Tidak berubah: sudut 20 dp -> kapsul saat navbar menciut -> kotak saat sheet membuka, kaca memudar di 8% buka, tap/geser/tilt/motion blur sama. |
| Versi | versionName 5.0.0, versionCode 500. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Yang berubah di 4.0.4
| Area | Perubahan |
|---|---|
| Poster Studio, kilau | `ShineOptions` dapat `shape`, `style`, `color` (bersama untuk tiga efek). `PosterSparkle.star` dan pita sapuan mengikuti; bawaan (Bintang, Lembut, Putih) sama dengan sebelumnya. Dialog ekspor: tiga baris pilihan di bawah saklar kilau. |
| Versi | versionName 4.0.4, versionCode 404. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Yang berubah di 4.0.3
| Area | Perubahan |
|---|---|
| Poster Studio, Foto Live | `PosterMotion.liveBlend` + `liveBlendFraction`: gerak tidak lagi diredam di akhir, tapi dicampur ke foto diam (`still`, dirender sekali) selama 0,5/1/1,5 dtk. Dipakai di `PosterVideo.encode` dan preview. Durasi Foto Live 3/5/8 dtk. |
| Versi | versionName 4.0.3, versionCode 403. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Yang berubah di 4.0.2
| Area | Perubahan |
|---|---|
| Poster Studio | `PosterMotion.camera` + `drawWithCamera`: goyangan kamera mengikuti kekuatan gerak player, dipakai di `PosterVideo.encode` dan preview ekspor. Dialog ekspor disederhanakan. |
| Navbar | Frost 0,04/0,05, glint dan wash diredupkan, lensa lebih tajam di tepi, `lb` 0,80-0,92, `depthL` 0,40. |
| Versi | versionName 4.0.2, versionCode 402. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Yang berubah di 4.0.1
| Area | Perubahan |
|---|---|
| Navbar | Geser tidak macet: `bubbleIndex.snapTo(finger)` menggantikan `animateTo` yang dibatalkan tiap event sentuh. Warna bibir luar = putih kaca (tanpa hitam). Rim putih tajam. Bibir dalam lebih dalam (`lb` 0,60, `depthL` 0,34). Nada susu tema terang 0,97. |
| Poster Studio | Kartu Kaca: kaca cair bening, sorot tepi putih tajam, serat warna tipis, pantulan melengkung. |
| Versi | versionName 4.0.1, versionCode 401. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Yang berubah di 4.0.0
| Area | Perubahan |
|---|---|
| Navbar | Gelembung: reach 16/10 dp jadi 6/4 dp, lebar 1,24 tab (min. setinggi bar). Badan berembun lewat shader (`frostA`, `frostTone`) di bawah ikon. |
| Performa | Shader kaca: 4 sampel dispersi, bibir lebih tipis, efek di-cache, uniform dibulatkan; mode ringan otomatis (`lite`) bila frame > 28 ms berulang; RAM rendah mulai ringan. |
| Poster Studio | Foto Live: bagian gerak lalu bagian diam di akhir (`PosterMotion.liveMoveFraction`), kilau memudar sebelum diam; pratinjau = ekspor. |
| Versi | versionName 4.0.0, versionCode 400. |
Status: **belum dikompilasi di lingkungan penyusun**; kirim log bila ada error.

## Yang berubah di 3.2.1
| Area | Perubahan |
|---|---|
| Halaman | Dengar Bersama = satu halaman untuk lagu, obrolan, cari, filter, pengguna, dan tombol lain. Route `chat_list` dan `chat_users` dihapus. |
| Profil | Panel Dengar Bersama tanpa keterangan, tinggi 60 dp. |
| Pencarian | Gabungan halaman akun, baca ulang, awalan server (username, nama tampilan), dan indeks username persis. Akun sendiri ikut tampil. |
| LALASI CHAT | Gagal kirim kini terlihat (teks tetap, ada alasan). Penolakan server menyebut aturan database. |
| Aturan | `.indexOn` users: username + displayName. Wajib publish ulang. |

## Yang berubah di 3.0.x
| Area | Perubahan |
|---|---|
| Ganti akun | Opsi "Keluar ke Welcome": akun disimpan utuh, sesi dikeluarkan, kembali ke Welcome. Akun Google tersimpan pulih langsung dari Welcome. |
| Login chat | Username + kata sandi chat disimpan per akun (terenkripsi AES-GCM, kunci Android Keystore) dan masuk otomatis saat berpindah akun. Akun yang login sebelum versi ini perlu login chat sekali lagi. |
| Obrolan | Tombol play di pesan lagu yang dibagikan menyala (cincin berdenyut + ikon jeda) saat lagunya diputar; ketuk untuk jeda / lanjut. |
| Pembaruan | Pengecekan update aktif dan menunjuk ke Releases repo tirtaargi-crypto/LALASI; pop-up di Home + unduh dan pasang APK. Workflow membuat Release `v<versionName>` berisi APK arm64. |
| Guitar Chord Player | Dibuat lalu dihapus penuh di 3.0.4 (permintaan). Tidak ada sisa kodenya. |
| Dokumentasi | Laporan lama dihapus, README ditulis ulang singkat, screenshot dihapus. |

## Syarat pembaruan otomatis
1. Repo publik (aplikasi membaca Releases tanpa token).
2. `versionName` / `versionCode` di `app/build.gradle.kts` naik tiap rilis.
3. APK ditandatangani keystore yang sama (`app/persistent-debug.keystore`) agar terpasang di atas versi lama.

## Catatan keamanan sebelum repo publik
- `app/google-services.json` dan kunci klien Firebase ikut di repo. Kunci klien Firebase bukan rahasia, tetapi aturan database (`firebase/database.rules.json`) harus ketat karena chat memakainya, dan sebaiknya batasi kunci di Google Cloud Console (paket + SHA-1).
- Jangan commit keystore rilis atau kunci pribadi.
