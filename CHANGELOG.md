# Changelog

## 6.1.8 - Pemutaran tidak crash di latar belakang, depth Poster Studio
- **`ForegroundServiceStartNotAllowedException`** (log 10 Des 15:38 dan 13 Des 08:05): media3 memanggil `startForegroundService` / `startForeground` pada `MusicService` ketika lagu berikutnya mulai saat aplikasi di latar belakang, dan Android 12+ menolak. Tiga override di `MusicService` kini menangkap penolakan itu; musik jalan terus dan notifikasi dipasang sebagai notifikasi biasa. Hanya itu yang berubah di `MusicService`; sistem playlist tetap 6.1.5.
- **Poster Studio**: subjek foto di depan pemutar utuh satu objek, bayangan makin lembut (blur Gaussian) makin tinggi Kedalaman; pemotongan ML Kit selfie lebih stabil dan rapi (rincian di 6.1.7).
- versionCode 618 / versionName 6.1.8.
- Belum dikompilasi dan belum diuji di perangkat (tidak ada Android SDK/Gradle di lingkungan ini). Pemeriksaan statis: field `Layer` yang dipakai ada, `warningsAsErrors = false`, tanda kurung seimbang.

## 6.1.7 - Perbaikan force close baris terakhir playlist, story Recap seragam, backsound langsung, rim miniplayer
- **Force close saat memutar baris terakhir playlist**: urutan antrean playlist dikembalikan ke sistem 6.1.5 (tanpa penyusunan ulang "playlist sampai habis" di `MusicService`). Hanya bagian playlist itu yang dikembalikan; bagian lain `MusicService` sama dengan 6.1.7.
- **Story Recap: semua slide selain slide pembuka kini seragam dengan slide pembuka** (slide pembuka tidak diubah). Isi diratakan ke bawah seperti slide pembuka, judul besar memakai huruf dan gradien putih ke warna sampul yang sama (`StoryHeadline`), baris statistik di kaki. Baris Top 5 lagu dan artis tidak lagi berkotak berlatar warna: hanya garis tipis di bawah tiap baris yang tumbuh sesuai nilainya (`StoryListRow`).
- **Latar Recap baru** (`StoryBackdrop`): aurora yang sama dengan slide pembuka ditambah dinding sampul miring milik pendengar, lebih redup, dengan tenggelam ke hitam di bawah tempat teks berada. Latar dipisah dari slide, jadi dinding terus bergerak saat slide berganti (tidak mulai dari awal) dan cahayanya berpindah warna perlahan ke warna slide berikutnya (artis memakai warna artis).
- **Backsound lagu nomor 1 langsung bunyi.** Sebelumnya lagu baru dicari alamat streamnya, dimuat, lalu fade-in 1,8 detik setelah slide muncul. Kini `RecapSnippetPlayer.prepare()` menyiapkan lagu sejak story dibuka (alamat dicari, di-buffer, diparkir diam di awal refrain), sehingga saat slide muncul suara langsung jalan dengan fade-in 0,45 detik dari volume rendah. Lagu yang selesai diputar diparkir lagi di awalnya, jadi kembali ke slide itu juga langsung.
- **Backsound artis nomor 1**: slide Artis nomor 1 memutar lagu artis itu yang paling sering diputar, dengan cara yang sama (disiapkan lebih dulu, mulai dari refrain bila ada lirik bertanda waktu). Barisnya ditampilkan di bawah equalizer, dan slide ini berdurasi 11 detik seperti slide lagu nomor 1. Lagu artis disiapkan 2,5 detik setelah lagu nomor 1 supaya lagu nomor 1 mendapat jaringan lebih dulu. Bila lagu teratas artis sama dengan lagu nomor 1, pemutar dan hook-nya dipakai bersama.
- **Rim highlight miniplayer tidak terpotong lagi** (`SheetPillBarGlass`). Kaca miniplayer memakai sudut 20dp saat diam, sedangkan sheet dipotong berbentuk kapsul penuh (38dp, sejak 5.0.1), sehingga ujung bundar rim cahaya menonjol keluar dari potongan dan terpotong. Sudut kaca kini sama persis dengan sudut potongan di setiap tahap pembukaan sheet.
- versionCode 617 / versionName 6.1.7.
- **Poster Studio**: subjek foto di depan pemutar digambar utuh sebagai satu objek (tanpa kotak pemotong); bayangan jatuh ke pemutar/teks dan makin lembut (blur Gaussian) makin tinggi Kedalaman (`PosterRender.drawBgPop`). Pemotongan ML Kit selfie: input dibatasi 1024 px, mask lemah ditolak, mask dihaluskan sebelum guided filter (`PosterStudioSegmentation`).
- Belum dikompilasi dan belum diuji di perangkat di lingkungan ini (tidak ada Kotlin/Gradle di sini).

## 6.1.6 - Recap: pintu story, keepPlaylistTogether, Streak
- Pintu story baru di halaman Statistik; slide pembuka dengan dinding sampul miring dan nama bulan huruf demi huruf.
- `keepPlaylistTogether()`: saat lagu playlist terakhir di urutan diputar, lagu playlist yang terlewat disusun tepat sesudahnya, sebelum lagu tambahan/Autoplay.
- Streak: api digambar ulang (`FlameArt.kt`), popup tonggak dibuat ulang, tonggak 60 ditambahkan.

## 6.1.5 - Recap: tanpa miniplayer, tampilan baru, genre, backsound lagu nomor 1
- Halaman Recap (Statistik, story Recap, dan layar recap lama) tidak lagi menampilkan miniplayer, dan padding bawah tidak menyisakan ruang kosong untuk miniplayer (`inRecapPages` di `MainActivity`). Pemutaran utama tidak diubah.
- Story Recap dirancang ulang: latar aurora dari warna sampul yang bergerak pelan, angka jam menghitung naik, batang yang tumbuh, baris Top 5 dengan bar yang mengisi, cincin cahaya berputar di artis nomor 1, header dengan penanda LALASI dan penghitung slide, tiap slide masuk bertahap.
- Slide baru **Genre favoritmu**: cincin donat beranimasi berisi pembagian genre menurut waktu dengar (maks. 5 genre + Lainnya) beserta daftarnya. Genre dicari lewat nama artis saja (cache `RecapGenres` dipakai ulang); story menunggu paling lama ±3,5 detik, lalu jalan tanpa slide genre bila tidak ada jawaban. Genre lagu dan artis nomor 1 tampil sebagai label.
- **Lagu nomor 1 punya backsound**: piringan hitam berputar dengan sampul sebagai labelnya, dan lagunya diputar sendiri di pemutar kecil terpisah mulai dari bagian lirik yang paling sering dinyanyikan (refrain). Bagian itu dicari dari lirik bertanda waktu milik lagu (`RecapHooks`: baris yang berulang paling sering, mundur ke awal refrain); barisnya ditampilkan di slide dengan jumlah pengulangannya. Lagu tanpa lirik bertanda waktu diputar dari awal. Menahan layar menjeda suara juga. Antrean utama dijeda selama story dan dilanjutkan saat ditutup.
- `RecapSnippetPlayer`: parameter `startMs` dan `setPaused()`. `RecapGenres`: `genreOf()` dan cache tetap tersimpan walau pencarian dihentikan di tengah jalan.
- Acak playlist: seluruh playlist diputar dulu sebelum lagu di luar playlist. (1) Menyalakan acak di tengah playlist tidak lagi menganggap lagu di atas lagu yang sedang diputar sebagai "sudah diputar": hanya lagu yang benar-benar sudah diputar jadi riwayat (`playedInQueue`), sisanya ikut diacak (sebelumnya lagu itu terlewat dan antrean langsung lanjut ke lagu luar playlist). (2) "Playlist dulu" (`ShufflePlaylistFirstKey`) kini selalu aktif (bawaan sebelumnya mati dan tidak ada tombolnya): lagu tambahan di luar playlist, termasuk Autoplay, dimainkan setelah seluruh playlist.
- versionCode 615 / versionName 6.1.5.
- Belum dikompilasi dan belum diuji di perangkat di lingkungan ini.

