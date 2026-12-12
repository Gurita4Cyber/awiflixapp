# <img src="logo.png" width="34" align="middle" alt="Logo AwiFlix"> AwiFlix

AwiFlix adalah aplikasi pemutar media berbasis ekstensi untuk Android dan Android TV,
dikembangkan oleh Mang Awi.

> **Peringatan:** Aplikasi ini tidak menyediakan sumber video
> apa pun secara bawaan. Fungsionalitas ditambah lewat ekstensi/repository yang dipasang
> sendiri oleh pengguna. AwiFlix tidak menampung konten apa pun dan tidak bertanggung
> jawab atas ekstensi pihak ketiga.

## ☕ Dukung Pemeliharaan & Pengembangan (Donasi)

AwiFlix dikembangkan dan dirawat oleh Mang Awi di waktu luang. Kalau aplikasi ini
bermanfaat buat kamu dan mau mendukung pemeliharaan serta pengembangannya biar terus
update, kamu bisa traktir Mang Awi kopi lewat Saweria. Dukungan sekecil apa pun sangat
berarti dan bikin makin semangat ngembangin AwiFlix. Terima kasih banyak! 🙏

[![Saweria - Dukung Kopi](https://img.shields.io/badge/SAWERIA-%E2%98%95%20DUKUNG%20KOPI-FFA726?style=for-the-badge&labelColor=555555)](https://saweria.co/mangawi)

## ⬇️ Download

APK siap install: **AwiFlix-v1.2.0.apk** (di halaman [Releases](https://github.com/Gurita4Cyber/awiflixapp/releases/latest)).

- Package: `id.mangawi.awiflix`
- Versi: 1.2.0
- Min. Android: 6.0 (API 23)
- Universal: arm64-v8a, armeabi-v7a, x86, x86_64

## 🚀 Cara Pemasangan Extension

AwiFlix adalah aplikasi pemutar (player), jadi konten ditambah lewat extension yang
kamu pasang sendiri. Caranya:

1. Buka **AwiFlix**, masuk ke **Pengaturan (Settings)** → **Extensions**.
2. Ketuk **Add repository**, lalu tempel **URL repository** extension yang kamu punya
   dan simpan.
3. Setelah repository ditambahkan, daftar extension akan muncul. Ketuk ikon
   **download/install** pada extension yang mau kamu pasang.
4. Tunggu sampai selesai, extension yang terpasang akan muncul di halaman utama dan
   pencarian. Tinggal pilih sumbernya dan mulai nonton.

Cara lain: unduh file extension berformat **.cs3**, lalu buka file tersebut dengan
AwiFlix untuk memasangnya langsung.

> Extension adalah buatan pihak ketiga. AwiFlix dan Mang Awi tidak menyediakan,
> menampung, dan tidak bertanggung jawab atas extension maupun konten yang diakses
> melaluinya.

## 🐛 Laporan Gangguan & Permintaan Pembaruan

Jika Anda menemukan link video tidak dapat diputar, episode tidak muncul, atau ingin
merequest penambahan penyedia streaming baru:

👉 [Klik di sini untuk membuat Laporan di GitHub Issues](https://github.com/Gurita4Cyber/awiflixapp/issues/new/choose)

Mohon gunakan formulir yang telah disediakan agar tim pengembang dapat memproses
perbaikan secara cepat.

## 🛠️ Build dari source

Butuh JDK 17 dan Android SDK (platform 37, build-tools 36).

```bash
./gradlew :app:assembleStableRelease
```

Build rilis ditandatangani memakai `keystore.properties` di folder di atas root proyek
(lihat `app/build.gradle.kts`). File keystore tidak disertakan di repo ini.

## 📄 Lisensi

Kode sumber dilisensikan di bawah **GNU General Public License v3.0** — lihat file `LICENSE`.
