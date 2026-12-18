# GearHub
GearHub adalah aplikasi peer-to-peer (P2P) untuk menyewa dan menyewakan perlengkapan kamera, lensa, audio, dan lighting bagi mahasiswa, freelancer, dan content creator yang membutuhkan peralatan tanpa harus membelinya. Aplikasi ini memiliki fitur login dan daftar, beranda, pencarian dan filter gear, pemilihan lokasi, detail gear, pengajuan sewa, pembayaran, serta ringkasan transaksi.

![Alur navigasi dan state GearHub](docs/gearhub-flow.gif)

*Diagram alur navigasi GearHub (dibuat dengan [Archify](https://github.com/tt-a1i/archify)). Garis hijau adalah alur utama penyewaan beserta argumen yang dikirim antar layar, garis putus-putus adalah cabang atau kembali ke layar sebelumnya, dan kotak hijau adalah ViewModel yang memegang state. Versi interaktif: [docs/gearhub-flow.html](docs/gearhub-flow.html), buka di browser.*

## Alur Utama Aplikasi
Login → Beranda → Pencarian (filter kategori) → Detail Gear → Ajukan Sewa → Pembayaran → Sukses → kembali ke Beranda.

Akun demo untuk login:
- Email: `jane.doe@student.umn.ac.id`
- Password: `password123`

## Pemenuhan Ketentuan UAS
| Ketentuan | Implementasi di GearHub | Lokasi kode |
|---|---|---|
| A1 Fitur lengkap | Semua layar memakai data Room/Supabase; tidak ada layar yang hanya berisi data dummy. Daftar area layanan dan metode pembayaran adalah data referensi aplikasi | `data/reference/ServiceAreas.kt`, `data/repository/PaymentMethodRepository.kt` |
| A2 Fitur native + izin | GPS lokasi pickup, kamera foto kondisi gear, OCR KTM (ML Kit), pemindai QR serah-terima, dan notifikasi deposit. Izin diminta saat runtime lengkap dengan penanganan jika ditolak | `util/GPSHelper.kt`, `ui/screens/location/`, `ui/screens/condition/ConditionScreen.kt`, `ui/screens/verification/KTMVerificationScreen.kt`, `ui/components/PickupQr.kt`, `util/DepositNotifier.kt` |
| A3 CRUD database online | Supabase Postgres (gear, rental, booking, review) dengan RLS: hanya pemilik baris yang bisa mengubah atau menghapus | `data/remote/SupabaseRemoteDataSource.kt`, `supabase/migrations/` |
| A4 Offline-first | Room sebagai single source of truth, CRUD offline masuk antrean `PENDING_UPSERT`/`PENDING_DELETE`, sinkronisasi otomatis via WorkManager, anti-duplikasi `client_id`, LWW + tombstone, dan `SyncStatusChip`. Daftar *Gear disewa* milik owner di-cache di Room (`incoming_rentals`) sehingga tetap tampil saat offline | `data/sync/`, `data/local/`, `ui/components/SyncStatusChip.kt` |
| A5 MVVM | Setiap layar punya ViewModel dengan `StateFlow` UI state; repository memisahkan Room dan Supabase; DI manual lewat `AppContainer` | `ui/screens/*/*ViewModel.kt`, `data/repository/`, `di/AppContainer.kt` |
| A6 Autentikasi & sesi | Supabase Auth email/password; sesi tersimpan sehingga pengguna tetap masuk setelah aplikasi ditutup; logout membersihkan data lokal | `data/repository/AuthRepository.kt`, `ui/screens/auth/AuthViewModel.kt` |
| A7 Material 3 + state UI | Tema M3 custom, skeleton saat loading, empty state, dan pesan error | `ui/theme/`, `ui/components/Skeleton.kt`, `ui/components/EmptyStateView.kt` |

Bukti otomatis: `sh gradlew testDebugUnitTest` (termasuk `RepeatedSyncIdempotencyTest` yang memastikan sinkronisasi berulang tidak membuat baris duplikat).

## Pemenuhan Ketentuan UTS
| Ketentuan | Implementasi di GearHub | Lokasi kode |
|---|---|---|
| Minimal 5 layar | 9 layar: Login, Daftar, Beranda, Pilih Lokasi, Pencarian, Detail Gear, Ajukan Sewa, Pembayaran, Sukses | `ui/screens/` |
| Layar List | Pencarian: daftar gear dengan pencarian teks dan filter kategori | `ui/screens/search/SearchScreen.kt` |
| Layar Detail | Detail Gear: galeri foto, spesifikasi, isi paket, kalender ketersediaan | `ui/screens/detail/GearDetailScreen.kt` |
| Layar Form/Input | Ajukan Sewa (tanggal pickup/return dan nomor telepon), serta Login dan Daftar | `ui/screens/rent/`, `ui/screens/auth/` |
| Layar UI fitur native (mockup) | Pilih Lokasi: tampilan peta/GPS berupa mockup, tanpa akses GPS sungguhan | `ui/screens/location/LocationScreen.kt` |
| Layar bebas | Pembayaran dan halaman Sukses dengan ringkasan transaksi | `ui/screens/payment/` |
| Custom Material 3 theme | Color scheme sendiri (biru `#005596` dan kuning `#F5C542`), font Rethink Sans untuk seluruh skala tipografi, shape system custom | `ui/theme/Color.kt`, `Type.kt`, `Shape.kt`, `Theme.kt` |
| State management | `remember`/`rememberSaveable` + `mutableStateOf` untuk input, filter, dan loading; `AuthViewModel`, `RentViewModel` (`RentUiState`), dan `PaymentViewModel` untuk state antar layar | `ui/screens/*` |
| Navigation + argumen | `NavHost`/`NavController` di `AppNavGraph.kt`. Argumen: `gearId` (List → Detail → Sewa), `category` (Beranda → Pencarian), `pickup`/`returnDate` (Sewa → Pembayaran), `methodId` (Pembayaran → Sukses) | `navigation/AppNavGraph.kt`, `navigation/Routes.kt` |
| Validasi input | Email: `KeyboardType.Email` + format email kampus `.ac.id`. Nomor telepon: `KeyboardType.Number`, hanya angka, diawali `08`, 10–13 digit. Password minimal 8 karakter. Semua field wajib tidak bisa disubmit kosong dan pesan error tampil langsung di bawah field | `util/AuthValidator.kt`, `util/RentValidator.kt` |
| Dummy data | Data class `Gear`, `Booking`, `User`, `PaymentMethod`. Pada UAS, data dummy diganti data nyata dari Room/Supabase | `data/model/`, `data/reference/` |

## Struktur Project
```
app/src/main/java/org/umn/gearhub/
├── data/
│   ├── model/        # data class: Gear, Booking, User, PaymentMethod, GearCategory
│   ├── local/        # Room: entity, DAO, GearHubDatabase
│   ├── remote/       # Supabase data source dan row DTO
│   ├── repository/   # repository offline-first
│   ├── reference/    # daftar area layanan dan koordinatnya
│   └── sync/         # SyncManager, SyncWorker, ConnectivityObserver, resolusi konflik
├── navigation/       # AppNavGraph (NavHost) dan Routes
├── ui/
│   ├── theme/        # Color, Type, Shape, Theme (Material 3)
│   ├── components/   # GearCard, BottomNavBar, AuthTextField, AvailabilityCalendarDialog
│   └── screens/      # auth, home, location, search, detail, rent, payment
└── util/             # validator, kalkulasi harga, format tanggal dan Rupiah
```

## Cara Menjalankan
1. Buka folder project di Android Studio.
2. Tunggu Gradle sync selesai.
3. Jalankan konfigurasi `app` di emulator atau perangkat Android (minimal Android 8.1, API 27).
4. Untuk membuat APK: `./gradlew assembleDebug`. Hasilnya ada di `app/build/outputs/apk/debug/app-debug.apk`.

## Fitur yang Dikembangkan
- Autentikasi: Login dan registrasi
- Beranda: Menampilkan perlengkapan gear yang tersedia dan informasi lokasi
- Pencarian: Mencari gear dan memfilter berdasarkan kategori
- Detail Gear: Menampilkan informasi gear
- Ajukan Sewa: Memilih tanggal sewa dan melihat ringkasan biaya
- Pembayaran: Memilih metode pembayaran dan melihat ringkasan transaksi
- UI fitur native: Pilih Lokasi untuk menampilkan dan memilih lokasi gear terdekat (di Beranda dan Pencarian)

## Anggota Kelompok
Nama kelompok: **kebetulan berempat**

1. Amanda Aliyah (00000135964)
2. Aisha Reissani Sopyan (00000136172)
3. Kenny Valent Winalda Sembiring (00000136177)
4. Vaurolla Az Zahra (00000139045)

## Pembagian Tugas
1. Amanda Aliyah (00000135964)
- Membuat struktur navigasi aplikasi (NavHost, NavController, dan Routes)
- Mengimplementasikan halaman Login dan Daftar
- Membuat komponen form autentikasi
- Membuat validasi nama, email kampus, dan password
- Mengelola state pengguna melalui AuthViewModel
- Menyiapkan dummy data pengguna

2. Aisha Reissani Sopyan (00000136172)
- Membuat tema aplikasi menggunakan Material 3, meliputi warna, typography, dan shapes
- Mengimplementasikan halaman Beranda
- Membuat komponen GearCard dan BottomNavBar
- Membuat halaman Pilih Lokasi beserta state lokasi terpilih
- Mengelola kategori gear dan helper inisial nama

3. Kenny Valent Winalda Sembiring (00000136177)
- Membuat model dan dummy data gear beserta data booking
- Mengimplementasikan halaman Pencarian dan filter kategori
- Membuat halaman Detail Gear dengan informasi, galeri foto, dan spesifikasi
- Membuat dialog kalender ketersediaan gear
- Mengelola logika ketersediaan tanggal serta helper format tanggal dan Rupiah

4. Vaurolla Az Zahra (00000139045)
- Mengimplementasikan halaman Ajukan Sewa dengan pemilihan tanggal dan input nomor telepon
- Membuat RentViewModel, RentUiState, dan validasi sewa
- Menghitung durasi sewa, biaya layanan, deposit, dan total pembayaran
- Membuat halaman Pembayaran beserta pilihan metode pembayaran
- Mengimplementasikan halaman Sukses dengan ringkasan transaksi
- Menyiapkan dummy data metode pembayaran dan utilitas tanggal

## Sistem Kerja Kelompok
Kelompok membagi tugas berdasarkan fitur dan tanggung jawab masing-masing anggota dengan mengikuti alur pengembangan aplikasi GearHub, mulai dari fondasi aplikasi dan autentikasi, tampilan beranda, pencarian dan detail gear, hingga proses penyewaan dan pembayaran. Setiap anggota bertanggung jawab atas implementasi fitur yang telah dibagi. Integrasi dilakukan dengan menyelaraskan struktur navigasi, model data, dan komponen UI agar seluruh fitur dapat berjalan sebagai satu aplikasi. Kelompok juga melakukan koordinasi dan pengecekan bersama untuk memastikan fitur terintegrasi dengan baik.

## Arsitektur Offline-First & Sinkronisasi (UAS)

### Single Source of Truth (Room + MVVM)
Seluruh tampilan (`HomeScreen`, `SearchScreen`, `GearDetailScreen`, `MyGearsScreen`, `ActivityScreen`, `RentScreen`, `PaymentScreen`, `ConditionScreen`, `AddGearScreen`, dan `KTMVerificationScreen`) membaca data secara reaktif dari **Room (`GearHubDatabase`)** melalui `Flow`/`StateFlow` di ViewModel, bukan langsung dari Supabase. Dependency injection dikelola secara manual melalui `AppContainer` di `GearHubApp`.

### Alur Sinkronisasi Otomatis (`WorkManager`)
1. **Local-first write:** Setiap operasi CRUD utama — tambah/edit/hapus gear di *Gear Saya*, buat sewa baru, cek kondisi (*picked-up*), kembalikan gear, dan batalkan sewa — langsung menulis ke Room dengan `syncState = PENDING_UPSERT` atau `PENDING_DELETE` serta timestamp `updatedAtMillis` (untuk tambah gear offline, foto disalin sementara ke direktori internal aplikasi).
2. **Penjadwalan otomatis:** `SyncManager` menjadwalkan unique work (`gearhub_offline_sync`) di `WorkManager` dengan constraint `NetworkType.CONNECTED` dan `BackoffPolicy.EXPONENTIAL` pada saat aplikasi dibuka, setelah setiap penulisan lokal, dan otomatis saat `ConnectivityObserver` (`ConnectivityManager.NetworkCallback`) mendeteksi koneksi internet kembali.
3. **Push-then-Pull (`SyncWorker`):**
   - **Push:** Mengunggah foto gear yang tertunda ke Supabase Storage, lalu melakukan `upsert` ke Postgrest menggunakan `onConflict = "client_id"` agar percobaan ulang tidak pernah membuat baris duplikat. Baris `PENDING_DELETE` dihapus di server lalu tombstone lokal dibersihkan.
   - **Pull:** Mengambil data terbaru dari Supabase (`gears`, `bookings`, `rentals`) lalu menggabungkannya ke Room.
4. **Indikator status:** Komponen `SyncStatusChip` (tampil di `HomeScreen`, `SearchScreen`, `ActivityScreen`, `ProfileScreen`, dan `GearHubHeader`) menggabungkan status jaringan dari `ConnectivityObserver` dan jumlah antrean pending dari Room (`Tersinkron`, `Tertunda (N)`, `Offline`, `Menyinkronkan...`, atau `Gagal sinkron`).

### Strategi Resolusi Konflik & Deduplikasi
- **Anti-duplikasi:** Setiap gear dan rental baru diberi UUID dari klien (`client_id uuid unique`). Server menerima `upsert` dengan `onConflict = "client_id"`.
- **Last-Write-Wins (LWW):** Saat proses pull menemukan baris yang juga memiliki perubahan lokal tertunda (`PENDING_UPSERT`), timestamp `updated_at` yang lebih baru menjadi pemenang (jika seri, data server dipilih agar klien konvergen).
- **Soft-delete / Tombstone:** Penghapusan baris yang sudah pernah tersinkron menandai baris lokal sebagai `deleted = true` dan `syncState = PENDING_DELETE` (disembunyikan dari query UI) hingga penghapusan di server berhasil. Baris yang dibuat dan dihapus saat offline langsung dihapus secara lokal tanpa menyentuh server.

### Migrasi Database Supabase
Skema server ada di `supabase/migrations/` dan dijalankan berurutan sesuai nama file (dari `20261118000000_init.sql` sampai `20261219000000_rental_reviews.sql`). Terapkan satu file per perintah:

```bash
supabase db query --linked -f supabase/migrations/<nama_file>.sql
```

Jangan pakai `supabase db push`, karena riwayat migrasi project diterapkan manual.

