# FLOW — Codebase Audit Report

**Tanggal Audit:** 2026-12-02  
**Branch:** `fix/audit-and-config`  
**Ruang Lingkup:** `backend/flow-backend/`, `web/`, `android/`, `docker-compose.yml`, `.env.example`, `.gitignore`, `.github/workflows/ci.yml`, dan `scripts/`

Dokumen ini merangkum seluruh temuan audit menyeluruh pada repositori **FLOW — Fleet & Operations Platform**, mencakup bug logika, *race condition*, ketidaksesuaian kontrak API/DTO & RBAC antar *backend–web–android*, serta celah konfigurasi & keamanan. Temuan diurutkan berdasarkan tingkat keparahan: **Critical**, **High**, dan **Medium**.

---

## Ringkasan Eksekutif

| Keparahan | Jumlah | Fokus Utama |
|---|---:|---|
| **Critical** | 6 | Flyway tidak berjalan di Spring Boot 4, celah RBAC WebSocket, format timestamp WS pecah (1970), CI/clone Android rusak tanpa `android.useAndroidX=true`, crash FGS Android 14+, kehilangan data & kebocoran lintas-user pada offline queue Android |
| **High** | 11 | Konflik port Postgres (`5432` vs `5433`) & origin WS lokal, *race condition* booking kendaraan & tabrakan kode trip, transisi status trip `assign` tidak aman, concurrency WebSocket & broadcast sebelum commit DB, mismatch RBAC backend–web–android, admin *self-disable* lockout, fail-fast `prod` & CORS hardcoded, mutasi status kendaraan saat aktif, HTTP 400 vs 403, wipe form/map di Web & bug tracking GPS di Android |
| **Medium** | 7 | Validasi `@Size` DTO vs skema DB, full-table scan di dashboard/drivers, decoding token WS & token di query string, `runBlocking` & `NO_PROXY` di Android OkHttp, `usesCleartextTraffic` & WebView/Splash config, filter `CANCELLED`/dead param Android, healthcheck Docker & cakupan `validate.ps1` |

---

## Critical

### [C-01] Migrasi Flyway Tidak Pernah Berjalan Otomatis di Spring Boot 4.1.1
- **Kategori:** Celah Konfigurasi / Database Migration
- **Lokasi:**
  - `backend/flow-backend/build.gradle.kts` (L35–36)
  - `backend/flow-backend/src/main/resources/application.properties` (L10)
  - `backend/flow-backend/src/main/resources/application-prod.properties` (L5, L8–11)
  - `.env.example` (L7)
- **Detail Masalah:**
  Pada Spring Boot 4.x, auto-configuration dipecah menjadi modul starter terpisah. `build.gradle.kts` hanya mendeklarasikan `org.flywaydb:flyway-core:11.10.0` dan `org.flywaydb:flyway-database-postgresql:11.10.0` **tanpa** `org.springframework.boot:spring-boot-starter-flyway`. Akibatnya `FlywayAutoConfiguration` tidak pernah dimuat, properti `spring.flyway.*` diabaikan secara diam-diam, dan skrip `V1__baseline.sql` serta `V2__trip_location_history.sql` tidak pernah dieksekusi saat aplikasi start.
- **Dampak:**
  Di lokal masalah ini tertutup oleh `JPA_DDL_AUTO=update`. Pada profil `prod` atau staging yang menggunakan `JPA_DDL_AUTO=validate` di atas database PostgreSQL kosong, backend akan **gagal start** (`Schema-validation: missing table [users]`).
- **Rekomendasi Perbaikan:**
  Tambahkan `implementation("org.springframework.boot:spring-boot-starter-flyway")`, aktifkan konfigurasi `spring.flyway.enabled=true` & `spring.flyway.locations=classpath:db/migration` di `application.properties`, ubah default `JPA_DDL_AUTO` ke `validate` (agar selaras dengan Flyway di semua environment), dan verifikasi startup bersih dari database kosong.

### [C-02] Endpoint WebSocket `/ws/ops` Tidak Memeriksa Role (Kebocoran Data Lintas-Driver)
- **Kategori:** Keamanan / Ketidaksesuaian Kontrak RBAC
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/websocket/OpsWebSocketConfig.kt` (L46–63)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/websocket/OpsEventBroadcaster.kt` (L32–60)
  - `web/app.js` (L213, L2406–2436)
- **Detail Masalah:**
  `AuthHandshakeInterceptor.beforeHandshake` hanya memvalidasi bahwa JWT valid dan `user.enabled == true`, tanpa memeriksa `user.role`. Selanjutnya `OpsEventBroadcaster.broadcast` mengirim semua event `trip.created`, `trip.assigned`, `trip.started`, `trip.completed`, dan `trip.location` ke seluruh sesi yang terhubung.