## 6.1.4 - Bagikan lagu: ikon AirPlay sama dengan pemutar Lalasi iOS, lirik ikut bernyanyi
- Ikon AirPlay di kartu pemutar kini memakai ikon yang sama dengan pemutar Lalasi iOS (`ios_airplay`), diwarnai abu redup kartu (±40%) dan sedikit diperbesar (26).
- Lirik di kartu pemutar ikut bernyanyi: tiap kata menyala tepat saat dinyanyikan, memakai waktu per kata dari lirik bila ada. Lirik yang hanya berwaktu per baris membagi waktu baris ke kata-katanya menurut panjang kata. Kata yang sedang dinyanyikan berpendar lembut, lalu pendarnya mereda setelah lewat. Gambar diam tetap menampilkan baris penuh tanpa pendar.
- Animasi dihitung dari posisi lagu, jadi ekspor video sama dengan pratinjau.
- Lirik di lock screen: Animated Art yang dibuka tidak lagi gepeng atau terpotong. Sampul atau videonya tampil selebar layar dengan bentuk aslinya di bagian atas, dan bagian bawahnya menyatu ke sampul yang diburamkan tempat kartu berada. Art yang tinggi (hampir setinggi layar) tetap memenuhi layar dengan potongan sangat kecil. Bentuk video dibaca dari videonya sendiri (`CanvasArtworkPlayer` kini melaporkannya), dan zoom awal dikurangi dari 1,08 ke 1,04.
- Warna Animated Art di lock screen kini seperti pemutar Lalasi iOS, tidak lagi pudar dan redup: art tampil penuh tanpa lapisan gelap di atasnya, lalu memudar ke latar di bagian bawahnya. Latar itu sampul yang diburamkan dan diperbesar di atas dasar hampir hitam, menggelap hanya ke bawah (10% di atas, 36% di tengah, 70% di kaki). Lapisan gelap bawah dan salinan blur abu-abu yang lama dihapus; hanya scrim tipis di atas untuk jam yang tersisa. Kartu di bawah selalu berteks putih karena selalu berada di ujung gelap latar.
- Rules Realtime Database: `numChildren()` (tidak ada di rules) diganti pengecekan anggota lewat ID percakapan; grup baru hanya boleh dibuat dengan pembuatnya sendiri sebagai anggota.
- versionCode 614 / versionName 6.1.4 (sebelumnya masih 6.1.1 walau changelog sudah 6.1.3).
- Belum diuji build/perangkat di lingkungan ini.

## 6.1.3 - Bagikan lagu: warna pemutar dari video referensi, video sampul sepanjang rentang lirik
- Video sampul tidak lagi dibatasi 10 detik: diputar sepanjang rentang lirik (rentang bagian lagu yang dibagikan). Bila videonya lebih pendek dari rentang itu, videonya diulang dari awal; bila lebih panjang, dipotong di akhir rentang.
- Warna pemutar diukur dari video referensi dan diterapkan: kaca datar abu-gelap netral (tanpa kilau atas dan tanpa garis tepi terang), judul putih penuh, artis/nama/waktu ±42%, tombol kontrol ±88%, ikon AirPlay ±40%, bar ±40% di atas jalur ±14%, ikon speaker volume ±18%.
- Opacity dan blur tetap berfungsi: slider opacity mengatur kekuatan tint kaca, slider blur mengatur blur latar di belakang kartu. Warna kaca bawaan kini bagian dari pilihan warna kartu (abu-gelap pertama bertanda terpilih).
- Belum diuji build/perangkat di lingkungan ini.

## 6.1.2 - Bagikan lagu: sampul pemutar dipilih terpisah dari latar, lirik tetap di bawah sampul
- Lirik kembali ke bawah sampul seperti semula (subtitle di atas sampul dibatalkan). Subtitle hanya ada di dalam video sampul bila video itu memang membawanya.
- Sampul pemutar kini punya sumber sendiri, tidak lagi mengikuti latar: Asli (sampul lagu), Sampul animasi, Video musik (bila ditemukan), Video galeri, dan Foto galeri. Latar statis boleh punya sampul video, dan sebaliknya. Menu "Sampul pemutar" ada di bagian Gaya pemutar dan di pengaturan kartu.
- Video/foto galeri terakhir diingat selama editor terbuka: ketuk chip untuk memakainya lagi, ketuk lagi untuk mengganti.
- Ekspor: video sampul dimasukkan ke lubang di kartu sendiri-sendiri; latar bisa berupa gambar (digambar Compose, lubang dipotong menembus semuanya) atau video. Berbagi dengan sampul video otomatis diekspor sebagai video.
- Dari 6.1.1 tetap: ukuran kartu, sudut, ikon AirPlay, baris waktu satu baris, kontrol dan volume mengikuti video referensi. Saklar "Video jadi sampul" (6.1.1) diganti menu sumber sampul ini.
- Belum diuji build/perangkat di lingkungan ini: perlu dicoba langsung di ponsel (ekspor video dengan sampul video + latar statis dan latar video, dan foto dari galeri).

