# Cerdas Dabetes — Aplikasi Web Petugas & Admin Kesehatan

Folder `web-admin/` adalah **aplikasi web terpisah khusus Petugas / Admin Kesehatan** yang terhubung langsung ke database Cloud Firestore yang sama dengan **Aplikasi Android Pasien Cerdas Dabetes**.

## Arsitektur Pemisahan Akses
- **Aplikasi Android (`app/`)**: 100% khusus **Pasien** (profil awal baca-saja dari petugas, cek gula darah mandiri standar WHO/Kemenkes, jadwal & alarm pop-up layar penuh, sinkronisasi real-time). Tidak ada menu, kode, atau rute petugas/admin di dalam APK Android.
- **Aplikasi Web (`web-admin/`)**: Khusus **Petugas / Admin Kesehatan** (input/edit profil awal pasien & laboratorium standar WHO, pemantauan jarak jauh real-time, umpan balik medis, dan manajemen daftar petugas oleh Admin Utama).
- **Keamanan Backend (`firestore.rules`)**: Meskipun pasien mencoba masuk ke aplikasi web dengan akun Google-nya, akses langsung ditolak di antarmuka dan di level aturan Firestore (`isAuthorizedOfficer()`).

## Konfigurasi Proyek Bersama
- **Firebase Project ID**: `gen-lang-client-0846516017`
- **Firestore Database ID**: `ai-studio-android-cerdasda-62fca049-a395-47ed-98b3-f340e9ab7668`
- **Admin Utama**: `caturwisnu13@gmail.com`

## Cara Menjalankan & Deploy ke Firebase Hosting
1. Buka **Firebase Console** pada proyek `gen-lang-client-0846516017` -> **Project Settings** -> **Your apps** -> **Add app (Web `</>`)**.
2. Pastikan **Authentication -> Sign-in method -> Google** aktif dan domain hosting Anda terdaftar di **Authorized domains**.
3. Salin `web-admin/firebase-config.example.js` menjadi `web-admin/firebase-config.js`, lalu isi `apiKey` dan `appId` dari konfigurasi Web App tersebut (atau masukkan langsung melalui layar konfigurasi awal saat membuka `index.html`).
4. Deploy ke Firebase Hosting (sudah dikonfigurasi di `firebase.json`):
   ```bash
   firebase deploy --only hosting
   ```
5. Masuk menggunakan akun Google Admin Utama (`caturwisnu13@gmail.com`) untuk mulai mendaftarkan pasien atau menambahkan UID petugas kesehatan lain melalui tab **Kelola Petugas**.
