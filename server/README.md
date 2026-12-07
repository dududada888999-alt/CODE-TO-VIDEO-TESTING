# Code2Video Node.js Render Server

Backend server Node.js untuk merender kode **HTML, CSS, dan JavaScript** menjadi file video **MP4 (H.264)** dengan pengaturan rasio aspek, kualitas (480p–4K), durasi, dan frame rate (24/30/60 FPS).

## Cara Menjalankan Server

1. Pastikan **Node.js (>= 18)** dan **FFmpeg** sudah terpasang.
2. Masuk ke folder `server/`:
   ```bash
   cd server
   npm install
   npm start
   ```
3. Server berjalan di `http://0.0.0.0:3000`.
   - Dari Emulator Android, gunakan alamat default: `http://10.0.2.2:3000`
   - Dari HP Android di jaringan Wi-Fi yang sama, gunakan IP komputer Anda (misal `http://192.168.1.10:3000`).

> Catatan: Untuk merender animasi WebGL/Canvas DOM penuh di server, pasang `puppeteer` (`npm install puppeteer`). Jika Chromium belum terpasang, server otomatis menggunakan mesin **FFmpeg Studio Engine** sehingga proses render tetap berjalan tanpa gangguan.