## 6.1.1 - Bagikan lagu: kartu pemutar gaya iOS dibuat ulang mengikuti video referensi
- Kartu pemutar (gaya iOS 26) di Bagikan lagu: ukuran kartu ±320 satuan, sudut kartu 36 (sebelumnya 40), sampul persegi dengan sudut kecil (7), jarak tepi 20. Isi diurutkan seperti kartu media sistem: sampul, nama aplikasi (italic kecil), judul, artis (lebih redup), satu baris waktu berlalu - bar - sisa waktu, kontrol, lalu bar volume tanpa knob.
- Ikon AirPlay baru (dua cincin terbuka di bawah + segitiga) di ujung kanan baris kontrol; rewind/pause/forward dikecilkan dan dirapatkan di tengah.
- Lirik pindah dari bawah sampul menjadi subtitle di kaki sampul (rata tengah, italic, bayangan lembut, dasar gelap tipis); animasi kata demi kata tetap ada.
- Sampul bisa video: bila latar berupa video, video yang sama diputar di dalam sampul (pratinjau langsung). Saklar baru "Video jadi sampul" di editor (muncul hanya saat latar video). Ekspor video: kartu menyisakan lubang bersudut di sampul, video dimasukkan ke lubang itu oleh exporter (urutan lapisan: latar, video sampul, kartu), dan blur kaca kartu tidak mengenai area sampul.
- Belum diuji build/perangkat di lingkungan ini: perlu dicoba ekspor video langsung di ponsel (posisi video sampul di hasil ekspor dan kehalusan pemutaran dua pemutar sekaligus).

## 5.0.9 - Poster Studio: pratinjau video mulus, suara lagu, warna kilau
- Pratinjau ekspor video tidak patah-patah lagi: pratinjau dirender paling lebar 720 px lalu diperbesar di layar, dan turun sendiri (sampai 360 px) bila ponsel tidak sanggup 30 fps. Gambar baru hanya menggambar ulang gambarnya, tidak menyusun ulang dialog.
- Bintang kilau di sudut tidak lagi dibuat ulang tiap frame: digambar sekali per ukuran/warna lalu tinggal diskalakan dan dipudarkan (garis buramnya yang paling berat). Lebih ringan di pratinjau dan ekspor.
- Warna kilau: ganti warna kini hanya mewarnai bintang yang sama. Sebelumnya warna selain Putih menukar bintang lensa kartu dengan bintang lain yang bentuk dan ukurannya beda.
- Suara lagu (baru): tombol ♪ di layar ekspor video. Pilih lagu (yang ada di poster muncul duluan), lalu pilih mulai dari baris lirik mana; panjang suara = durasi video. Lagu tanpa lirik berwaktu memakai slider waktu mulai, plus geser ±1 dtk. Pratinjau memutar lagunya dan gerak poster mengikuti posisi lagu. Ekspor: video tetap dirender seperti biasa, lalu potongan lagu (AAC, fade di kedua ujung) digabung tanpa encode ulang gambar. Berlaku untuk Loop dan Foto Live. Bila lagu gagal diambil, video tetap tersimpan tanpa suara dengan catatan.

## 5.0.7 - Dash lebih mirip Geometry Dash, judul dan lirik di latar, lagu mulai ulang saat gagal
- Poster Studio: dua gaya player baru, Kaca susu dan Kaca cair (gaya lama tetap ada). Semua gaya kaca (Kaca, Kaca susu, Kaca cair) memburamkan latar di belakang kartu.
- Poster Studio: ketebalan kartu default 0 untuk semua gaya (slider Ketebalan tetap ada); rasio default 9:16; bar rasio pindah ke bawah preview dan tetap di tempat saat ganti halaman atau mengedit; kontrol kilau, bayangan, dan miring disederhanakan.
- Navbar: bentuk gelembung tidak lagi bergejolak tiba-tiba (regangan gelembung dihitung stabil dan meluruh sendiri, pegas tekan lebih tenang), bentuk dan ukuran tetap.
- Dash upgrade: tujuh mode gameplay (Cube, Ship, Ball, UFO, Wave, Robot, Spider, Swing) dengan portal masing-masing; portal ukuran (mini/normal) dan teleport; rintangan bergerak (gergaji dan blok naik-turun yang sinkron beat); jump pad dan orb ikut berlaku di mode baru.
- Efek visual: bloom/glow aditif, cahaya sekitar, light trail, parallax tambahan, latar yang berganti di tiap drop, warna berputar mengikuti musik.
- Beat drop sinematik tiap 32 beat (lebih besar tiap 64 beat) dan ledakan akhir di beat terakhir lagu: build-up, flash besar, glow burst, sinar radial, shockwave, neon ring, camera zoom punch, screen shake, flash RGB, petir, glitch, chromatic aberration, ledakan partikel, dan bass impact.
- Lirik Dash: huruf kini pixel 5x7 buatan sendiri (kapital, tajam di semua ukuran), lengkap dengan garis tepi hitam dan cahaya. Lirik dan judul dibungkus ke beberapa baris dan ukurannya mengecil sampai semuanya muat, jadi tidak ada lagi yang terpotong, berakhiran "...", atau berukuran aneh. Lirik beraksara lain tetap memakai font tebal dengan ukuran yang disesuaikan sama.
- Judul dan lirik: tiap percobaan dimulai dengan kartu judul (judul lagu dan artis, meluncur masuk dari kanan, keluar ke kiri), lalu lirik tersinkron muncul baris demi baris di latar level, di belakang semua rintangan dan pemain. Tiap baris muncul tepat di waktunya, terisi cahaya saat dinyanyikan (per kata bila lirik berwaktu kata, kalau tidak menyapu sepanjang barisnya), lalu memudar sebelum baris berikutnya. Font memakai huruf tebal bawaan aplikasi dengan garis tepi hitam dan cahaya warna sampul, seperti tulisan di Geometry Dash. Lagu tanpa lirik berwaktu hanya menampilkan judulnya. Lagu baru juga membawa kartu judulnya sendiri.
- Gagal: percobaan diulang dari awal dan lagu ikut kembali ke detik 0, jadi judul muncul lagi dan lirik mengulang dari awal bersama level. Seek manual tetap mengulang level seperti sebelumnya.
- Latar: dinding kotak besar yang bergeser pelan, batang visualizer di atas tanah yang melonjak tiap ketukan, duri dan rantai yang menggantung dari langit-langit, tanah berpetak dengan bevel dan kotak cekung, serta cahaya pantulan dari lantai.
- Rintangan: blok kini punya paku di keempat sudut, garis diagonal di kotak cekung, dan sorotan atas; duri berwarna hitam yang menggelap ke ujung dengan segitiga dalam, garis dasar, dan kilau di tepi kiri. Pola baru: slab setengah tinggi dengan duri di belakangnya, dan tiga pilar yang makin tinggi untuk dilompati satu per satu.
- Portal: tiap portal digambar dua lapis, lobus belakang yang redup di belakang badan dan cincin depan yang terang di depan badan yang melewatinya, dengan tutup putih, cahaya yang tersedot masuk dari dua sisi, dan pendaran di level. Warna mengikuti Geometry Dash: kapal merah muda, kubus hijau, gravitasi ke atas kuning dan ke bawah biru, cepat jingga dengan dua tanda panah, normal biru dengan satu.
- Efek: cincin yang menyebar dari portal, pad, orb, pendaratan, warp, dan tabrakan; ledakan tabrakan lebih banyak serpihan dan dua cincin. Ikon kubus dan kapal kini dua warna (warna utama dari sampul dan warna kedua yang berbeda), seperti ikon Geometry Dash.
- Teks "Attempt" kini memakai huruf dan garis tepi yang sama, di bagian atas level.