- **Dampak:**
  Akun dengan role `DRIVER` dapat terhubung ke `/ws/ops` dan memantau seluruh trip dan koordinat GPS realtime milik driver lain — melanggar invarian RBAC bahwa driver hanya boleh mengakses trip miliknya sendiri. Selain itu, `web/app.js` memanggil `connect()` secara tidak bersyarat bahkan ketika user yang login adalah `DRIVER`.
- **Rekomendasi Perbaikan:**
  Batasi handshake `/ws/ops` hanya untuk role operasional (`ADMIN`, `FLEET_MANAGER`, `DISPATCHER`), atau filter event per-sesi untuk `DRIVER` agar hanya menerima trip miliknya (`driverUsername == session.username`). Untuk konsistensi keamanan Fase 1, izinkan `DRIVER` hanya menerima event trip miliknya (atau tolak `DRIVER` di `/ws/ops` dan nonaktifkan `connect()` di web untuk `DRIVER`). Memfilter per-sesi berdasarkan `role` dan `username` di `OpsEventBroadcaster` menjaga fitur realtime tetap aman sekaligus mengisolasi data driver sepenuhnya.

### [C-03] Ketidaksesuaian Format Timestamp WebSocket (`JacksonConfig` Serialisasi `Instant` sebagai Angka Epoch Detik)
- **Kategori:** Ketidaksesuaian Kontrak API/DTO (Backend–Web)
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/JacksonConfig.kt` (L10–13)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/websocket/OpsEventBroadcaster.kt` (L17, L35–38)
  - `web/app.js` (L503–508, L966–971, L1090–1092, L2536)
- **Detail Masalah:**
  `JacksonConfig` mendaftarkan Jackson 2 `com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules()` **tanpa** menonaktifkan `SerializationFeature.WRITE_DATES_AS_TIMESTAMPS`. Di Spring Boot 4.1.1, controller REST menggunakan Jackson 3 (`tools.jackson`) yang secara default menserialisasi `Instant` menjadi ISO-8601 string (mis. `"2026-12-02T11:25:54Z"`), sedangkan `OpsEventBroadcaster` menyuntikkan Jackson 2 `ObjectMapper` sehingga field `startedAt`, `completedAt`, dan `lastLocationAt` dikirim sebagai angka detik floating-point (mis. `1796210754.123456`).
- **Dampak:**
  Di `web/app.js`, `new Date(1796210754.123456)` menganggap angka tersebut sebagai **milidetik**, sehingga waktu lokasi realtime tampil sebagai **Januari 1970** dan pada `sanitizeTrackingPoints()` titik GPS realtime diurutkan *sebelum* titik historis dari REST API (tahun 2026), menyebabkan marker kendaraan di peta tidak bergerak ke posisi terbaru.
- **Rekomendasi Perbaikan:**
  Nonaktifkan `SerializationFeature.WRITE_DATES_AS_TIMESTAMPS` pada `JacksonConfig` (dan/atau selaraskan `OpsEventBroadcaster` menggunakan ISO-8601 formatter yang identik dengan REST API), serta tambahkan unit test untuk memverifikasi payload JSON `OpsEventBroadcaster` berformat ISO-8601.

### [C-04] Build Android CI & Fresh Clone Gagal Karena `android.useAndroidX=true` Hilang Saat `android/gradle.properties` Tidak Di-track
- **Kategori:** Celah Konfigurasi / CI Build Failure
- **Lokasi:**
  - `android/gradle.properties.example` (L1–4)
  - `.gitignore` (L18)
  - `.github/workflows/ci.yml` (L30–51)
  - `android/gradle.properties` (file lokal *untracked*)
- **Detail Masalah:**
  `android/gradle.properties` sudah dikeluarkan dari Git tracking pada commit `9a4316eb` dan di-ignore di `.gitignore` sesuai aturan *secret hygiene*. Namun properti wajib AndroidX (`android.useAndroidX=true`), `kotlin.code.style=official`, dan `org.gradle.jvmargs` hanya berada di `android/gradle.properties` lokal dan **tidak ada** di `android/gradle.properties.example` maupun di command CI `.github/workflows/ci.yml`.
- **Dampak:**
  Setiap clone baru yang menyalin `android/gradle.properties.example` maupun job `android` di GitHub Actions CI akan langsung gagal dengan error Gradle: `This project uses AndroidX dependencies, but the 'android.useAndroidX' property is not enabled`.
