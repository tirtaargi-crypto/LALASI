# LALASI chat server

Server kecil untuk Obrolan + Dengar Bersama. Tanpa server, aplikasi tetap jalan secara lokal; dengan server, grup dan sesi dengar bersama tersinkron antar HP.

```
npm install
node server.js           # PORT=8080 bawaan
```

Di aplikasi: Obrolan > ikon roda gigi > Alamat server, isi `ws://IP-komputer:8080` (satu Wi-Fi) atau `wss://domain-kamu`.
Server butuh WebSocket persisten (Render, Railway, Fly.io, VPS, atau Termux). Vercel tidak mendukung WebSocket.

Aturan admin (ganti nama, jadikan admin, keluarkan anggota, mode hanya-admin-kirim) dijalankan di server, jadi tidak bisa dilewati dari aplikasi.
Data tersimpan di `data.json` (ubah dengan env `DATA_FILE`).