## 5.0.6 (sebelumnya) - Dash: transisi antar lagu, mood lagu, elemen baru
- Label kualitas: file FLAC kini memakai label aslinya ("FLAC" atau "HI-RES FLAC" di atas 48 kHz) dan AAC label AAC, bukan tulisan; sample rate, bila dinyalakan, mengikuti label. Format lain tetap berupa tag teks.
- Lossless: lagu tidak lagi jatuh ke kualitas rendah hanya karena gangguan sesaat. Pencarian Monochrome mencoba tiga susunan kata (artis + judul, judul saja, judul asli) dan memeriksa 20 hasil, permintaan diulang sekali bila server tidak menjawab atau sibuk, server yang diam hanya dilewati 2 menit (sebelumnya 10), lagu yang tidak ditemukan diingat 5 menit (sebelumnya 30), sumber yang gagal diputar diingat 2 menit (sebelumnya 10), dan penyedia yang tidak bisa menjawab ditanya sekali lagi sebelum pindah ke YouTube.
- Label kualitas audio: di WaveBits kini di tengah baris waktu dan tidak bergeser saat angka berubah, ukurannya mengikuti layar; gaya Lalasi iOS menampilkannya lagi di tengah baris waktu di bawah bar.
- Area game berhenti tepat di bawah progress bar dan jam; cover mengecil bila perlu, dan isi level dipotong di batas atas area.
- Ganti lagu: permainan jalan terus. Jalan di depan dibersihkan, portal yang belum diambil dirapikan dengan gerbang, lalu portal "warp" membawa ke level lagu baru (seed, tempo, mood, dan ketukan sendiri) dengan transisi cahaya.
- Mood lagu (energi, mayor/minor, kecerahan, tempo) menentukan kecepatan (4–6 blok/detik), laju percepatan, dan kesulitan: lagu cepat/rock/mayor lebih cepat dan rintangannya lebih sulit; lagu tenang/minor lebih pelan dan lebih mudah; lagu sedang di tengah.
- Efek menyala tiap kecepatan naik: cincin dan api di belakang Cube, kilatan dari tepi kiri, garis kecepatan, jejak yang menghangat.
- Elemen baru: gergaji berputar (Saw), portal tinggi seperti Geometry Dash, blok berpetak, spike dengan segitiga dalam, orb emas, Cube ala ikon GD, Ship dengan api.

## 5.0.5 - Dash jadi latar layar penuh, makin cepat, beat, lanjut antar lagu
- Gaya WaveBits: arena Geometry Dash kini menjadi latar seluruh layar pemutar, ukuran blok jauh lebih besar. Sentuh di mana saja yang bukan tombol untuk lompat / dorong Ship; geser samping tetap mengganti lagu. Ketuk dua kali untuk Play/Pause tidak berlaku di layar ini (pakai tombol Play/Pause).
- Kecepatan awal mengikuti BPM lagu dan naik terus selama satu percobaan (hingga 1,45 kali); level tetap diletakkan tepat di ketukan, kolom Ship melebar mengikuti kecepatan.
- Visual ala Geometry Dash: langit gradasi, bintang, bentuk jauh, siluet kota, lantai berpetak, langit-langit padat di mode Ship/gravitasi, garis kecepatan, teks "Attempt N", gelombang saat mati.
- Beat: pulsa mengikuti posisi lagu yang diputar; tepi layar berkedip tiap ketukan, tepi blok dan spike menyala, Cube membesar. Tanpa BPM terukur, tidak ada pulsa.
- Permainan berlanjut saat lagu diganti dan hanya mulai ulang bila kalah.
- Perbaikan build: `DashArena.kt` (delegasi `currentPosition`) dan `DashRenderer.kt` (impor `dp`).

## 5.0.4 - Gameplay Geometry Dash di gaya WaveBits, perbaikan resource ganda
- Gaya WaveBits: arena Geometry Dash tepat di bawah bar Bit, selebar area pemutar. Bar Bit (desain, ukuran, posisi, animasi, seek) tidak diubah; tidak ada progress bar atau tombol pause baru.
- Physics diport dari Clone Dash (satuan blok dan detik, langkah tetap 120 Hz): Cube dan Ship, spike, platform, pad, ring, portal gravitasi, portal kecepatan, partikel, glow, trail. Sentuh di mana saja di arena untuk lompat / dorong Ship.
- Sinkron dengan pemutar: Play/Pause mengontrol gameplay, lagu baru memulai level baru (level sama untuk lagu yang sama), seek menata ulang beat. Arena berhenti saat pemutar tertutup atau tertutup halaman lirik.
- Kecepatan dan pola obstacle mengikuti BPM hasil analisis Crossmix bila ada dan terbaca andal (`TrackTempo`). Tanpa BPM terukur, level memakai tempo netral dan arena tidak berdenyut mengikuti beat; BPM tidak pernah dikarang.
- Warna arena mengikuti warna dominan artwork album (neon, latar, glow).
- Perbaikan build: string `audio_quality_title` ganda di `values/strings.xml` dan `values-in/strings.xml` (sudah ada di `audio_quality_strings.xml`) dihapus; seluruh folder `values*` diperiksa dan tidak ada resource ganda lain.

## 5.0.3 - Kualitas audio Lossless/Opus, gaya WaveBits, Bagikan Lagu halaman penuh
- Kualitas audio (Pengaturan > Perilaku aplikasi > Pemutaran) menggantikan Larp mode: pilihan Lossless (bawaan, FLAC) atau Opus, plus level FLAC (CD 16-bit, Hi-Res 24-bit, Studio 24-bit Sinc) yang mengatur saklar keluaran Audio Pass. Lossless memutar dari sumber FLAC lebih dulu, Opus dari YouTube lebih dulu.
- Badge format di pemutar kini berlabel: "FLAC · LOSSLESS", "FLAC · HI-RES", "OPUS".
- Gaya pemutar baru WaveBits: gelombang dari kotak-kotak bit, ketuk atau geser untuk seek.
- Bagikan Lagu: semua halaman jadi satu halaman penuh; tombol "Ekspor dan bagikan" dan "Gak jadi, balik aja" diganti ikon di pojok kanan atas dan kiri atas; progres ekspor tampil di dalam halaman, bukan dialog terpisah.