- **Rekomendasi Perbaikan:**
  Lengkapi `android/gradle.properties.example` dengan properti default aman (`org.gradle.jvmargs`, `android.useAndroidX=true`, `kotlin.code.style=official`, komentar `FLOW_API_BASE_URL`), perbarui `.github/workflows/ci.yml` agar menyalin `gradle.properties.example` ke `gradle.properties` (atau meneruskan `-Pandroid.useAndroidX=true`), dan pastikan `android/gradle.properties` tetap untracked di Git.

### [C-05] Crash `SecurityException` pada Foreground Service GPS di Android 14+ (`LocationService`)
- **Kategori:** Bug Logika / Keandalan Lapangan Android
- **Lokasi:**
  - `android/app/src/main/java/com/aldxynnn/flow/core/location/LocationService.kt` (L39–71)
  - `android/app/src/main/AndroidManifest.xml` (L34–37)
- **Detail Masalah:**
  Aplikasi menargetkan `targetSdk = 37` (aturan FGS Android 14+ berlaku ketat). `LocationService.onStartCommand()` memanggil `startForeground(NOTIFICATION_ID, notification)` pada baris 59 **sebelum** memeriksa apakah izin `ACCESS_FINE_LOCATION` atau `ACCESS_COARSE_LOCATION` sudah diberikan (pengecekan baru dilakukan di baris 69 dalam `startLocationUpdates()`), serta tidak menggunakan `ServiceCompat.startForeground(..., ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)`.
- **Dampak:**
  Jika driver belum memberikan izin lokasi (atau mencabutnya di pengaturan sistem) lalu membuka/memulai trip `IN_PROGRESS`, Android melempar `SecurityException` yang langsung memaksa aplikasi *crash*.
- **Rekomendasi Perbaikan:**
  Periksa izin lokasi sebelum memanggil `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_LOCATION)`; jika izin belum diberikan, panggil `stopSelf()` dengan aman dan tangkap `SecurityException` agar aplikasi tidak crash.

### [C-06] Kehilangan Data Antrean Offline & Kebocoran Sesi Lintas-Driver di Android (`SyncWorker`, `ActionQueue`, `logout`)
- **Kategori:** Bug Logika & Race Condition (Offline Queue)
- **Lokasi:**
  - `android/app/src/main/java/com/aldxynnn/flow/core/work/SyncWorker.kt` (L24–62, L68–80)
  - `android/app/src/main/java/com/aldxynnn/flow/core/data/ActionQueue.kt` (L28–43)
  - `android/app/src/main/java/com/aldxynnn/flow/FlowViewModel.kt` (L201, L598–623)
  - `android/app/src/main/java/com/aldxynnn/flow/FlowApp.kt` (L374–380)
- **Detail Masalah:**
  Terdapat 5 bug kritis pada mekanisme offline sync:
  1. **Kehilangan aksi tersisa saat `401` (`SyncWorker.kt:45–50`):** `takeAll()` mengosongkan seluruh antrean di awal. Saat satu aksi terkena `401`, hanya aksi *saat itu* yang dimasukkan ke `failed` lalu `break` — seluruh aksi berikutnya dalam `actions` hilang permanen.
  2. **Kehilangan seluruh batch saat koordinat null (`SyncWorker.kt:35–36`):** `return@withContext Result.failure()` keluar sebelum `restore(failed)` dipanggil, menghapus seluruh antrean.
  3. **Pelanggaran urutan state trip (`SyncWorker.kt:29–55`):** Jika aksi `START` gagal karena `IOException`, loop tetap melanjutkan aksi `LOCATION` dan `COMPLETE` untuk `tripId` yang sama. Jika jaringan pulih di tengah loop, `LOCATION`/`COMPLETE` dikirim sebelum `START`, ditolak server dengan `400`, lalu **di-DROP permanen** oleh `SyncPolicy`.
  4. **Penghapusan jejak GPS offline > 60 detik (`ActionQueue.kt:31`):** Setiap titik GPS baru menghapus semua titik queued berumur > 60 detik, sehingga perjalanan offline berdurasi panjang hanya menyisakan 1 menit terakhir alih-alih 300 titik.
  5. **Kebocoran lintas-driver saat logout (`FlowViewModel.kt:598–623`, `FlowApp.kt:374–380`):** `logout()` tidak menghentikan `LocationService` dan tidak membersihkan `ActionQueue`. Jika Driver A logout lalu Driver B login, `enqueuePendingSync()` mengirim aksi tertunda Driver A memakai token Driver B, sementara `LocationService` masih berjalan di background.
