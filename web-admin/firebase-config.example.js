/**
 * Salin file ini menjadi `firebase-config.js` di folder `web-admin/`
 * lalu isi `apiKey` dan `appId` dari Firebase Console:
 * Project Settings -> Your apps -> Add app (Web) pada project `gen-lang-client-0846516017`.
 *
 * CATATAN KEAMANAN:
 * Jangan commit `firebase-config.js` ke repositori publik jika mengandung kredensial proyek pribadi.
 */
export const FIREBASE_WEB_CONFIG = {
  apiKey: "YOUR_FIREBASE_WEB_API_KEY",
  authDomain: "gen-lang-client-0846516017.firebaseapp.com",
  projectId: "gen-lang-client-0846516017",
  storageBucket: "gen-lang-client-0846516017.firebasestorage.app",
  messagingSenderId: "374947240868",
  appId: "YOUR_FIREBASE_WEB_APP_ID"
};

/**
 * WAJIB: Database Firestore bernama yang sama persis dengan Aplikasi Android Pasien Cerdas Dabetes.
 */
export const FIRESTORE_DATABASE_ID =
  "ai-studio-android-cerdasda-62fca049-a395-47ed-98b3-f340e9ab7668";

/**
 * Email Admin Utama yang memiliki hak mengelola daftar petugas di koleksi `/officers`.
 */
export const PRIMARY_ADMIN_EMAIL = "caturwisnu13@gmail.com";