## 5.0.2 - Satu bintang di sudut, sapuan cahaya bertempo, Bagikan Lagu lebih simpel
- Poster Studio video: bintang di sudut player kini satu bintang asli. Kartu tidak lagi membawa bintang diamnya sendiri saat kilau animasi menyala (`Layer.starBaked`); bintang animasi digambar tepat di titik yang sama (`PosterVectors.glintPoint`).
- Sapuan cahaya diberi tempo: satu denyut per siklus gerak (Foto Live juga), sapuan lambat lalu bintang sudut menyala saat sapuan selesai, memudar, lalu jeda sebelum denyut berikutnya.
- Bagikan Lagu: "Musik saja" jadi "Ambient", "Pemutar iOS 26" jadi "Player"; keterangan gaya dihapus agar simpel.
- Ekspor menampilkan jendela proses (judul, progres, tombol batal).
- Pilih lirik: panel kecil di halaman, ketuk untuk masuk halaman lirik layar penuh, tombol Selesai kembali.

## 5.0.1 - Poster Studio 30 detik, mini player kapsul, Bagikan Lagu satu halaman
- Poster Studio: ekspor video maksimal 30 detik. Pilihan durasi sama untuk Loop dan Foto Live: 3, 5, 10, 15, 20, 25, 30 dtk.
- Mini player selalu berbentuk kapsul (sudut bulat penuh), sama seperti saat navbar menciut; lensa kaca ikut memakai radius yang sama.
- Bagikan Lagu: satu halaman layar penuh untuk semuanya (pratinjau, gaya, warna dan kaca kartu, pilih lirik, bagian lagu, ekspor). Sheet bisa setinggi layar (`tall`).
- Pratinjau besar (sekitar separuh layar), tombol "Ubah latar" penuh lebar di bawah pratinjau, tipografi lebih besar dan seragam (judul bagian 20 sp, isi 14-17 sp).
- Pilih lirik kini ada di semua gaya (Musik saja, Pemutar iOS 26, Lirik); baris yang dipilih juga menentukan bagian lagu untuk video.

## 5.0.0 - Mini player sekaca navbar
- Mini player kini setinggi navbar (76 dp) sehingga sama besar dengan lingkaran navbar saat menciut; sampul mini 56 dp.
- Kaca mini player sama dengan navbar: backdrop, warna, blur, lensa (refraksi), dan rim yang sama.
- Versi dinaikkan ke 5.0.0 (versionCode 500).

## 4.0.13 - Label navbar lebih pendek
- Nama tab yang panjang ditampilkan satu kata di navbar ("Pustaka Anda" menjadi "Pustaka"), nama lengkap tetap jadi label aksesibilitas. Huruf pertama tidak lagi terpotong di tepi.
- Versi dinaikkan ke 4.0.13 (versionCode 413).

## 4.0.12 - Tulisan navbar tidak terpotong
- Label tab navbar (mis. Pustaka) tidak lagi terpotong: ukuran huruf mengecil bertahap (11 sampai 8sp) bila nama terlalu panjang, tinggi baris dirapikan supaya huruf berekor (p, y, g) tidak terpangkas, dan klip kapsul pada tab dihapus.
- Versi dinaikkan ke 4.0.12 (versionCode 412).

## 4.0.11 - Navbar gelembung lebih besar
- Tinggi navbar Liquid Glass 64dp menjadi 76dp (gelembung 68dp, ikon 27dp), jadi lingkaran saat menciut juga 76dp dan tidak terlalu kecil. Mini player ikut bergeser sesuai ukuran baru.
- Versi dinaikkan ke 4.0.11 (versionCode 411).

## 4.0.10 - Navbar gelembung ikut mengecil saat scroll
- Saat halaman di-scroll, navbar Liquid Glass kembali menciut menjadi lingkaran di kiri (menyatu dengan mini player) dan membuka lagi saat di-scroll balik atau lingkarannya diketuk. Lingkaran memakai ikon tab yang sedang aktif.
- Versi dinaikkan ke 4.0.10 (versionCode 410).

## 4.0.9 - Navbar gelembung gaya AndroidLiquidGlass
- **Navbar baru bergaya Liquid Glass (Kyant0/AndroidLiquidGlass)**: kapsul kaca yang membelokkan halaman di belakangnya, tab aktif di dalam gelembung bening yang bisa digeser, membesar jadi lensa dengan pecahan warna saat ditahan, dan meregang sesuai kecepatan.
- Kode backdrop Kyant dimasukkan langsung ke proyek (app/src/main/kotlin/com/kyant/backdrop), tanpa dependensi Gradle, supaya tetap di Compose 1.10 dan compileSdk 36. Opsi kompilator -Xcontext-parameters ditambahkan karena kode itu memakainya.
- Navbar lama tetap ada sebagai cadangan: ubah `USE_LIQUID_BUBBLE_NAV` di MainActivity menjadi `false`.
- Versi dinaikkan ke 4.0.9 (versionCode 409).

## 4.0.8 - Bibir navbar seperti foto referensi
- **Bibir gelembung seperti di referensi**: strip kaca atas dan bawah dengan ujung melengkung, badan lebih susu di sisi navbar, garis luar tipis gelap, dan kilau biru muda di kedua ujungnya. Di ujung navbar bibir tetap melengkung jadi C.
- **Tepi navbar ikut berefraksi saat gelembung ditahan**: tepi kaca navbar di bawah gelembung jadi bibir yang lebih dalam, menarik dan memecah warna gambar lebih kuat, lalu memudar halus ke kiri dan kanan.
- **Rim tipis banget** di seluruh gelembung (garis setengah dp dengan sedikit cahaya di dalamnya).
- Gelembung keluar 13dp di atas dan bawah supaya bibirnya terbaca.
- Versi dinaikkan ke 4.0.8 (versionCode 408).

## 4.0.7 - Login Google ke YouTube Music lebih andal
- **Login memakai halaman Google asli untuk YouTube Music** (alamat masuk khusus YouTube Music), lalu mendarat di music.youtube.com dan sesi disimpan otomatis. Sandi tidak pernah dilihat LALASI.
- **Penyamaran webview diperbaiki**: penanda webview dihapus lebih bersih supaya Google tidak menolak masuk.
- **Tombol "Sudah login? Buka YouTube Music"** di bawah halaman login, kalau halaman berhenti di tengah jalan.
- Sesi dibaca langsung dari cookie music.youtube.com.
- Versi dinaikkan ke 4.0.7 (versionCode 407).