- **Rekomendasi Perbaikan:**
  - Di `SyncWorker`: simpan seluruh sisa aksi saat `401`, skip (jangan `return`) aksi `LOCATION` yang korup, tandai `failedTripIds` agar aksi lanjutan untuk trip yang sama ditunda (`failed += action`) demi menjaga urutan `START -> LOCATION -> COMPLETE`, dan gunakan `ExistingWorkPolicy.APPEND_OR_REPLACE` (atau re-check queue sebelum `Result.success()`).
  - Di `ActionQueue`: hapus filter 60 detik dan cukup pertahankan batas `MAX_LOCATION_POINTS = 300` serta tambahkan fungsi `clear()`.
  - Saat `logout`: hentikan `LocationService`, batalkan WorkManager pending sync, dan panggil `actionQueue.clear()`.

---

## High

### [H-01] Ketidaksesuaian Default Port PostgreSQL (`5432` vs `5433`) & Origin WebSocket Lokal
- **Kategori:** Celah Konfigurasi
- **Lokasi:**
  - `.env.example` (L3, L10)
  - `backend/flow-backend/src/main/resources/application.properties` (L5, L17)
  - `docker-compose.yml` (L10)
  - `scripts/dev.ps1` (L14, L20, L36)
- **Detail Masalah:**
  - `docker-compose.yml` dan `scripts/dev.ps1` menjalankan PostgreSQL di host port **`5433`**, tetapi `.env.example` dan `application.properties` masih memakai default **`5432`**.
  - `scripts/dev.ps1` menjalankan Web Console di `http://localhost:5500`, tetapi `application.properties` dan `.env.example` hanya mengizinkan `http://localhost:8080,http://127.0.0.1:8080` pada `FLOW_WEBSOCKET_ALLOWED_ORIGINS` (dan `dev.ps1` tidak mengeset variabel ini). Akibatnya koneksi WebSocket dari Web Console (`:5500`) **selalu ditolak dengan `403 Forbidden`** saat development lokal.
- **Rekomendasi Perbaikan:**
  Samakan default PostgreSQL host port menjadi **`5433`** di `.env.example`, `application.properties`, `docker-compose.yml`, dan `scripts/dev.ps1`. Tambahkan `http://localhost:5500,http://127.0.0.1:5500,http://localhost:5173,http://127.0.0.1:5173` ke default lokal `FLOW_WEBSOCKET_ALLOWED_ORIGINS` dan ekspor pula di `scripts/dev.ps1`.

### [H-02] Race Condition Double-Booking Kendaraan & Tabrakan Kode Trip di `TripService.create`
- **Kategori:** Race Condition & Bug Logika
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/trip/TripService.kt` (L29–49)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/vehicle/VehicleRepository.kt` (L5–8)
- **Detail Masalah:**
  1. `TripService.create()` membaca `vehicles.findByPlateNumber(...)` tanpa penguncian baris database (`@Lock(LockModeType.PESSIMISTIC_WRITE)`). Dua request konkuren untuk plat yang sama dapat sama-sama lolos cek `vehicle.status == AVAILABLE` dan membuat dua trip aktif untuk satu kendaraan.
  2. Kode trip dibuat dengan `"TRP-${System.currentTimeMillis()}"`, yang rawan bertabrakan pada kolom `trips.code UNIQUE` jika dua trip dibuat dalam milidetik yang sama.
- **Rekomendasi Perbaikan:**
  Tambahkan query ber-lock (`findByPlateNumberForUpdate` dengan `@Lock(LockModeType.PESSIMISTIC_WRITE)`) pada `VehicleRepository` untuk `TripService.create()`, dan tambahkan komponen acak/UUID pendek pada generator kode trip (mis. `TRP-${timestamp}-${randomSuffix}`).

