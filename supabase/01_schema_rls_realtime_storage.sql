-- =============================================================================
-- EDUSYNC CLOUD - SUPABASE POSTGRESQL SCHEMA, TRIGGERS, RLS, REALTIME, STORAGE
-- Project URL: https://fnztmondnvgyrkuctlty.supabase.co
-- Jalankan file ini di Supabase Dashboard -> SQL Editor (sekali klik Run).
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- -----------------------------------------------------------------------------
-- 1. ENUM & CORE TABLES
-- -----------------------------------------------------------------------------
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'user_role') THEN
    CREATE TYPE public.user_role AS ENUM ('super_admin', 'admin', 'guru', 'siswa');
  END IF;
END $$;

CREATE TABLE IF NOT EXISTS public.schools (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  name TEXT NOT NULL CHECK (char_length(trim(name)) >= 2),
  npsn TEXT UNIQUE,
  address TEXT,
  phone TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS public.profiles (
  id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  email TEXT NOT NULL UNIQUE,
  full_name TEXT NOT NULL DEFAULT 'Pengguna Baru',
  role public.user_role NOT NULL DEFAULT 'siswa',
  school_id UUID REFERENCES public.schools(id) ON DELETE SET NULL,
  nip_nisn TEXT,
  avatar_url TEXT,
  is_active BOOLEAN NOT NULL DEFAULT true,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS public.classes (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  school_id UUID NOT NULL REFERENCES public.schools(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK (char_length(trim(name)) >= 1),
  grade_level TEXT NOT NULL DEFAULT '',
  academic_year TEXT NOT NULL DEFAULT '2026/2027',
  teacher_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS public.class_enrollments (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  class_id UUID NOT NULL REFERENCES public.classes(id) ON DELETE CASCADE,
  student_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  enrolled_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (class_id, student_id)
);

CREATE TABLE IF NOT EXISTS public.materials (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  school_id UUID NOT NULL REFERENCES public.schools(id) ON DELETE CASCADE,
  class_id UUID NOT NULL REFERENCES public.classes(id) ON DELETE CASCADE,
  author_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  title TEXT NOT NULL CHECK (char_length(trim(title)) >= 2),
  description TEXT NOT NULL DEFAULT '',
  subject TEXT NOT NULL DEFAULT 'Umum',
  content_body TEXT NOT NULL DEFAULT '',
  attachment_url TEXT,
  attachment_path TEXT,
  is_published BOOLEAN NOT NULL DEFAULT true,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS public.assignments (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  school_id UUID NOT NULL REFERENCES public.schools(id) ON DELETE CASCADE,
  class_id UUID NOT NULL REFERENCES public.classes(id) ON DELETE CASCADE,
  teacher_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  title TEXT NOT NULL CHECK (char_length(trim(title)) >= 2),
  instructions TEXT NOT NULL DEFAULT '',
  subject TEXT NOT NULL DEFAULT 'Umum',
  due_at TIMESTAMPTZ,
  max_score INTEGER NOT NULL DEFAULT 100 CHECK (max_score > 0 AND max_score <= 1000),
  attachment_url TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version INTEGER NOT NULL DEFAULT 1
);

-- Menggabungkan pengumpulan tugas dan nilai dalam satu tabel ternormalisasi
CREATE TABLE IF NOT EXISTS public.submissions (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  assignment_id UUID NOT NULL REFERENCES public.assignments(id) ON DELETE CASCADE,
  student_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  answer_text TEXT NOT NULL DEFAULT '',
  attachment_url TEXT,
  attachment_path TEXT,
  status TEXT NOT NULL DEFAULT 'submitted' CHECK (status IN ('draft', 'submitted', 'graded', 'returned')),
  score NUMERIC(5,2) CHECK (score IS NULL OR (score >= 0 AND score <= 1000)),
  feedback TEXT,
  graded_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
  submitted_at TIMESTAMPTZ DEFAULT now(),
  graded_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version INTEGER NOT NULL DEFAULT 1,
  UNIQUE (assignment_id, student_id)
);

CREATE TABLE IF NOT EXISTS public.documents (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  school_id UUID NOT NULL REFERENCES public.schools(id) ON DELETE CASCADE,
  class_id UUID REFERENCES public.classes(id) ON DELETE SET NULL,
  uploaded_by UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  title TEXT NOT NULL CHECK (char_length(trim(title)) >= 2),
  category TEXT NOT NULL DEFAULT 'administrasi'
    CHECK (category IN ('silabus', 'rpp', 'administrasi', 'sertifikat', 'lainnya')),
  file_path TEXT NOT NULL,
  file_url TEXT,
  mime_type TEXT,
  file_size_bytes BIGINT NOT NULL DEFAULT 0 CHECK (file_size_bytes >= 0),
  visibility TEXT NOT NULL DEFAULT 'public_school'
    CHECK (visibility IN ('public_school', 'teachers_only', 'class_only', 'private')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS public.audit_logs (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  actor_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
  actor_email TEXT,
  actor_role TEXT,
  action TEXT NOT NULL CHECK (action IN ('INSERT', 'UPDATE', 'DELETE')),
  table_name TEXT NOT NULL,
  record_id UUID,
  old_data JSONB,
  new_data JSONB,
  device_source TEXT NOT NULL DEFAULT 'cloud',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- -----------------------------------------------------------------------------
-- 2. INDEXES FOR FAST QUERIES & RLS
-- -----------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_profiles_school ON public.profiles(school_id);
CREATE INDEX IF NOT EXISTS idx_profiles_role ON public.profiles(role);
CREATE INDEX IF NOT EXISTS idx_classes_school ON public.classes(school_id);
CREATE INDEX IF NOT EXISTS idx_classes_teacher ON public.classes(teacher_id);
CREATE INDEX IF NOT EXISTS idx_enrollments_student ON public.class_enrollments(student_id);
CREATE INDEX IF NOT EXISTS idx_enrollments_class ON public.class_enrollments(class_id);
CREATE INDEX IF NOT EXISTS idx_materials_class ON public.materials(class_id);
CREATE INDEX IF NOT EXISTS idx_materials_school ON public.materials(school_id);
CREATE INDEX IF NOT EXISTS idx_assignments_class ON public.assignments(class_id);
CREATE INDEX IF NOT EXISTS idx_assignments_school ON public.assignments(school_id);
CREATE INDEX IF NOT EXISTS idx_submissions_assignment ON public.submissions(assignment_id);
CREATE INDEX IF NOT EXISTS idx_submissions_student ON public.submissions(student_id);
CREATE INDEX IF NOT EXISTS idx_documents_school ON public.documents(school_id);
CREATE INDEX IF NOT EXISTS idx_documents_class ON public.documents(class_id);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created ON public.audit_logs(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_actor ON public.audit_logs(actor_id);

-- -----------------------------------------------------------------------------
-- 3. SECURITY HELPER FUNCTIONS (SECURITY DEFINER, NO RLS RECURSION)
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.get_my_role()
RETURNS public.user_role
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT role FROM public.profiles WHERE id = auth.uid();
$$;

CREATE OR REPLACE FUNCTION public.get_my_school_id()
RETURNS UUID
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT school_id FROM public.profiles WHERE id = auth.uid();
$$;

CREATE OR REPLACE FUNCTION public.is_super_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT COALESCE((SELECT role = 'super_admin' FROM public.profiles WHERE id = auth.uid()), false);
$$;

CREATE OR REPLACE FUNCTION public.is_admin_or_super()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT COALESCE((SELECT role IN ('super_admin', 'admin') FROM public.profiles WHERE id = auth.uid()), false);
$$;

CREATE OR REPLACE FUNCTION public.is_teacher_of_class(target_class_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.classes c
    WHERE c.id = target_class_id AND c.teacher_id = auth.uid()
  );
$$;

CREATE OR REPLACE FUNCTION public.is_enrolled_in_class(target_class_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.class_enrollments e
    WHERE e.class_id = target_class_id AND e.student_id = auth.uid()
  );
$$;

-- -----------------------------------------------------------------------------
-- 4. TRIGGERS: VERSION/UPDATED_AT, AUTH USER PROVISIONING, ROLE PROTECTION, AUDIT
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.bump_updated_at_and_version()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
  NEW.updated_at := now();
  NEW.version := COALESCE(OLD.version, 1) + 1;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_schools_version ON public.schools;
CREATE TRIGGER trg_schools_version BEFORE UPDATE ON public.schools
FOR EACH ROW EXECUTE FUNCTION public.bump_updated_at_and_version();

DROP TRIGGER IF EXISTS trg_profiles_version ON public.profiles;
CREATE TRIGGER trg_profiles_version BEFORE UPDATE ON public.profiles
FOR EACH ROW EXECUTE FUNCTION public.bump_updated_at_and_version();

DROP TRIGGER IF EXISTS trg_classes_version ON public.classes;
CREATE TRIGGER trg_classes_version BEFORE UPDATE ON public.classes
FOR EACH ROW EXECUTE FUNCTION public.bump_updated_at_and_version();

DROP TRIGGER IF EXISTS trg_materials_version ON public.materials;
CREATE TRIGGER trg_materials_version BEFORE UPDATE ON public.materials
FOR EACH ROW EXECUTE FUNCTION public.bump_updated_at_and_version();

DROP TRIGGER IF EXISTS trg_assignments_version ON public.assignments;
CREATE TRIGGER trg_assignments_version BEFORE UPDATE ON public.assignments
FOR EACH ROW EXECUTE FUNCTION public.bump_updated_at_and_version();

DROP TRIGGER IF EXISTS trg_submissions_version ON public.submissions;
CREATE TRIGGER trg_submissions_version BEFORE UPDATE ON public.submissions
FOR EACH ROW EXECUTE FUNCTION public.bump_updated_at_and_version();

DROP TRIGGER IF EXISTS trg_documents_version ON public.documents;
CREATE TRIGGER trg_documents_version BEFORE UPDATE ON public.documents
FOR EACH ROW EXECUTE FUNCTION public.bump_updated_at_and_version();

-- Otomatis membuat profil saat user baru mendaftar via Supabase Auth.
-- Pendaftaran mandiri selalu diberi role default 'siswa' agar aman dari eskalasi hak akses.
CREATE OR REPLACE FUNCTION public.handle_new_auth_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  INSERT INTO public.profiles (id, email, full_name, role, nip_nisn)
  VALUES (
    NEW.id,
    NEW.email,
    COALESCE(NULLIF(trim(NEW.raw_user_meta_data->>'full_name'), ''), split_part(NEW.email, '@', 1)),
    'siswa',
    NULLIF(trim(NEW.raw_user_meta_data->>'nip_nisn'), '')
  )
  ON CONFLICT (id) DO NOTHING;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
AFTER INSERT ON auth.users
FOR EACH ROW EXECUTE FUNCTION public.handle_new_auth_user();

-- Proteksi kolom sensitif pada profiles & submissions (cegah siswa menaikkan role atau mengubah nilai sendiri)
CREATE OR REPLACE FUNCTION public.guard_profile_sensitive_columns()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  caller_role public.user_role;
BEGIN
  IF auth.uid() IS NULL THEN
    RETURN NEW; -- SQL Editor / service role migration
  END IF;
  caller_role := public.get_my_role();

  IF NEW.role IS DISTINCT FROM OLD.role OR NEW.school_id IS DISTINCT FROM OLD.school_id OR NEW.is_active IS DISTINCT FROM OLD.is_active THEN
    IF caller_role = 'super_admin' THEN
      RETURN NEW;
    ELSIF caller_role = 'admin' THEN
      IF NEW.role = 'super_admin' OR OLD.role = 'super_admin' THEN
        RAISE EXCEPTION 'Admin tidak diizinkan mengubah atau menetapkan role Super Admin.';
      END IF;
      RETURN NEW;
    ELSE
      RAISE EXCEPTION 'Hanya Admin atau Super Admin yang dapat mengubah role, sekolah, atau status aktif.';
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_profile_columns ON public.profiles;
CREATE TRIGGER trg_guard_profile_columns
BEFORE UPDATE ON public.profiles
FOR EACH ROW EXECUTE FUNCTION public.guard_profile_sensitive_columns();

CREATE OR REPLACE FUNCTION public.guard_submission_grading_columns()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  caller_role public.user_role;
BEGIN
  IF auth.uid() IS NULL THEN
    RETURN NEW;
  END IF;
  caller_role := public.get_my_role();

  IF caller_role = 'siswa' THEN
    IF TG_OP = 'INSERT' THEN
      NEW.score := NULL;
      NEW.feedback := NULL;
      NEW.graded_by := NULL;
      NEW.graded_at := NULL;
      NEW.status := 'submitted';
    ELSIF TG_OP = 'UPDATE' THEN
      IF NEW.score IS DISTINCT FROM OLD.score
         OR NEW.feedback IS DISTINCT FROM OLD.feedback
         OR NEW.graded_by IS DISTINCT FROM OLD.graded_by THEN
        RAISE EXCEPTION 'Siswa tidak dapat mengubah nilai atau catatan guru.';
      END IF;
    END IF;
  END IF;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_guard_submission_columns ON public.submissions;
CREATE TRIGGER trg_guard_submission_columns
BEFORE INSERT OR UPDATE ON public.submissions
FOR EACH ROW EXECUTE FUNCTION public.guard_submission_grading_columns();

-- Audit Log otomatis pada seluruh tabel utama
CREATE OR REPLACE FUNCTION public.record_audit_log()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_actor_email TEXT;
  v_actor_role TEXT;
  v_record_id UUID;
BEGIN
  SELECT email, role::text INTO v_actor_email, v_actor_role
  FROM public.profiles WHERE id = auth.uid();

  v_record_id := COALESCE(NEW.id, OLD.id);

  INSERT INTO public.audit_logs (
    actor_id, actor_email, actor_role, action, table_name, record_id, old_data, new_data
  ) VALUES (
    auth.uid(),
    COALESCE(v_actor_email, 'system'),
    COALESCE(v_actor_role, 'system'),
    TG_OP,
    TG_TABLE_NAME,
    v_record_id,
    CASE WHEN TG_OP IN ('UPDATE', 'DELETE') THEN to_jsonb(OLD) ELSE NULL END,
    CASE WHEN TG_OP IN ('INSERT', 'UPDATE') THEN to_jsonb(NEW) ELSE NULL END
  );
  RETURN COALESCE(NEW, OLD);
END;
$$;

DO $$
DECLARE
  t TEXT;
BEGIN
  FOREACH t IN ARRAY ARRAY['schools', 'profiles', 'classes', 'materials', 'assignments', 'submissions', 'documents']
  LOOP
    EXECUTE format('DROP TRIGGER IF EXISTS trg_audit_%I ON public.%I;', t, t);
    EXECUTE format(
      'CREATE TRIGGER trg_audit_%I AFTER INSERT OR UPDATE OR DELETE ON public.%I FOR EACH ROW EXECUTE FUNCTION public.record_audit_log();',
      t, t
    );
  END LOOP;
END $$;

-- -----------------------------------------------------------------------------
-- 5. ROW LEVEL SECURITY (RLS) ON ALL TABLES
-- -----------------------------------------------------------------------------
ALTER TABLE public.schools ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.classes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.class_enrollments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.materials ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.submissions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.audit_logs ENABLE ROW LEVEL SECURITY;

-- SCHOOLS
DROP POLICY IF EXISTS "schools_select_authenticated" ON public.schools;
CREATE POLICY "schools_select_authenticated" ON public.schools
FOR SELECT TO authenticated
USING (
  public.is_super_admin()
  OR id = public.get_my_school_id()
  OR public.get_my_school_id() IS NULL
);

DROP POLICY IF EXISTS "schools_insert_admin" ON public.schools;
CREATE POLICY "schools_insert_admin" ON public.schools
FOR INSERT TO authenticated
WITH CHECK (public.is_admin_or_super());

DROP POLICY IF EXISTS "schools_update_admin" ON public.schools;
CREATE POLICY "schools_update_admin" ON public.schools
FOR UPDATE TO authenticated
USING (public.is_super_admin() OR (public.get_my_role() = 'admin' AND id = public.get_my_school_id()))
WITH CHECK (public.is_super_admin() OR (public.get_my_role() = 'admin' AND id = public.get_my_school_id()));

DROP POLICY IF EXISTS "schools_delete_super" ON public.schools;
CREATE POLICY "schools_delete_super" ON public.schools
FOR DELETE TO authenticated
USING (public.is_super_admin());

-- PROFILES
DROP POLICY IF EXISTS "profiles_select_scope" ON public.profiles;
CREATE POLICY "profiles_select_scope" ON public.profiles
FOR SELECT TO authenticated
USING (
  id = auth.uid()
  OR public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND (school_id = public.get_my_school_id() OR school_id IS NULL))
  OR (public.get_my_role() = 'guru' AND school_id = public.get_my_school_id())
);

DROP POLICY IF EXISTS "profiles_update_scope" ON public.profiles;
CREATE POLICY "profiles_update_scope" ON public.profiles
FOR UPDATE TO authenticated
USING (
  id = auth.uid()
  OR public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND role <> 'super_admin' AND (school_id = public.get_my_school_id() OR school_id IS NULL))
)
WITH CHECK (
  id = auth.uid()
  OR public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND role <> 'super_admin')
);

-- CLASSES
DROP POLICY IF EXISTS "classes_select_scope" ON public.classes;
CREATE POLICY "classes_select_scope" ON public.classes
FOR SELECT TO authenticated
USING (
  public.is_super_admin()
  OR (public.get_my_role() IN ('admin', 'guru') AND school_id = public.get_my_school_id())
  OR teacher_id = auth.uid()
  OR public.is_enrolled_in_class(id)
);

DROP POLICY IF EXISTS "classes_manage_admin" ON public.classes;
CREATE POLICY "classes_manage_admin" ON public.classes
FOR ALL TO authenticated
USING (
  public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND school_id = public.get_my_school_id())
)
WITH CHECK (
  public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND school_id = public.get_my_school_id())
);

-- CLASS ENROLLMENTS
DROP POLICY IF EXISTS "enrollments_select_scope" ON public.class_enrollments;
CREATE POLICY "enrollments_select_scope" ON public.class_enrollments
FOR SELECT TO authenticated
USING (
  student_id = auth.uid()
  OR public.is_admin_or_super()
  OR public.is_teacher_of_class(class_id)
);

DROP POLICY IF EXISTS "enrollments_manage_admin_teacher" ON public.class_enrollments;
CREATE POLICY "enrollments_manage_admin_teacher" ON public.class_enrollments
FOR ALL TO authenticated
USING (public.is_admin_or_super() OR public.is_teacher_of_class(class_id))
WITH CHECK (public.is_admin_or_super() OR public.is_teacher_of_class(class_id));

-- MATERIALS
DROP POLICY IF EXISTS "materials_select_scope" ON public.materials;
CREATE POLICY "materials_select_scope" ON public.materials
FOR SELECT TO authenticated
USING (
  public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND school_id = public.get_my_school_id())
  OR (public.get_my_role() = 'guru' AND school_id = public.get_my_school_id())
  OR (is_published = true AND public.is_enrolled_in_class(class_id))
);

DROP POLICY IF EXISTS "materials_write_staff" ON public.materials;
CREATE POLICY "materials_write_staff" ON public.materials
FOR ALL TO authenticated
USING (
  public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND school_id = public.get_my_school_id())
  OR (public.get_my_role() = 'guru' AND (author_id = auth.uid() OR public.is_teacher_of_class(class_id)))
)
WITH CHECK (
  public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND school_id = public.get_my_school_id())
  OR (public.get_my_role() = 'guru' AND author_id = auth.uid() AND school_id = public.get_my_school_id())
);

-- ASSIGNMENTS
DROP POLICY IF EXISTS "assignments_select_scope" ON public.assignments;
CREATE POLICY "assignments_select_scope" ON public.assignments
FOR SELECT TO authenticated
USING (
  public.is_super_admin()
  OR (public.get_my_role() IN ('admin', 'guru') AND school_id = public.get_my_school_id())
  OR public.is_enrolled_in_class(class_id)
);

DROP POLICY IF EXISTS "assignments_write_staff" ON public.assignments;
CREATE POLICY "assignments_write_staff" ON public.assignments
FOR ALL TO authenticated
USING (
  public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND school_id = public.get_my_school_id())
  OR (public.get_my_role() = 'guru' AND (teacher_id = auth.uid() OR public.is_teacher_of_class(class_id)))
)
WITH CHECK (
  public.is_super_admin()
  OR (public.get_my_role() = 'admin' AND school_id = public.get_my_school_id())
  OR (public.get_my_role() = 'guru' AND teacher_id = auth.uid() AND school_id = public.get_my_school_id())
);