## 4.0.6 - Gelembung navbar kembali ke gaya 3.2.10, ukuran lebih kecil, geser tanpa delay
- **Gelembung seperti di 3.2.10** (bibir kaca cair dengan tepi pelangi dan refraksi), tetapi lebih kecil: tingginya navbar ditambah 10dp di atas dan bawah (6dp di ujung), lebarnya sekitar 1,3 tab. Badan gelembung tetap transparan.
- **Refraksi hanya di kaca navbar**, tidak di baris ikon tab. Lensa tetap aktif (ikon di bawah jari membesar 42%).
- **Geser tanpa delay**: posisi jari ditulis langsung oleh penangan sentuhan dan dibaca oleh semua layer saat menggambar, jadi gelembung ikut jari di frame yang sama, tidak lagi menunggu dilepas. Serah-terima ke animasi saat jari diangkat tidak melompat. Tap cepat tidak bisa membuat gelembung tersangkut.
- Versi dinaikkan ke 4.0.6 (versionCode 406).

## 4.0.4 - Bentuk, gaya, dan warna kilau bisa diatur
- **Kilau yang sudah ada diberi pengaturan, bukan dibuat ulang.** Tiga efek (bintang di sudut, sapuan cahaya, bintang kecil) tetap sama; kini punya tiga pilihan bersama di dialog ekspor video:
  - **Bentuk**: Bintang (4 titik, seperti sebelumnya), Bintang 6, Bintang 8, Bulat, Hati. Sapuan cahaya tidak berbentuk bintang, jadi hanya mengikuti gaya dan warna.
  - **Gaya**: Lembut (seperti sebelumnya), Tajam (inti kecil, sinar tipis, sapuan sempit), Halo (cincin tipis, sapuan lebar dan samar).
  - **Warna**: Putih (seperti sebelumnya), Hangat, Dingin, Emas, Pink, Pelangi (pastel berganti per bintang, dan sapuan jadi spektrum).
- Preview ikut berubah seketika.
- Versi dinaikkan ke 4.0.4 (versionCode 404).

## 4.0.3 - Foto Live bertransisi campur ke foto awal
- **Transisi campur ke foto awal**: gerakan Foto Live tidak lagi melambat lalu berhenti; gambar yang bergerak terus berjalan dan dicampur (dissolve) halus ke foto diam, poster apa adanya, lalu foto itu bertahan sampai akhir klip. Lama transisi bisa diatur: 0,5, 1, atau 1,5 detik.
- **Durasi bisa diatur untuk Foto Live**: 3, 5, atau 8 detik (Loop tetap 3, 6, atau 10 detik).
- **Gaya kamera tetap bisa diatur** (Mati, Goyang, Atas-Bawah, Kiri-Kanan, Dinamis, kecepatan Pelan, Sedang, Cepat); kamera dan pemain ikut dicampur ke foto awal.
- Preview di dialog ekspor memakai transisi, kamera, dan durasi yang sama dengan hasil.
- Versi dinaikkan ke 4.0.3 (versionCode 403).

## 4.0.2 - Goyangan kamera di video poster, gelembung bening dan tajam, ekspor lebih simpel
- **Poster Studio, video: goyangan kamera.** Seluruh poster bergoyang halus (geser, sedikit miring) seperti kamera dipegang tangan. Kekuatan dan iramanya mengikuti gerak player (slider "Gerak"). Loop tetap mulus, Foto Live mulai dan berakhir tepat di foto utama. Zoom dihitung otomatis supaya tepi tidak terlihat. Preview memakai goyangan yang sama dengan hasil.
- **Gelembung navbar bening dan tajam**: susu putih badan hampir dihapus (0,30 jadi 0,04), kilau, wash pelangi, dan pantulan diredupkan, rim putih lebih tipis. Refraksi AGSL dipusatkan di tepi sehingga tengah gelembung jernih; tidak ada pembacaan gambar tambahan di shader.
- **Bibir gelembung lebih tebal**: radius bibir masuk ke navbar 0,60-0,74 jadi 0,80-0,92 tinggi gelembung, lekukan sedikit lebih dalam.
- **Gelembung tekan di Home** (TouchFeedback) ikut lebih bening.
- **Kontrol ekspor Poster Studio disederhanakan**: Gambar/Video, Loop/Foto Live, durasi 3/6/10 dtk, satu slider Gerak (0 = mati), tiga saklar Kilau terpisah (bintang sudut, sapuan cahaya, bintang kecil), Standar/Tinggi. Slider kekuatan kilau dihapus.
- **Kamera bisa diatur**: gaya Mati, Goyang, Atas-Bawah, Kiri-Kanan, Dinamis (gerak delapan dengan sedikit miring), dan kecepatan Pelan, Sedang, Cepat. Gerak kamera berupa sapuan sinus yang halus ala sinematik; Foto Live memakai Atas-Bawah secara bawaan dan berhenti tepat di foto utama.
- Versi dinaikkan ke 4.0.2 (versionCode 402).

## 4.0.1 - Gelembung navbar ikut jari, rim putih, kartu Kaca cair
- **Gelembung tidak lagi macet saat digeser**: penyebabnya, gelembung dikejar jari lewat pegas yang dimulai ulang di setiap gerakan jari, dan pegas yang baru dimulai tidak bergerak di frame pertamanya, jadi selama jari terus bergerak gelembung diam dan baru pindah setelah dilepas. Kini gelembung langsung berada tepat di bawah jari, tanpa jeda.
- **Warna gelembung sama dengan bibirnya**: bibir di luar navbar tidak lagi memakai bayangan hitam (yang jadi abu-abu); semuanya putih kaca yang sama dengan badan gelembung. Bayangan bibir di dalam navbar dikurangi, susu badan lebih putih di tema terang (nada 0,80 jadi 0,97).
- **Rim putih tipis** di sekeliling gelembung: halo lembut tipis di dalam dan garis putih murni yang tajam di tepi (tidak transparan, tidak abu-abu).
- **Bibir gelembung lebih terlihat**: ukuran gelembung tidak diubah; radius bibir masuk lebih dalam ke navbar (0,42 jadi 0,60 tinggi gelembung), lekukannya lebih dalam, kilau dan pelangi lebih jelas.
- **Poster Studio, kartu gaya Kaca = kaca cair**: badan hampir bening (poster terlihat tembus), cahaya terkumpul di tepi: pita putih lembut, garis sorot putih tajam di sekeliling, serat biru dan merah muda tipis, pantulan melengkung di atas dan kilau kecil di sudut bawah. Bezel buram dihapus.
- Versi dinaikkan ke 4.0.1 (versionCode 401).