### [H-03] Transisi State Trip Tidak Aman pada `TripService.assign`
- **Kategori:** Bug Logika & Ketidaksesuaian Kontrak Status
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/trip/TripService.kt` (L51–60)
  - `web/app.js` (L1017)
  - `android/app/src/main/java/com/aldxynnn/flow/screens/TripListScreen.kt` (L474–475)
  - `android/app/src/main/java/com/aldxynnn/flow/screens/AdminScreen.kt` (L796)
- **Detail Masalah:**
  `TripService.assign()` hanya melarang `trip.status != TripStatus.COMPLETED`. Akibatnya:
  - Trip berstatus `CANCELLED` bisa di-reassign kembali ke `ASSIGNED` tanpa memverifikasi ketersediaan kendaraan atau mengubah status kendaraan ke `ON_TRIP`.
  - Trip berstatus `IN_PROGRESS` bisa di-reassign dan statusnya di-reset mundur ke `ASSIGNED`, padahal `startedAt` dan koordinat GPS sudah terisi dan driver lama masih menjalankan `LocationService`.
- **Rekomendasi Perbaikan:**
  Batasi `assign()` hanya untuk trip berstatus `TripStatus.ASSIGNED` (`require(trip.status == TripStatus.ASSIGNED)`), dan selaraskan tampilan tombol reassign di Web (`web/app.js`) dan Android (`TripListScreen.kt`, `AdminScreen.kt`) agar hanya tampil untuk status `ASSIGNED`.

### [H-04] Concurrency Bug pada `OpsEventBroadcaster` & Broadcast Event Sebelum Transaksi DB Commit
- **Kategori:** Race Condition
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/websocket/OpsEventBroadcaster.kt` (L22–60)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/trip/TripService.kt` (L48, L59, L70, L82, L102)
- **Detail Masalah:**
  1. `OpsEventBroadcaster` memanggil `session.sendMessage(message)` secara langsung tanpa sinkronisasi (tidak dibungkus `ConcurrentWebSocketSessionDecorator`). Pada Tomcat WebSocket, pengiriman paralel dari beberapa update GPS bersamaan memicu `IllegalStateException: TEXT_FULL_WRITING`, dan sesi yang rusak/tertutup tidak pernah dibersihkan dari set `sessions`.
  2. `TripService` memanggil `broadcaster.broadcast(...)` di dalam blok `@Transactional` **sebelum** transaksi commit. Jika commit gagal/rollback, klien tetap menerima event palsu; jika klien langsung melakukan fetch REST setelah event diterima, klien bisa membaca data lama yang belum ter-commit.
- **Rekomendasi Perbaikan:**
  Bungkus setiap `WebSocketSession` menggunakan `ConcurrentWebSocketSessionDecorator` (atau sinkronisasi per-sesi) dan hapus sesi jika sudah tidak terbuka/gagal kirim. Di `TripService`, kirim broadcast via `TransactionSynchronizationManager.registerSynchronization(afterCommit)` (dengan fallback langsung jika tidak ada sinkronisasi transaksi aktif seperti di unit test Mockito).

### [H-05] Ketidaksesuaian Kontrak RBAC antara Backend, Web Console, dan Android
- **Kategori:** Ketidaksesuaian Kontrak API/RBAC
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/trip/TripController.kt` (L28, L34)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/vehicle/VehicleController.kt` (L14)
  - `web/app.js` (L731, L821)
  - `android/app/src/main/java/com/aldxynnn/flow/screens/TripListScreen.kt` (L49–50, L474)
  - `android/app/src/main/java/com/aldxynnn/flow/screens/AdminScreen.kt` (L1178)
- **Detail Masalah:**
  - **Buat Trip & Kendaraan:** Backend mengizinkan `ADMIN` dan `FLEET_MANAGER`, Android mengizinkan keduanya, tetapi `web/app.js:731` hanya mengecek `me.role === 'FLEET_MANAGER'` sehingga `ADMIN` di Web tidak dapat membuat kendaraan maupun trip.
  - **Reassign Driver:** Backend mengizinkan `ADMIN`, `FLEET_MANAGER`, dan `DISPATCHER`, tetapi `web/app.js:821` hanya mengecek `me.role === 'DISPATCHER'` dan Android `TripListScreen.kt:474` hanya mengecek `role == "DISPATCHER"`.
  - **Buat Role `ADMIN` di Android:** `AdminScreen.kt:1178` menampilkan pilihan role `ADMIN` pada dialog buat user, padahal backend `UserController.create` selalu menolak pembuatan `ADMIN` selama sudah ada admin aktif (sehingga tombol selalu gagal 400).
- **Rekomendasi Perbaikan:**
  Selaraskan pengecekan role di Web (`canCreate = ['ADMIN', 'FLEET_MANAGER'].includes(me.role)`, `canDispatch = ['ADMIN', 'FLEET_MANAGER', 'DISPATCHER'].includes(me.role)`) dan Android (`TripListScreen` izinkan `FLEET_MANAGER` & `DISPATCHER` untuk reassign; selaraskan kebijakan pembuatan `ADMIN` antara backend & UI).

### [H-06] Admin Bisa Menonaktifkan Dirinya Sendiri (Self-Lockout) & Celah Logika `UserController`
- **Kategori:** Bug Logika / Keamanan Operasional
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/auth/UserController.kt` (L18–40)
  - `web/app.js` (L2125–2137)
  - `android/app/src/main/java/com/aldxynnn/flow/screens/AdminScreen.kt` (L652–680)
