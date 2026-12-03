# Pemetaan Fitur & Model Data ke Tabel Supabase

| Fitur Aplikasi / Web Admin | Tabel Supabase | Model Android (`DomainModels.kt`) | Entity Room Offline (`Entities.kt`) | Mekanisme Keamanan (RLS) |
|---|---|---|---|---|
| Login & Hak Akses 4 Level (`super_admin`, `admin`, `guru`, `siswa`) | `auth.users` + `public.profiles` | `ProfileDto`, `UserRole` | `ProfileEntity` | Trigger `handle_new_auth_user` selalu set default `siswa`; Trigger `guard_profile_sensitive_columns` memblokir eskalasi role oleh non-admin |
| Pengelolaan Sekolah | `public.schools` | `SchoolDto` | `SchoolEntity` | `SELECT` sekolah sendiri/super admin; `INSERT/UPDATE` Admin/Super Admin; `DELETE` Super Admin |
| Pengelolaan Kelas & Siswa | `public.classes`, `public.class_enrollments` | `SchoolClassDto`, `ClassEnrollmentDto` | `SchoolClassEntity` | Admin sekolah mengelola kelas; Guru mengelola siswa di kelasnya; Siswa membaca kelas yang diikuti |
| Pengelolaan Materi | `public.materials` | `MaterialDto` | `MaterialEntity` | Guru & Admin CRUD materi sekolah/kelas; Siswa hanya membaca materi `is_published = true` di kelasnya |
| Pengelolaan Tugas | `public.assignments` | `AssignmentDto` | `AssignmentEntity` | Guru & Admin CRUD tugas kelas; Siswa membaca tugas kelas terdaftar |
| Pengumpulan & Penilaian (Nilai) | `public.submissions` | `SubmissionDto` | `SubmissionEntity` | Siswa hanya bisa insert/update jawaban miliknya (kolom `score`, `feedback`, `graded_by` dikunci trigger); Guru/Admin memberi nilai |
| Pengelolaan Dokumen & File | `public.documents` + Storage `edusync-files` | `DocumentDto` | `DocumentEntity` | Metadata terikat ke `school_id`, `class_id`, dan `visibility`; file tersimpan di bucket privat `edusync-files` |
| Riwayat Aktivitas (Audit Trail) | `public.audit_logs` | `AuditLogDto` | `AuditLogEntity` | Hanya ditulis oleh PostgreSQL trigger `SECURITY DEFINER`; dibaca oleh Super Admin, Admin, atau aktor terkait |
| Antrean Offline & Konflik | Lokal Room (tidak dikirim ke server sebagai tabel) | — | `PendingSyncEntity`, `SyncConflictEntity` | Menggunakan kolom `version` & `updated_at` untuk optimistic concurrency multi-device |