-- SUBMISSIONS & GRADES
DROP POLICY IF EXISTS "submissions_select_scope" ON public.submissions;
CREATE POLICY "submissions_select_scope" ON public.submissions
FOR SELECT TO authenticated
USING (
  student_id = auth.uid()
  OR public.is_super_admin()
  OR EXISTS (
    SELECT 1 FROM public.assignments a
    WHERE a.id = submissions.assignment_id
      AND (
        (public.get_my_role() = 'admin' AND a.school_id = public.get_my_school_id())
        OR (public.get_my_role() = 'guru' AND (a.teacher_id = auth.uid() OR public.is_teacher_of_class(a.class_id)))
      )
  )
);

DROP POLICY IF EXISTS "submissions_insert_student_or_staff" ON public.submissions;
CREATE POLICY "submissions_insert_student_or_staff" ON public.submissions
FOR INSERT TO authenticated
WITH CHECK (
  (
    student_id = auth.uid()
    AND EXISTS (
      SELECT 1 FROM public.assignments a
      WHERE a.id = submissions.assignment_id AND public.is_enrolled_in_class(a.class_id)
    )
  )
  OR public.is_admin_or_super()
);

DROP POLICY IF EXISTS "submissions_update_owner_or_teacher" ON public.submissions;
CREATE POLICY "submissions_update_owner_or_teacher" ON public.submissions
FOR UPDATE TO authenticated
USING (
  student_id = auth.uid()
  OR public.is_super_admin()
  OR EXISTS (
    SELECT 1 FROM public.assignments a
    WHERE a.id = submissions.assignment_id
      AND (
        (public.get_my_role() = 'admin' AND a.school_id = public.get_my_school_id())
        OR (public.get_my_role() = 'guru' AND (a.teacher_id = auth.uid() OR public.is_teacher_of_class(a.class_id)))
      )
  )
);