- **Detail Masalah:**
  1. `PATCH /api/users/{id}/enabled` tidak melarang `ADMIN` menonaktifkan akunnya sendiri maupun menonaktifkan `ADMIN` aktif terakhir, sehingga satu klik salah dapat mengunci seluruh sistem secara permanen.
  2. `UserController.create()` memuat seluruh tabel via `users.findAll()` padahal `UserRepository.countByRoleAndEnabled(Role.ADMIN, true)` sudah tersedia, dan tidak menerapkan proteksi yang konsisten pada `setEnabled(true)` jika ada admin nonaktif.
- **Rekomendasi Perbaikan:**
  Di `UserController.setEnabled()`, tolak permintaan jika `user.username == authentication.name && !request.enabled` atau jika menonaktifkan admin aktif terakhir (`countByRoleAndEnabled(Role.ADMIN, true) <= 1`). Gunakan `countByRoleAndEnabled` di `create()` dan sembunyikan/nonaktifkan tombol *Disable* untuk akun sendiri di Web & Android.

### [H-07] Celah Keamanan Profil `prod`: Bootstrap Admin Tidak Dinonaktifkan, Validasi `JWT_SECRET`, dan CORS Hardcoded
- **Kategori:** Celah Konfigurasi / Keamanan
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/auth/DataSeeder.kt` (L13–33)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/auth/JwtService.kt` (L10–16)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/auth/SecurityConfig.kt` (L75–107)
  - `backend/flow-backend/src/main/resources/application-prod.properties` (L1–15)
- **Detail Masalah:**
  1. `DataSeeder` tidak memiliki `@Profile("!prod")`, sehingga kredensial bootstrap admin statis masih bisa aktif di profil `prod` (melanggar aturan `GEMINI.md`). Selain itu, baris 23 mengecek `users.findByUsername(username)` **sebelum** `.trim()`, lalu menyimpan `username.trim()`.
  2. `JwtService` tidak menolak secret placeholder atau kosong secara eksplisit saat startup di `prod`.
  3. `SecurityConfig.corsConfigurationSource()` meng-hardcode origin localhost (`5500`, `3000`, `8080`) dan tidak membaca properti environment (mis. `FLOW_CORS_ALLOWED_ORIGINS`), sehingga Web Console di domain produksi akan gagal CORS.
- **Rekomendasi Perbaikan:**
  Tambahkan `@Profile("!prod")` pada `DataSeeder` dan rapikan `val normalized = username.trim()`. Tambahkan validasi fail-fast panjang minimal 32 byte & larangan placeholder/blank di `JwtService`. Eksternalisasi `flow.cors.allowed-origins` (`FLOW_CORS_ALLOWED_ORIGINS`) pada `application.properties` dan wajibkan di `application-prod.properties`.

### [H-08] Status Kendaraan Dapat Diubah Menjadi `AVAILABLE`/`MAINTENANCE` Saat Dipakai Trip Aktif
- **Kategori:** Bug Logika
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/vehicle/VehicleController.kt` (L22–28)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/trip/TripRepository.kt` (L5–8)
- **Detail Masalah:**
  `PATCH /api/vehicles/{id}/status` langsung mengubah `v.status = status` tanpa memeriksa apakah kendaraan tersebut sedang dipakai oleh trip berstatus `ASSIGNED` atau `IN_PROGRESS`. Mengubah status menjadi `AVAILABLE` memungkinkan kendaraan yang sedang beroperasi dipesan ulang oleh trip lain.
- **Rekomendasi Perbaikan:**
  Tambahkan `existsByVehiclePlateAndStatusIn(vehiclePlate, listOf(TripStatus.ASSIGNED, TripStatus.IN_PROGRESS))` di `TripRepository`, lalu tolak perubahan status kendaraan keluar dari `ON_TRIP` jika masih terikat pada trip aktif.

### [H-09] Penolakan Akses Kepemilikan Trip Mengembalikan `400 Bad Request` Alih-alih `403 Forbidden` & `DataIntegrityViolationException` Jadi `500`
- **Kategori:** Ketidaksesuaian Kontrak API / Error Handling
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/trip/TripService.kt` (L65, L76, L88, L109)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/common/ApiExceptionHandler.kt` (L11–27)
- **Detail Masalah:**
  1. Saat driver mencoba mengakses/memodifikasi trip milik driver lain, `TripService` memakai `require(trip.driverUsername == username)` yang melempar `IllegalArgumentException` -> HTTP `400 Bad Request` alih-alih `403 Forbidden`.
  2. `ApiExceptionHandler` belum menangani `AccessDeniedException` (dari `@PreAuthorize` maupun cek kepemilikan) dan `DataIntegrityViolationException` (mis. race condition duplicate username/plate), sehingga berisiko mengembalikan `500 Internal Server Error`.
- **Rekomendasi Perbaikan:**
  Lempar `org.springframework.security.access.AccessDeniedException` pada pelanggaran kepemilikan trip di `TripService`, lalu tambahkan handler `AccessDeniedException` (`403`) dan `DataIntegrityViolationException` (`409 Conflict`) di `ApiExceptionHandler`.

### [H-10] Web Console Mereset Form/Peta Saat Event WebSocket Datang, Tidak Membersihkan Cache Saat Logout, dan Hardcode `localhost` API
- **Kategori:** Bug Logika & UX / Race Condition
- **Lokasi:**
  - `web/app.js` (L1, L362–371, L2406–2591)
- **Detail Masalah:**
  1. Di `socket.onmessage` (L2546), setiap event selain `trip.location` memanggil `await load()` yang memanggil `showView(activeView)` — **menghancurkan** form yang sedang diisi user (`createTripForm`, `createVehicleForm`, `createUserForm`) atau menutup tampilan detail peta (`showTrip`) secara tiba-tiba.
  2. Tombol `logout` (L362–371) tidak mengosongkan objek `cache`, sehingga data sensitif (`cache.users`, `cache.drivers`, `cache.vehicles`) dari sesi Admin tetap tertinggal di memori jika user lain login di tab yang sama.
  3. `const API = 'http://localhost:8080/api'` (L1) di-hardcode sehingga tidak bisa diarahkan ke server lain tanpa mengedit kode.
  4. Reconnect WebSocket memakai interval tetap 4 detik tanpa *exponential backoff* dan tanpa indikator status koneksi (melanggar invarian `GEMINI.md`).
- **Rekomendasi Perbaikan:**
  Izinkan konfigurasi `window.FLOW_API_BASE_URL` (dengan fallback `http://localhost:8080/api` di dev lokal), reset `cache` saat logout, hindari merender ulang paksa saat user berada di form atau detail trip (perbarui detail trip di tempat jika sedang dibuka), dan terapkan *exponential backoff* + indikator status koneksi WebSocket pada shell header.