## 4.0.0 - Gelembung navbar pas dan ringan, Foto Live punya akhir diam
- **Gelembung navbar lebih kecil**: tingginya kini ukuran navbar ditambah sedikit saja (melewati tepi atas dan bawah 6 dp, melewati ujung 4 dp; sebelumnya 16 dan 10 dp), lebarnya sekitar satu tab seperempat (sebelumnya 1,42 kali tingginya, menutupi dua tab).
- **Tidak terlalu transparan**: badan gelembung kini kaca berembun. Lapisan susunya diberikan shader di bawah ikon, jadi ikon tetap tajam; terang dan gelapnya mengikuti tema.
- **Tanpa patah-patah saat digeser, shader tetap ada**: bibir kaca membaca gambar 4 kali (dulu 6) dan lebih tipis; efek shader dipakai ulang bila angkanya tidak berubah (ikon dan kaca); angka dibulatkan ke langkah yang tak terlihat. HP yang tidak sanggup menjaga frame rate saat gelembung digeser pindah sendiri ke mode kaca ringan (tanpa pantulan dan dispersi pelangi penuh); HP RAM rendah langsung mulai di mode ringan. Shader tetap menyala di kedua mode.
- **Foto Live (ekspor video Poster Studio) punya bentuk tetap**: sebelum akhir durasi bergerak dan berkilau seperti Live Photo (mulai dari foto utama); di bagian akhir (0,8 sampai 1,5 detik) berhenti jadi foto diam, poster apa adanya, tanpa gerak dan tanpa kilau. Pratinjau memakai aturan yang sama dengan hasil ekspor.
- **Foto Live jadi satu file**: memilih Foto Live lalu Simpan menghasilkan Motion Photo (JPEG foto utama + klip yang dikompres di dalamnya, bitrate lebih rendah) di Pictures/LALASI. Di galeri tampil sebagai foto; tahan atau buka untuk memutar seperti Live Photo. Loop biasa tetap MP4 di Movies/LALASI.
- Versi dinaikkan ke 4.0.0 (versionCode 400).

## 3.2.8 - Bagikan musik jadi satu halaman, gaya iPhone
- Satu halaman: pratinjau hidup di atas, chip gaya (Musik saja / Pemutar iOS 26 / Lirik) di bawahnya, pilihan baris lirik di halaman yang sama, lalu tombol Bagikan. Salin tautan ada di halaman yang sama.
- Pratinjau langsung bergerak mengikuti lagu (lirik, progres, sampul sinkron dengan suara).
- Musik saja: gaya ambient iPhone. Latar dari sampul yang diperbesar, makin berwarna, berputar pelan; sampul besar yang "bernapas", judul, progres, ikon LALASI. Tanpa kartu.
- Lirik: satu gaya saja, ala Apple Music. Baris besar tebal rata kiri, baris yang dinyanyikan terang dan lainnya redup, menggulir halus ke atas, tiap kata menyala sesuai waktunya. Gaya sinematik dihapus.
- Pemutar iOS 26: ikon aplikasi LALASI di sisi kanan judul seperti pemutar streaming di iPhone; lirik satu baris tersinkron dengan lagu.

## 3.2.7 - Kilauan bergerak dan akhir Foto Live
- Ekspor video: kilauan ikut bergerak. Bintang berkilau di sudut glint tiap player (denyut sendiri-sendiri), pita cahaya menyapu kartu mengikuti miring dan putarannya, dan bintang kecil berkedip di sekitar kartu. Bisa dimatikan (Berkilau / Mati).
- Pilihan Akhir video: Loop (mulus berulang) atau Foto Live (mulai dan berakhir diam seperti foto, gerak dan kilau naik di tengah lalu mereda).

## 3.2.6 - Poster bergerak (video) dan daftar anggota tanpa "Pengguna"
- Poster Studio > Ekspor: pilihan Gambar atau Video. Video: durasi 2-15 detik, gerak player Bergerak / Diam, kekuatan gerak, resolusi Standar (720) / Tinggi (1080), 30 fps, pratinjau gerak langsung. Hasil MP4 di Movies/LALASI, loop mulus.
- Info LALASI CHAT: akun yang belum punya profil publik tidak lagi tampil sebagai "Pengguna"; hanya akun dengan nama dan @username asli yang dihitung dan ditampilkan.


## 3.2.5 - Anggota dan kirim pesan: akun tanpa profil diperbaiki
- **Penyebab**: saat akun obrolan otomatis (3.2.3) baru dibuat, layar masuk langsung diganti layar obrolan sehingga proses pembuatan ikut dibatalkan sebelum username dan profil publik ditulis ke database. Akun ada tapi "tanpa profil": tidak muncul di daftar anggota LALASI CHAT, usernamenya kosong ("@"), dan Kirim pesan gagal "Pengguna tidak ditemukan".
- Pembuatan dan masuk akun kini berjalan sampai selesai walau layarnya berganti.
- **Perbaikan otomatis**: tiap kali obrolan tersambung, aplikasi memeriksa profil akunmu sendiri dan melengkapi bagian yang hilang (username, nama tampilan, foto, indeks username) tanpa menimpa nama yang sudah kamu ubah. Akun yang sudah terlanjur rusak sembuh sendiri begitu pemiliknya membuka Dengar Bersama dengan versi ini.
- Daftar anggota LALASI CHAT kini juga menampilkan anggota yang profilnya belum lengkap (dengan nama yang diketahui), dan membaca ulang tanpa urutan bila bacaan berurutan gagal. Baris "@" kosong disembunyikan.
- Aturan database tidak berubah.

## 3.2.4 - Perbaikan kirim pesan, tombol, dan foto profil
- **Kirim pesan ke pengguna**: "Pengguna tidak ditemukan" saat menekan Kirim pesan diperbaiki. Profil lawan bicara dibaca dua kali, dan bila tetap gagal dibaca, obrolan dibuat dengan nama yang sudah tampil di daftar; nama dan foto asli menyusul otomatis.
- **Tombol Cari pengguna / Buat grup / Gabung**: teks tidak lagi terpotong jadi dua baris. Tombol selalu satu baris, lebarnya mengikuti teks, dan deretannya bisa digeser bila layar sempit.
- **Foto profil akun lain**: foto dikirim ulang otomatis bila server belum memilikinya (unggahan pertama bisa bentrok dengan pembuatan akun, atau gagal saat offline), dan akun obrolan baru langsung membawa foto profil LALASI. Foto yang tadinya hanya terlihat di akunmu sendiri kini tersimpan di server dan terlihat oleh orang lain.
- Aturan database tidak berubah.