-- DOCUMENTS
DROP POLICY IF EXISTS "documents_select_scope" ON public.documents;
CREATE POLICY "documents_select_scope" ON public.documents
FOR SELECT TO authenticated
USING (
  public.is_super_admin()
  OR uploaded_by = auth.uid()
  OR (public.get_my_role() = 'admin' AND school_id = public.get_my_school_id())
  OR (public.get_my_role() = 'guru' AND school_id = public.get_my_school_id() AND visibility IN ('public_school', 'teachers_only', 'class_only'))
  OR (public.get_my_role() = 'siswa' AND (
    (visibility = 'public_school' AND school_id = public.get_my_school_id())
    OR (visibility = 'class_only' AND class_id IS NOT NULL AND public.is_enrolled_in_class(class_id))
  ))
);

DROP POLICY IF EXISTS "documents_write_staff" ON public.documents;
CREATE POLICY "documents_write_staff" ON public.documents
FOR ALL TO authenticated
USING (
  public.is_super_admin()
  OR uploaded_by = auth.uid()
  OR (public.get_my_role() = 'admin' AND school_id = public.get_my_school_id())
)
WITH CHECK (
  public.is_super_admin()
  OR (public.get_my_role() IN ('admin', 'guru') AND uploaded_by = auth.uid() AND school_id = public.get_my_school_id())
);