### [H-11] Android `FlowApp` Menghentikan GPS Trip Aktif Saat Membuka Trip Selesai, Race di `SessionStore`, Double `refreshAll`, & `401` Tidak Konsisten
- **Kategori:** Bug Logika & Race Condition
- **Lokasi:**
  - `android/app/src/main/java/com/aldxynnn/flow/FlowApp.kt` (L403–426)
  - `android/app/src/main/java/com/aldxynnn/flow/core/session/SessionStore.kt` (L70–75)
  - `android/app/src/main/java/com/aldxynnn/flow/FlowViewModel.kt` (L145–164, L194–203, L504–536)
  - `android/app/src/main/java/com/aldxynnn/flow/core/data/TripRepository.kt` (L441–520)
- **Detail Masalah:**
  1. `FlowApp.kt:418–425` memanggil `stopLocationTracking(context)` setiap kali `DRIVER` membuka detail trip berstatus `COMPLETED` — menghentikan tracking GPS meskipun driver masih memiliki trip lain yang `IN_PROGRESS`!
  2. `SessionStore.updateCachedTrip()` melakukan `cachedTrips()` lalu `saveTrips()` dalam dua transaksi DataStore terpisah (*read-modify-write race*).
  3. `FlowViewModel.login()` memicu `refreshAll()` dua kali bersamaan (sekali dari collector `sessionStore.session` dan sekali langsung di L203).
  4. `FlowViewModel.createUser()` hanya menambah ke `_users` tanpa menyegarkan `_drivers` jika user baru ber-role `DRIVER`.
  5. `TripRepository.performStatusAction()` tidak memanggil `session.clearAuthentication()` saat server mengembalikan HTTP `401`.
- **Rekomendasi Perbaikan:**
  Hanya hentikan `LocationService` jika tidak ada lagi trip `IN_PROGRESS` milik driver (dan pada `onComplete` / `logout`), jadikan `SessionStore.updateCachedTrip()` atomik dalam satu blok `context.flowDataStore.edit {}`, hilangkan double `refreshAll()` pada `login()`, segarkan `_drivers` saat user baru dibuat, dan tangani `401` di `performStatusAction()`.

---

## Medium

