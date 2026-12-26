# App Lock

Pilih aplikasi Android yang ingin dikunci, lalu buka dengan PIN atau biometrik yang tersedia di perangkat. App Lock mengunci kembali aplikasi saat kamu kembali ke layar utama, berpindah aplikasi, atau mematikan layar.

![Layar kunci, keypad PIN, dan pengaturan App Lock pada Redmi, termasuk tampilan dengan ukuran teks 130 persen](docs/screenshots/redmi.png)

## Instal dari kode sumber

Siapkan [JDK 17](https://adoptium.net/temurin/releases/?version=17) dan [Android SDK](https://developer.android.com/tools) dengan Platform 35, Build Tools 35.0.0, serta Platform Tools (`adb`). Android Studio opsional. Atur `ANDROID_HOME` ke lokasi SDK atau tambahkan `sdk.dir` di `local.properties`.

```sh
git clone https://github.com/0alfajar/app-lock.git
cd app-lock
```

Sambungkan perangkat Android 11 atau lebih baru, aktifkan USB debugging, dan setujui permintaan koneksi di ponsel. Pastikan `adb` tersedia di `PATH`.

**Windows (PowerShell)**

```powershell
.\gradlew.bat assembleDebug
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

**macOS atau Linux**

```sh
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Pengaturan awal

1. Buka **App Lock** dan buat PIN 4 angka.
2. Aktifkan layanan **App Lock** di pengaturan **Aksesibilitas** Android.
3. Kembali ke App Lock dan aktifkan sakelar untuk setiap aplikasi yang ingin dikunci.
4. Buka aplikasi yang dipilih, masukkan PIN, lalu kembali ke layar utama. Buka aplikasi itu lagi untuk memastikan layar kunci muncul kembali.

### Biometrik

Buka **Pengaturan** di App Lock dan pilih **Coba sidik jari** atau **Coba biometrik**, sesuai opsi yang ditampilkan. Aktifkan permintaan otomatis jika ingin dialog biometrik muncul saat membuka aplikasi yang dikunci. Pengenalan wajah tersedia jika Android menawarkannya kepada aplikasi. Pada perangkat yang mendukungnya, pengaturan **Izinkan biometrik kelas 2** dapat menambah opsi yang tersedia. PIN tetap bisa digunakan.

### Jika kunci berhenti bekerja di Redmi

Jika App Lock menampilkan **Kunci tidak aktif**, pilih **Sambungkan ulang**, lalu matikan dan aktifkan kembali layanan App Lock di Aksesibilitas. Pada model Xiaomi yang mendukung penguncian aplikasi di latar belakang, buka **Keamanan → Setelan → Tingkatkan kecepatan → Kunci aplikasi** dan aktifkan **App Lock** di sana agar layanan bisa tetap aktif saat menggunakan **Bersihkan semua**.

## Aksesibilitas dan privasi

Layanan Aksesibilitas memantau pergantian jendela untuk mengetahui aplikasi yang sedang dibuka. App Lock menyimpan pilihan aplikasi dan hash PIN di perangkat, menggunakan dialog biometrik Android, dan tidak meminta izin internet. Penguncian bergantung pada layanan Aksesibilitas yang aktif.

## Struktur proyek

| Lokasi | Isi |
| --- | --- |
| `app/src/main/java/id/applock/ui/` | Daftar aplikasi, pengaturan, dan layar PIN. |
| `app/src/main/java/id/applock/core/` | Preferensi, daftar aplikasi terpasang, verifikasi PIN, dan sesi buka kunci. |
| `app/src/main/java/id/applock/gate/` | Layanan Aksesibilitas, deteksi aplikasi aktif, dan tampilan layar kunci. |
| `app/src/main/res/` | Tema, teks, ikon, dan konfigurasi layanan. |
| `docs/screenshots/` | Dokumentasi tampilan di perangkat. |
| `gradle/wrapper/` | Versi Gradle dan konfigurasi wrapper. |

Kode aplikasi ditulis dalam Kotlin dan menggunakan API bawaan Android.