-- AUDIT LOGS (Hanya bisa dibaca Super Admin / Admin / Guru milik sendiri; penulisan hanya dari Trigger)
DROP POLICY IF EXISTS "audit_logs_select_scope" ON public.audit_logs;
CREATE POLICY "audit_logs_select_scope" ON public.audit_logs
FOR SELECT TO authenticated
USING (
  public.is_super_admin()
  OR public.get_my_role() = 'admin'
  OR actor_id = auth.uid()
);

-- -----------------------------------------------------------------------------
-- 6. REALTIME PUBLICATION & REPLICA IDENTITY
-- -----------------------------------------------------------------------------
ALTER TABLE public.schools REPLICA IDENTITY FULL;
ALTER TABLE public.profiles REPLICA IDENTITY FULL;
ALTER TABLE public.classes REPLICA IDENTITY FULL;
ALTER TABLE public.class_enrollments REPLICA IDENTITY FULL;
ALTER TABLE public.materials REPLICA IDENTITY FULL;
ALTER TABLE public.assignments REPLICA IDENTITY FULL;
ALTER TABLE public.submissions REPLICA IDENTITY FULL;
ALTER TABLE public.documents REPLICA IDENTITY FULL;
ALTER TABLE public.audit_logs REPLICA IDENTITY FULL;