### [M-01] DTO Backend Kekurangan Batas `@Size` Sesuai Kolom Database & Guard `isFinite()` Koordinat
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/trip/TripDtos.kt` (L9–28)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/vehicle/VehicleDtos.kt` (L5–10)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/auth/AuthDtos.kt` (L6–9)
- **Detail:** `CreateTripRequest` (`origin`/`destination` 120, `vehiclePlate` 30, `driverUsername` 80) dan `VehicleRequest` (`plateNumber` 30, `model` 80, `type` 20) tidak memiliki anotasi `@Size(max = ...)`. Input melebihi batas kolom DB lolos validasi dan memicu error DB. Koordinat `Double` di `LocationRequest` sebaiknya juga divalidasi `isFinite()` secara eksplisit di service.

### [M-02] Query Full-Table Scan ke Memori pada `DashboardController` dan `DriverController`
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/dashboard/DashboardController.kt` (L34–39)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/auth/DriverController.kt` (L15–18)
- **Detail:** `DashboardController.summary()` memanggil `trips.findAll()` lalu menghitung status di memori Kotlin; `DriverController.list()` memanggil `users.findAll()` lalu memfilter `Role.DRIVER` di memori. Seharusnya memakai query database terindeks (`countByStatus`, `count()`, `findAllByRoleOrderByUsernameAsc`).

### [M-03] Token Query WebSocket Tidak Di-URL-Decode & Terpapar di URL Query String
- **Lokasi:**
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/websocket/OpsWebSocketConfig.kt` (L72–76)
  - `web/app.js` (L2435)
- **Detail:** `web/app.js` melakukan `encodeURIComponent(token)` sedangkan `parseQueryToken` membaca `uri.rawQuery` tanpa `URLDecoder.decode`. Selain itu, menempatkan JWT di query string berisiko tercatat di access log proxy (direkomendasikan migrasi ke short-lived ticket / subprotocol pada Fase 2).

### [M-04] Android `ApiProvider` Memakai `runBlocking` di OkHttp Interceptor & Hardcode `Proxy.NO_PROXY`
- **Lokasi:**
  - `android/app/src/main/java/com/aldxynnn/flow/core/network/ApiProvider.kt` (L16, L26)
- **Detail:** Membaca DataStore via `runBlocking` pada setiap request menambah latensi I/O; `.proxy(Proxy.NO_PROXY)` memblokir penggunaan proxy perusahaan di build produksi (sebaiknya dibatasi hanya untuk `BuildConfig.DEBUG`).

### [M-05] `AndroidManifest.xml` Mengaktifkan `usesCleartextTraffic="true"` Global & `MainActivity` Mereset Splash Saat Rotasi
- **Lokasi:**
  - `android/app/src/main/AndroidManifest.xml` (L20–21)
  - `android/app/src/main/java/com/aldxynnn/flow/MainActivity.kt` (L50)
  - `android/app/src/main/java/com/aldxynnn/flow/screens/TripMapCard.kt` (L180–184)
- **Detail:** `android:usesCleartextTraffic="true"` menimpa kebijakan ketat di `network_security_config.xml`. `showSplash` menggunakan `remember` bukan `rememberSaveable` sehingga rotasi layar memutar ulang animasi splash 3,6 detik. `TripMapCard` mengaktifkan `allowUniversalAccessFromFileURLs = true` yang deprecated dan terlalu permisif.

### [M-06] Ketidakselarasan Fitur UI Minor & Endpoint Kendaraan yang Belum Terpakai di Client
- **Lokasi:**
  - `android/app/src/main/java/com/aldxynnn/flow/screens/TripListScreen.kt` (L339–344)
  - `android/app/src/main/java/com/aldxynnn/flow/screens/TripDetailScreen.kt` (L72, L494–579)
  - `android/app/src/main/java/com/aldxynnn/flow/core/network/ApiService.kt` (L9–26)
- **Detail:** Filter status trip di Android `TripListScreen` tidak menyertakan `CANCELLED`; `TripDetailScreen` menerima parameter `onAssign` yang tidak pernah dipakai; endpoint backend `PATCH /api/vehicles/{id}/status` belum diekspos di `web/app.js` maupun `ApiService.kt` (direncanakan pada Fase 4 di roadmap).

### [M-07] Tidak Ada `healthcheck` PostgreSQL di `docker-compose.yml` & Cakupan `scripts/validate.ps1` Terbatas
- **Lokasi:**
  - `docker-compose.yml` (L1–15)
  - `scripts/validate.ps1` (L1–57)
  - `backend/flow-backend/src/main/kotlin/com/aldxynnn/flowbackend/auth/AuthController.kt` (L36–41)
- **Detail:** `docker-compose.yml` belum mendefinisikan `healthcheck` (`pg_isready`) untuk container `postgres`. `scripts/validate.ps1` belum memeriksa konsistensi port `5433`, keberadaan file migrasi Flyway, dan status untracked `android/gradle.properties`. `AuthController.me()` memiliki fallback diam-diam ke `Role.DRIVER` jika authority kosong.
