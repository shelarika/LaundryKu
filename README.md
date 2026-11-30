# 🧺 LaundryKu

Aplikasi Android untuk **mencatat order laundry** dan **mengingatkan cucian yang sudah waktunya selesai**.

| | |
|---|---|
| **Nama** | Shela Rika |
| **NIM** | 240170032 |
| **Program studi** | Teknik Informatika, Universitas Malikussaleh |
| **Mata kuliah** | Mobile Programming (UAS, proyek individu) |
| **Topik** | Pencatatan order dan pengingat cucian selesai |
| **Download APK** | [app-release.apk (v1.0)](https://github.com/shelarika/LaundryKu/releases/download/v1.0/app-release.apk) |
| **Halaman rilis** | [GitHub Releases](https://github.com/shelarika/LaundryKu/releases) |

## Cara memasang APK

1. Buka link **Download APK** di atas lewat HP Android (versi 7.0 ke atas).
2. Buka file yang terunduh. Jika diminta, izinkan pemasangan dari sumber ini ("Install unknown apps").
3. Buka LaundryKu, buat akun lewat layar registrasi, lalu mulai mencatat order.

## Fitur

| Fitur | Keterangan |
|---|---|
| Autentikasi | Registrasi, login, sesi tersimpan, logout, dan lupa kata sandi (Firebase Authentication) |
| CRUD order | Tambah, lihat (RecyclerView), ubah, dan hapus dengan dialog konfirmasi. Data tersimpan di Cloud Firestore |
| Pencarian dan filter | Cari berdasarkan nama atau nomor HP, filter status (Diproses, Selesai, Diambil) |
| Detail dan navigasi | Halaman detail, menu bawah (Beranda dan Order), tombol Back yang wajar |
| Notifikasi | Pengingat lokal terjadwal (WorkManager) saat estimasi cucian selesai, dengan izin runtime |
| Tampilan | Material Design 3 bertema pink dan mint, dengan loading, empty, dan error state |
| Validasi dan stabilitas | Semua form tervalidasi, pesan jelas saat tanpa internet |

Fitur tambahan: kartu ringkasan (jumlah order dan omzet bulan ini), geser kartu untuk hapus dengan tombol Urungkan, telepon dan WhatsApp pelanggan, bagikan nota, serta suara pada notifikasi dan perubahan status.

## Teknologi

- Kotlin, XML, dan Material Design 3
- Arsitektur MVVM sederhana (ViewModel + Repository), LiveData
- Firebase Authentication dan Cloud Firestore
- WorkManager untuk pengingat terjadwal
- Android minimum SDK 24

## Struktur data (Firestore)

Koleksi **orders**, satu dokumen per order:

| Atribut | Tipe | Keterangan |
|---|---|---|
| namaPelanggan | String | Nama pelanggan |
| noHp | String | Nomor HP pelanggan |
| layanan | String | Kiloan, Satuan, atau Express |
| berat | Number | Berat (kg) atau jumlah (pcs) |
| harga | Number | Total harga, dihitung otomatis dari tarif |
| tanggalMasuk | Number | Waktu order dibuat (milidetik) |
| estimasiSelesai | Number | Perkiraan cucian selesai (milidetik) |
| status | String | Diproses, Selesai, atau Diambil |
| userId | String | UID pemilik order |

Aturan keamanan Firestore memastikan setiap pengguna hanya dapat membaca, mengubah, dan menghapus order miliknya sendiri, serta memvalidasi isi data yang disimpan.

## Struktur proyek

- `auth` : login, registrasi, dan ViewModel autentikasi
- `home` : tab Beranda (barang yang diterima, layanan, info toko)
- `orders` : tab Order, form, detail, ViewModel, dan adapter
- `data` : model Order dan OrderRepository (akses Firestore)
- `reminder` : penjadwalan pengingat dan notifikasi
- `util` : fungsi bantu (jaringan, suara, pesan)

## Cara menjalankan dari kode

1. Clone repository ini, lalu buka di Android Studio.
2. Tunggu Gradle selesai melakukan sinkronisasi.
3. Jalankan di emulator atau perangkat Android (Android 7.0 ke atas).
4. Buat akun lewat layar registrasi, lalu mulai mencatat order.

File konfigurasi Firebase (`google-services.json`) sudah disertakan. Kunci tanda tangan APK tidak disertakan di repository ini demi keamanan.

## Catatan

Aplikasi ini memerlukan koneksi internet karena data disimpan di Firebase.