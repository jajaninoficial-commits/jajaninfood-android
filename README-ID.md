# JAJANINfood Android Starter

Proyek awal Android yang membuka website resmi JAJANINfood melalui WebView.

## Build APK lewat GitHub Actions (HP Android juga bisa)

1. Ekstrak ZIP ini.
2. Buat repository baru di GitHub, misalnya `jajaninfood-android`.
3. Unggah seluruh isi folder proyek ini ke repository (bukan folder ZIP-nya).
4. Buka tab **Actions** dan jalankan workflow **Build JAJANINfood APK**.
5. Setelah selesai, buka hasil run workflow dan unduh artifact `JAJANINfood-debug-APK`.
6. Ekstrak artifact untuk memperoleh `app-debug.apk`.

## Catatan penting

- APK ini adalah build debug untuk uji coba internal, belum APK rilis bertanda tangan.
- Aplikasi memuat `https://jajaninfood.my.id/`; perubahan website tetap diperbarui melalui hosting seperti biasa.
- Upload foto/file dari halaman web didukung melalui pemilih file Android.
- Lokasi hanya diminta ketika halaman website memintanya; pengguna tetap harus memberi izin.
- Tautan di luar domain JAJANINfood dibuka melalui browser/aplikasi yang sesuai.
- Sebelum rilis publik, perlu konfigurasi signing key yang disimpan aman di GitHub Secrets, pengujian menyeluruh, ikon resmi, dan kebijakan privasi.
- Jangan memasukkan password, service-role key, atau rahasia Supabase ke repository.
