# Panduan Lengkap Integrasi, Build APK, Deploy Web Admin, & Pengelolaan Database EduSync Cloud

## 1. Status Proyek Saat Ini & Catatan Penting
- Workspace awal hanya berisi template kosong Android (`MainActivity.kt` dengan `Greeting`). Oleh karena itu, seluruh modul Android native (**EduSync**: Sekolah, Kelas, Materi, Tugas, Nilai, Dokumen, Login 4 Role, Room Offline Cache + Outbox Queue + Conflict Resolution + Supabase Realtime), skema SQL Supabase, dan Website Admin React+Vite dibangun terstruktur dan siap dijalankan.
- **Kunci Supabase (`Publishable Key`)** tidak disertakan di prompt. Aplikasi Android dan Web Admin sudah dikonfigurasi ke Project URL `https://fnztmondnvgyrkuctlty.supabase.co` dan membaca Publishable Key secara aman dari environment (`SUPABASE_PUBLISHABLE_KEY` / `VITE_SUPABASE_PUBLISHABLE_KEY`). **Service Role Key tidak pernah digunakan di sisi klien.**

---

## 2. Konfigurasi Database Supabase (Tahap 2 & 3)
1. Buka **Supabase Dashboard** proyek `https://fnztmondnvgyrkuctlty.supabase.co`.
2. Masuk ke menu **SQL Editor** -> **New Query**.
3. Salin seluruh isi file `/supabase/01_schema_rls_realtime_storage.sql`, tempel, lalu klik **Run**.
   - Script ini otomatis membuat:
     - 9 tabel (`schools`, `profiles`, `classes`, `class_enrollments`, `materials`, `assignments`, `submissions`, `documents`, `audit_logs`)
     - Index performa & Foreign Key
     - Trigger `updated_at` & `version` (optimistic locking multi-device)
     - Trigger `handle_new_auth_user` (pendaftaran mandiri selalu bertingkat `siswa`)
     - Trigger `guard_profile_sensitive_columns` & `guard_submission_grading_columns` (validasi database anti-eskalasi role & manipulasi nilai)
     - Trigger `record_audit_log` otomatis
     - Kebijakan **Row Level Security (RLS)** untuk `super_admin`, `admin`, `guru`, dan `siswa`
     - Publikasi **Supabase Realtime** (`supabase_realtime`)
     - Bucket privat **Supabase Storage** (`edusync-files`) + RLS `storage.objects`
4. **Buat Akun Super Admin Pertama**:
   - Daftarkan 1 akun melalui halaman daftar di aplikasi Android atau Supabase **Authentication -> Users**.
   - Jalankan query berikut sekali di SQL Editor untuk mengangkat akun tersebut menjadi `super_admin`:
     ```sql
     UPDATE public.profiles
     SET role = 'super_admin'
     WHERE email = 'email_super_admin_anda@domain.com';
     ```
5. Ambil **Publishable / Anon Key** dari **Project Settings -> API**.

---

## 3. Panduan Build APK Android (Tahap 4 & 8)
1. Masukkan `SUPABASE_PUBLISHABLE_KEY` pada panel **Secrets** di Google AI Studio (atau di file `.env` lokal Anda—jangan commit `.env` ke Git).
2. Di AI Studio, APK dapat langsung diunduh melalui menu **Settings -> Export / Generate APK / AAB**.
3. Jika membangun secara lokal dengan Android Studio / Gradle CLI:
   ```bash
   # Build Debug APK
   gradle :app:assembleDebug
   # Output: app/build/outputs/apk/debug/app-debug.apk

   # Build Release APK / AAB (siapkan keystore & env STORE_PASSWORD / KEY_PASSWORD)
   gradle :app:assembleRelease
   gradle :app:bundleRelease
   ```

---

## 4. Panduan Deploy Website Admin (Tahap 5 & 9)
Source code berada di folder `/web-admin/`.
1. Masuk ke folder `/web-admin/`, salin `.env.example` menjadi `.env`, dan isi `VITE_SUPABASE_PUBLISHABLE_KEY`.
2. Uji secara lokal:
   ```bash
   cd web-admin
   npm install
   npm run dev
   ```
3. Build produksi:
   ```bash
   npm run build
   ```
   Hasil build statis berada di `/web-admin/dist/` dan dapat langsung dideploy ke **Vercel**, **Netlify**, **Cloudflare Pages**, atau **Nginx** (atur Environment Variables `VITE_SUPABASE_URL` dan `VITE_SUPABASE_PUBLISHABLE_KEY` di dashboard hosting).

---

## 5. Panduan Pengelolaan Database & Backup (Tahap 10)
- **Audit Log**: Seluruh aksi `INSERT`, `UPDATE`, dan `DELETE` dicatat di `public.audit_logs` dan tidak dapat dimodifikasi dari klien.
- **Migrasi / Perubahan Role**: Gunakan Website Admin menu **Akun & Role** (hanya Super Admin yang bisa mengangkat Admin lain atau Super Admin).
- **Backup**: Aktifkan Point-in-Time Recovery / Daily Backups di Supabase Dashboard -> **Database -> Backups**, serta ekspor berkala CSV dari menu **Laporan & Ekspor** di Website Admin.

---

## 6. Skenario Pengujian Multi-Device (2 HP Android + 1 Komputer)
1. **Login 4 Role**: Masuk sebagai `Super Admin` di Komputer (Web Admin), `Guru` di HP Android 1, dan `Siswa` di HP Android 2.
2. **Realtime Sync**: Tambahkan Materi atau Tugas di Web Admin -> pastikan muncul otomatis di HP 1 dan HP 2 tanpa refresh manual.
3. **Offline & Retry**: Matikan Wi-Fi/Data di HP 2, kirim jawaban Tugas -> pastikan status menampilkan **Mode Offline (Antrean Lokal)**. Nyalakan kembali internet -> antrean terkirim otomatis dengan exponential backoff dan nilai/jawaban muncul di HP 1 serta Web Admin.
4. **Konflik Multi-Device**: Edit Materi yang sama saat HP 1 offline sementara Web Admin mengedit materi tersebut lebih dulu. Saat HP 1 kembali online, dialog **Konflik Data Multi-Perangkat** akan muncul untuk memilih versi Server atau menimpa dengan versi Lokal.
