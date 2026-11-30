# Nex Player

Pemutar video Android modern — Jetpack Compose + Material 3 + ExoPlayer (Media3).
Package: `com.nex.player` • Android 11 (API 30) – Android 16 (API 36) • Tema biru modern.

## Fitur
- Pustaka video per folder / semua video, urut (terbaru, nama, durasi, ukuran), cari, thumbnail, tanda **BARU**, bar progres lanjutan
- Lanjutkan otomatis dari posisi terakhir
- Gestur: geser kiri = kecerahan, geser kanan = volume, geser horizontal = maju/mundur, ketuk 2x kiri/kanan = ±10 detik, ketuk 2x tengah = putar/jeda
- Kecepatan 0.25x–3x, rasio layar (pas / crop / regang), ulangi (mati / satu / semua), ulang A-B, kunci layar, putar layar, Picture-in-Picture
- Pilih track audio & subtitle bawaan, muat file subtitle eksternal (SRT/VTT/ASS/SSA/TTML), ukuran subtitle bisa diatur
- Buka file video dari aplikasi lain (intent `VIEW`) atau lewat menu **Buka file…**

## Build & upload ke GitHub
1. Buat repositori baru di GitHub, lalu upload **seluruh isi folder ini** (termasuk folder `.github`).
2. Push ke branch `main` → tab **Actions** → workflow **Build Nex Player** berjalan otomatis.
3. Unduh `NexPlayer-release.apk` dari **Artifacts** (atau dari **Releases** bila push tag, mis. `v1.0.0`).

Release memakai R8 (minify + shrink resources) dan hanya memuat bahasa id/en agar ukuran APK kecil.
Tanpa secret, workflow membuat keystore otomatis sehingga APK release langsung bisa dipasang.

### Tanda tangan sendiri (opsional)
Tambahkan secret repo: `KEYSTORE_BASE64` (isi file .jks di-base64), `KS_PASS`, `KS_ALIAS`, `KEY_PASS`.

## Build lokal
Butuh JDK 17 + Android SDK 36: `gradle :app:assembleRelease`
