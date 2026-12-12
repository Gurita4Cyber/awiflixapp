# AwiFlix

AwiFlix adalah aplikasi pemutar media berbasis ekstensi untuk Android dan Android TV,
dikembangkan oleh Mang Awi.

> **Peringatan:** Aplikasi ini tidak menyediakan sumber video
> apa pun secara bawaan. Fungsionalitas ditambah lewat ekstensi/repository yang dipasang
> sendiri oleh pengguna. AwiFlix tidak menampung konten apa pun dan tidak bertanggung
> jawab atas ekstensi pihak ketiga.

## Download

APK siap install: **AwiFlix-v1.1.0.apk** (di root repo ini / halaman Releases).

- Package: `id.mangawi.awiflix`
- Versi: 1.1.0
- Min. Android: 6.0 (API 23)
- Universal: arm64-v8a, armeabi-v7a, x86, x86_64

## Build dari source

Butuh JDK 17 dan Android SDK (platform 37, build-tools 36).

```bash
./gradlew :app:assembleStableRelease
```

Build rilis ditandatangani memakai `keystore.properties` di folder di atas root proyek
(lihat `app/build.gradle.kts`). File keystore tidak disertakan di repo ini.

## Lisensi

Kode sumber dilisensikan di bawah **GNU General Public License v3.0** — lihat file `LICENSE`.