## 3.2.3 - Obrolan masuk otomatis dengan akun LALASI
- **Tanpa login kedua**: Dengar Bersama dan obrolan memakai akun LALASI yang sedang aktif. Tidak ada lagi layar masuk/daftar obrolan; kirim pesan dan dengar bersama langsung bisa dipakai.
- Pertama kali dibuka, akun obrolan dibuat otomatis dari nama profil LALASI (username diberi angka bila sudah dipakai) dengan sandi acak yang disimpan terenkripsi di `ChatCredentialVault`. Berikutnya masuk dari vault; ganti akun LALASI ikut mengganti akun obrolan.
- Bila koneksi gagal, muncul layar "Obrolan belum tersambung" dengan tombol Coba lagi; tidak dibuat akun kedua. Form masuk lama tetap ada sebagai cadangan ("Pakai akun obrolan yang sudah ada").
- Tombol "Keluar dari akun" di pengaturan obrolan dihapus; keluar dari obrolan mengikuti keluar dari akun LALASI.
- Aturan database tidak berubah; tidak perlu mempublikasikan ulang `firebase/database.rules.json`.

## 3.2.2 - Foto profil sinkron di anggota dan pesan
- Lihat catatan "Foto profil sinkron" di 3.2.1 di bawah; versi ini hanya menaikkan nomor versi agar bisa dipasang di atas 3.2.1.

## 3.2.1 - Dengar Bersama jadi satu halaman, pencarian pengguna, kirim ke LALASI CHAT
- **Satu halaman**: Obrolan dan Pengguna tidak lagi halaman terpisah. Dengar Bersama memuat lagu yang sedang diputar, semua obrolan (LALASI CHAT, pribadi, grup) dengan tombol sesi Mulai / Gabung / Buka di tiap baris, kolom cari, filter (Semua, Belum dibaca, Grup, Pengguna), daftar pengguna, tombol grup baru / gabung kode / chat pribadi dan pengaturan akun obrolan.
- Panel **Dengar Bersama** di Profil tanpa teks keterangan, setinggi baris kartu lain (60 dp), ikon, judul, dan panah.
- Tipografi dan ukuran tombol dirapikan di halaman itu: judul 22, nama baris 15, keterangan 13, tombol 12-13; tombol ikon 40 dp, chip 32 dp, tombol sesi 30 dp.
- **Pencarian pengguna**: username yang benar kini selalu ketemu. Hasil digabung dari halaman pertama akun, pembacaan ulang bila kosong (akun baru tidak tertahan cache 30 dtk), pencarian awalan username dan nama tampilan di server, dan indeks username persis (akun yang profil publiknya hilang tetap ketemu). Akunmu sendiri ikut tampil dengan tanda "Kamu" (tanpa tombol kirim pesan).
- **LALASI CHAT**: pesan yang gagal terkirim tidak lagi hilang diam-diam. Teks tetap di kotak pesan dan muncul alasannya. Bila server menolak, aplikasi menyebut bahwa aturan database perlu dipublikasikan ulang.
- **Foto profil sinkron**: foto di daftar anggota (LALASI CHAT dan grup), di samping setiap pesan (milikmu di kanan, orang lain di kiri, juga di chat pribadi), dan di daftar pengguna kini selalu foto dari Pengaturan profil. Fotomu sendiri diambil langsung dari Pengaturan profil (langsung berubah tanpa menunggu server); foto orang lain mengikuti profil mereka secara langsung. Membuka Profil menyambungkan sesi chat, jadi foto baru terkirim ke server saat diganti.
- **Wajib**: tempel ulang `firebase/database.rules.json` ke Firebase Console (Realtime Database > Rules > Publish). Versi ini menambah indeks `displayName`, dan tanpa aturan terbaru LALASI CHAT tidak bisa membaca atau mengirim pesan.

## 3.2.0 - LALASI CHAT (obrolan global)
- Obrolan baru **LALASI CHAT** di daftar Obrolan (selalu paling atas, ikon globe): satu ruang untuk semua pengguna LALASI. Tampilan dan sistemnya sama seperti obrolan grup (nama pengirim, balasan, reaksi, bagikan lagu, hapus pesan sendiri), tetapi tanpa tombol keluar, tanpa admin, dan tanpa kode grup.
- Info LALASI CHAT: daftar anggota dengan kolom cari. Ketuk anggota untuk melihat profil lalu **Kirim pesan** (chat pribadi). Pengirim di dalam obrolan juga bisa diketuk.
- Tema obrolan kini pribadi di **semua** obrolan (LALASI CHAT, chat pribadi, dan grup): disimpan di ponsel tiap akun per ruang, tidak dikirim ke server, dan tidak ada lagi pesan "mengganti tema obrolan" untuk orang lain. Ruang yang belum pernah kamu beri tema tetap tampil seperti sebelumnya.
- Akun otomatis menjadi anggota saat membuka Obrolan (`globalMembers/<uid>`). Tidak ada tanda terbaca dan tidak ada indikator mengetik di ruang global; Dengar Bersama tidak tersedia di sana.
- Profil: panel Dengar Bersama dan Obrolan disatukan menjadi satu panel panjang **Dengar Bersama**. Obrolan (LALASI CHAT, pribadi, grup) dibuka dari kartu di halaman Dengar Bersama.
- Profil: Pengaturan dirapikan menjadi tiga kartu panjang berlabel (Pemutar, Tampilan & Data, Lanjutan) dengan baris dan garis pemisah yang sama seperti kartu Akun & aplikasi, menggantikan kisi dua kolom.
- **Wajib**: tempel ulang `firebase/database.rules.json` ke Firebase Console (Realtime Database > Rules > Publish). Tanpa itu LALASI CHAT tidak bisa membaca atau mengirim pesan.

## 3.1.0 - Ganti akun yang sebenarnya, pemutar dan widget dirapikan
- Ganti akun kini benar-benar berganti: tiap akun punya library, playlist, recap, riwayat putar, pencarian, antrean, sampul playlist dan antrean scrobble sendiri (`AccountData.kt`). Akun baru mulai dari kosong; akun yang pernah login kembali persis seperti saat ditinggalkan. Data dipindah saat aplikasi dimuat ulang (sebelum database dibuka), jadi tidak ada file yang ditukar saat dipakai. Google lain yang masuk tidak mewarisi data Google sebelumnya (disimpan terpisah). "Keluar ke Welcome" menyimpan datanya dan membuka Welcome yang kosong.
- Pemutar LALASI iOS: label format (OPUS) dihapus; bilah progres dipendekkan dan waktu menempel tepat di bawahnya, rata dengan ujung bilah.
- Pengaturan Lirik: "Terjemahan dari YouTube" dan "Sinkronkan lirik dengan video musik" kini saklar langsung, bukan tautan ke halaman lain. Sama untuk "Sembunyikan bar atas/bawah" di Perilaku aplikasi.
- Gaya widget: judul ganda dihapus, tipografi halaman dan editor memakai Inter seperti bagian lain, tombol terbaca di tema Terang. Frost kini jujur: 0% = cover tanpa blur, dan blur di widget sama dengan pratinjau editor (radius mengikuti ukuran gambar, bukan batas piksel tetap). Nilai Frost lama dikonversi sekali agar tampilan widget yang sudah ada tidak berubah.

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
