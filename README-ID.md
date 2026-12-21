# JAJANINfood Android

Aplikasi Android JAJANINfood menggunakan WebView sebagai pintu masuk ke platform utama di `https://jajaninfood.my.id/`. Dengan cara ini pelanggan, mitra, katalog, checkout, pesanan, dan data tetap menggunakan platform/backend yang sama—tidak dibuat database Android terpisah.

## Sumber platform
Arsip acuan pekerjaan: `JAJANINfood_CHECKOUT_ALAMAT_UTAMA_SAJA.zip`. Aplikasi Android saat ini memuat domain resmi agar data dan transaksi tetap terpusat. Konten ZIP harus diterbitkan pada hosting resmi terlebih dahulu sebelum tampil di aplikasi; build Android tidak mengubah deployment website secara otomatis.

## Fitur Android
- WebView layar penuh dengan indikator pemuatan.
- Izin lokasi diminta saat halaman JAJANINfood membutuhkan GPS.
- Pemilih file Android untuk unggah foto/dokumen.
- Tautan eksternal (misalnya Google Maps/WhatsApp) dibuka di aplikasi yang sesuai.
- Tombol kembali mengikuti riwayat halaman.
- HTTPS saja; akses file lokal dan mixed content dibatasi.
- Minimum Android 6.0 (API 23), tetap perlu pengujian pada perangkat nyata.

## Build APK uji coba
Workflow GitHub Actions: **Build JAJANINfood APK**.
1. Buka tab Actions pada repository.
2. Pilih run terbaru yang berhasil.
3. Unduh artifact `JAJANINfood-debug-APK`.
4. Ekstrak ZIP artifact dan pasang `app-debug.apk` pada perangkat uji.

APK debug belum untuk distribusi Play Store. Rilis publik memerlukan signing key release yang disimpan sebagai GitHub Secrets, pengujian perangkat, ikon final, kebijakan privasi, dan konfigurasi listing Play Store.

Jangan pernah memasukkan password, Supabase service-role key, atau rahasia server ke repository.


## Aturan operasional mitra (pembaruan 21 Desember 2026)
- Kontrol BUKA/TUTUP TOKO hanya tersedia di APK mitra melalui panel Android; website ditujukan untuk pengguna/pembeli dan tidak menampilkan kontrol status toko.
- Panel mengambang Android tetap menyediakan kontrol status toko dan membaca/menulis status melalui RPC Supabase `seller_set_store_open`.
- Saat APK memuat website resmi, proses Logout mitra memeriksa seluruh toko milik akun. Jika masih ada toko berstatus ON atau status tidak dapat diverifikasi, Logout dibatalkan. Website di browser tidak menerapkan pembatasan native tersebut.
- Penutupan toko tetap ditolak oleh Supabase selama masih ada pesanan aktif.