DO $$
DECLARE
  t TEXT;
BEGIN
  FOREACH t IN ARRAY ARRAY['schools', 'profiles', 'classes', 'class_enrollments', 'materials', 'assignments', 'submissions', 'documents', 'audit_logs']
  LOOP
    IF NOT EXISTS (
      SELECT 1 FROM pg_publication_tables
      WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = t
    ) THEN
      EXECUTE format('ALTER PUBLICATION supabase_realtime ADD TABLE public.%I;', t);
    END IF;
  END LOOP;
END $$;

-- -----------------------------------------------------------------------------
-- 7. SUPABASE STORAGE BUCKET & RLS POLICIES
-- -----------------------------------------------------------------------------
INSERT INTO storage.buckets (id, name, public)
VALUES ('edusync-files', 'edusync-files', false)
ON CONFLICT (id) DO NOTHING;

DROP POLICY IF EXISTS "edusync_storage_read" ON storage.objects;
CREATE POLICY "edusync_storage_read" ON storage.objects
FOR SELECT TO authenticated
USING (
  bucket_id = 'edusync-files'
  AND (
    public.is_super_admin()
    OR (storage.foldername(name))[1] = public.get_my_school_id()::text
  )
);

DROP POLICY IF EXISTS "edusync_storage_insert" ON storage.objects;
CREATE POLICY "edusync_storage_insert" ON storage.objects
FOR INSERT TO authenticated
WITH CHECK (
  bucket_id = 'edusync-files'
  AND (
    public.is_super_admin()
    OR (
      public.get_my_role() IN ('admin', 'guru', 'siswa')
      AND (storage.foldername(name))[1] = public.get_my_school_id()::text
    )
  )
);

DROP POLICY IF EXISTS "edusync_storage_delete" ON storage.objects;
CREATE POLICY "edusync_storage_delete" ON storage.objects
FOR DELETE TO authenticated
USING (
  bucket_id = 'edusync-files'
  AND (
    public.is_super_admin()
    OR public.get_my_role() = 'admin'
    OR owner = auth.uid()
  )
);
