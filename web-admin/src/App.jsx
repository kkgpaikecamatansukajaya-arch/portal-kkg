import React, { useCallback, useEffect, useMemo, useState } from 'react'
import {
  BarChart3,
  BookOpen,
  Building2,
  ClipboardList,
  Download,
  FileText,
  GraduationCap,
  History,
  LogOut,
  Menu,
  RefreshCw,
  ShieldCheck,
  Users,
} from 'lucide-react'
import { useAuth } from './context/AuthContext'

const ROLE_LABELS = {
  super_admin: 'Super Admin',
  admin: 'Admin Sekolah',
  guru: 'Guru',
  siswa: 'Siswa',
}

function downloadCsv(filename, headers, rows) {
  const escapeCell = (val) => {
    const s = String(val ?? '')
    return `"${s.replace(/"/g, '""')}"`
  }
  const csv = [headers.map(escapeCell).join(','), ...rows.map((r) => r.map(escapeCell).join(','))].join('\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
}

export default function App() {
  const {
    supabase,
    supabaseUrl,
    isConfigured,
    session,
    profile,
    role,
    isSuperAdmin,
    isAdmin,
    isStaff,
    authLoading,
    authError,
    signIn,
    signOut,
    refreshProfile,
  } = useAuth()
  const [activeTab, setActiveTab] = useState('dashboard')
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [realtimeConnected, setRealtimeConnected] = useState(false)
  const [statusMsg, setStatusMsg] = useState('')
  const [errorMsg, setErrorMsg] = useState('')
  const [loading, setLoading] = useState(false)
  const [testingConn, setTestingConn] = useState(false)
  const [connResult, setConnResult] = useState(null)

  // Auth form
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')

  // Database state
  const [schools, setSchools] = useState([])
  const [profiles, setProfiles] = useState([])
  const [classes, setClasses] = useState([])
  const [materials, setMaterials] = useState([])
  const [assignments, setAssignments] = useState([])
  const [submissions, setSubmissions] = useState([])
  const [documents, setDocuments] = useState([])
  const [auditLogs, setAuditLogs] = useState([])

  // Form states
  const [schoolForm, setSchoolForm] = useState({ name: '', npsn: '', address: '', phone: '' })
  const [classForm, setClassForm] = useState({ school_id: '', name: '', grade_level: 'VII', academic_year: '2026/2027', teacher_id: '' })
  const [materialForm, setMaterialForm] = useState({ school_id: '', class_id: '', title: '', subject: 'PAI', description: '', content_body: '' })
  const [assignmentForm, setAssignmentForm] = useState({ school_id: '', class_id: '', title: '', subject: 'PAI', instructions: '', max_score: 100 })
  const [docForm, setDocForm] = useState({ school_id: '', class_id: '', title: '', category: 'administrasi', visibility: 'public_school', file: null })
  const [gradeDrafts, setGradeDrafts] = useState({})

  const loadAll = useCallback(async (uid) => {
    if (!supabase || !uid) return
    setLoading(true)
    setErrorMsg('')
    try {
      const [scRes, prRes, clRes, maRes, asRes, suRes, doRes, logRes] = await Promise.all([
        supabase.from('schools').select('*').order('name'),
        supabase.from('profiles').select('*').order('full_name'),
        supabase.from('classes').select('*').order('name'),
        supabase.from('materials').select('*').order('updated_at', { ascending: false }),
        supabase.from('assignments').select('*').order('updated_at', { ascending: false }),
        supabase.from('submissions').select('*').order('updated_at', { ascending: false }),
        supabase.from('documents').select('*').order('updated_at', { ascending: false }),
        supabase.from('audit_logs').select('*').order('created_at', { ascending: false }).limit(100),
      ])

      await refreshProfile()
      if (scRes.data) setSchools(scRes.data)
      if (prRes.data) setProfiles(prRes.data)
      if (clRes.data) setClasses(clRes.data)
      if (maRes.data) setMaterials(maRes.data)
      if (asRes.data) setAssignments(asRes.data)
      if (suRes.data) setSubmissions(suRes.data)
      if (doRes.data) setDocuments(doRes.data)
      if (logRes.data) setAuditLogs(logRes.data)
    } catch (err) {
      setErrorMsg(err.message || 'Gagal memuat data Supabase')
    } finally {
      setLoading(false)
    }
  }, [supabase, refreshProfile])

  useEffect(() => {
    if (session?.user?.id) {
      loadAll(session.user.id)
    }
  }, [session?.user?.id, loadAll])

  // Supabase Realtime multi-device sync
  useEffect(() => {
    if (!supabase || !session?.user?.id) return
    const uid = session.user.id
    const channel = supabase
      .channel('web-admin-realtime')
      .on('postgres_changes', { event: '*', schema: 'public' }, () => {
        loadAll(uid)
      })
      .subscribe((status) => {
        setRealtimeConnected(status === 'SUBSCRIBED')
      })

    const onFocus = () => loadAll(uid)
    window.addEventListener('focus', onFocus)

    return () => {
      window.removeEventListener('focus', onFocus)
      supabase.removeChannel(channel)
      setRealtimeConnected(false)
    }
  }, [supabase, session?.user?.id, loadAll])

  const stats = useMemo(() => {
    const graded = submissions.filter((s) => s.score !== null && s.score !== undefined)
    const avg = graded.length ? (graded.reduce((a, b) => a + Number(b.score), 0) / graded.length).toFixed(1) : '-'
    return {
      schools: schools.length,
      classes: classes.length,
      users: profiles.length,
      materials: materials.length,
      assignments: assignments.length,
      submissions: submissions.length,
      avgScore: avg,
      documents: documents.length,
    }
  }, [schools, classes, profiles, materials, assignments, submissions, documents])

  async function handleLogin(e) {
    e.preventDefault()
    setErrorMsg('')
    await signIn(email, password)
  }

  async function handleLogout() {
    await signOut()
  }

  async function testConnection() {
    if (!isConfigured || !supabase) {
      setConnResult({
        ok: false,
        text: 'VITE_SUPABASE_PUBLISHABLE_KEY belum diatur di file web-admin/.env.',
      })
      return
    }
    setTestingConn(true)
    setConnResult(null)
    const started = performance.now()
    try {
      const { error } = await supabase
        .from('schools')
        .select('id', { count: 'exact', head: true })
      const elapsed = Math.round(performance.now() - started)
      if (error) {
        const msg = error.message || 'Gagal memeriksa tabel Supabase'
        if (msg.includes('Could not find the table') || error.code === 'PGRST205') {
          setConnResult({
            ok: false,
            text: `Server Supabase terjangkau (${elapsed} ms), tetapi tabel SQL belum dijalankan di SQL Editor.`,
          })
        } else {
          setConnResult({ ok: false, text: `Koneksi ditolak (${elapsed} ms): ${msg}` })
        }
      } else {
        setConnResult({
          ok: true,
          text: `Berhasil terhubung ke Supabase (${elapsed} ms) — Auth & Database siap.`,
        })
      }
    } catch (err) {
      setConnResult({
        ok: false,
        text: `Gagal menghubungi Supabase: ${err?.message || 'Periksa koneksi internet'}`,
      })
    } finally {
      setTestingConn(false)
    }
  }

  async function createSchool(e) {
    e.preventDefault()
    const { error } = await supabase.from('schools').insert(schoolForm)
    if (error) return setErrorMsg(error.message)
    setSchoolForm({ name: '', npsn: '', address: '', phone: '' })
    setStatusMsg('Sekolah berhasil ditambahkan.')
    loadAll(session.user.id)
  }

  async function createClass(e) {
    e.preventDefault()
    const payload = { ...classForm, teacher_id: classForm.teacher_id || null }
    const { error } = await supabase.from('classes').insert(payload)
    if (error) return setErrorMsg(error.message)
    setClassForm({ school_id: '', name: '', grade_level: 'VII', academic_year: '2026/2027', teacher_id: '' })
    setStatusMsg('Kelas berhasil ditambahkan.')
    loadAll(session.user.id)
  }

  async function createMaterial(e) {
    e.preventDefault()
    const cls = classes.find((c) => c.id === materialForm.class_id)
    const schoolId = materialForm.school_id || cls?.school_id || profile?.school_id
    if (!schoolId || !materialForm.class_id) {
      return setErrorMsg('Pilih sekolah dan kelas terlebih dahulu.')
    }
    const payload = {
      ...materialForm,
      school_id: schoolId,
      author_id: session.user.id,
      is_published: true,
    }
    const { error } = await supabase.from('materials').insert(payload)
    if (error) return setErrorMsg(error.message)
    setMaterialForm({ school_id: '', class_id: '', title: '', subject: 'PAI', description: '', content_body: '' })
    setStatusMsg('Materi berhasil dipublikasikan.')
    loadAll(session.user.id)
  }

  async function createAssignment(e) {
    e.preventDefault()
    const cls = classes.find((c) => c.id === assignmentForm.class_id)
    const schoolId = assignmentForm.school_id || cls?.school_id || profile?.school_id
    if (!schoolId || !assignmentForm.class_id) {
      return setErrorMsg('Pilih sekolah dan kelas terlebih dahulu.')
    }
    const payload = {
      ...assignmentForm,
      school_id: schoolId,
      teacher_id: session.user.id,
      max_score: Number(assignmentForm.max_score) || 100,
    }
    const { error } = await supabase.from('assignments').insert(payload)
    if (error) return setErrorMsg(error.message)
    setAssignmentForm({ school_id: '', class_id: '', title: '', subject: 'PAI', instructions: '', max_score: 100 })
    setStatusMsg('Tugas berhasil dibuat.')
    loadAll(session.user.id)
  }

  async function saveGrade(sub) {
    const draft = gradeDrafts[sub.id] || {}
    const score = Number(draft.score ?? sub.score ?? 0)
    const feedback = draft.feedback ?? sub.feedback ?? ''
    const { error } = await supabase
      .from('submissions')
      .update({
        score,
        feedback,
        status: 'graded',
        graded_by: session.user.id,
        graded_at: new Date().toISOString(),
      })
      .eq('id', sub.id)
    if (error) return setErrorMsg(error.message)
    setStatusMsg('Nilai siswa diperbarui dan disinkronkan realtime.')
    loadAll(session.user.id)
  }

  async function uploadDocument(e) {
    e.preventDefault()
    const schoolId = docForm.school_id || profile?.school_id || schools[0]?.id
    if (!schoolId) return setErrorMsg('Pilih sekolah terlebih dahulu.')
    let filePath = `${schoolId}/${docForm.category}/${session.user.id}/${Date.now()}_${docForm.title.replace(/\s+/g, '_')}`
    let fileUrl = null
    let mimeType = 'application/octet-stream'
    let fileSize = 0

    if (docForm.file) {
      filePath = `${schoolId}/${docForm.category}/${session.user.id}/${Date.now()}_${docForm.file.name}`
      mimeType = docForm.file.type || mimeType
      fileSize = docForm.file.size
      const { error: upErr } = await supabase.storage.from('edusync-files').upload(filePath, docForm.file, { upsert: true })
      if (upErr) return setErrorMsg(upErr.message)
      const { data: signed } = await supabase.storage.from('edusync-files').createSignedUrl(filePath, 60 * 60 * 24 * 365)
      fileUrl = signed?.signedUrl || null
    }

    const { error } = await supabase.from('documents').insert({
      school_id: schoolId,
      class_id: docForm.class_id || null,
      uploaded_by: session.user.id,
      title: docForm.title,
      category: docForm.category,
      visibility: docForm.visibility,
      file_path: filePath,
      file_url: fileUrl,
      mime_type: mimeType,
      file_size_bytes: fileSize,
    })
    if (error) return setErrorMsg(error.message)
    setDocForm({ school_id: '', class_id: '', title: '', category: 'administrasi', visibility: 'public_school', file: null })
    setStatusMsg('Dokumen berhasil diunggah ke Supabase Storage.')
    loadAll(session.user.id)
  }

  async function updateUserRole(targetUser, nextRole, nextSchoolId) {
    const { error } = await supabase
      .from('profiles')
      .update({ role: nextRole, school_id: nextSchoolId || null })
      .eq('id', targetUser.id)
    if (error) return setErrorMsg(error.message)
    setStatusMsg(`Role ${targetUser.full_name} diperbarui ke ${ROLE_LABELS[nextRole]}.`)
    loadAll(session.user.id)
  }

  async function deleteRow(table, id) {
    const { error } = await supabase.from(table).delete().eq('id', id)
    if (error) return setErrorMsg(error.message)
    setStatusMsg(`Data pada ${table} dihapus.`)
    loadAll(session.user.id)
  }

  if (!isConfigured) {
    return (
      <div className="auth-shell">
        <div className="auth-card">
          <h2>Konfigurasi Website Admin Diperlukan</h2>
          <p>
            Salin <code>.env.example</code> menjadi <code>.env</code> dan isi{' '}
            <code>VITE_SUPABASE_PUBLISHABLE_KEY</code> dari Supabase Dashboard ({supabaseUrl}).
          </p>
          <p className="badge badge-warn">Jangan pernah memakai Service Role Key di frontend!</p>
        </div>
      </div>
    )
  }

  if (authLoading && !session) {
    return (
      <div className="auth-shell">
        <div className="auth-card">
          <h2>Memeriksa Sesi Supabase…</h2>
          <p style={{ margin: 0, color: 'var(--muted)' }}>
            Menghubungkan ke {supabaseUrl}
          </p>
        </div>
      </div>
    )
  }

  if (!session) {
    return (
      <div className="auth-shell">
        <form className="auth-card" onSubmit={handleLogin}>
          <div>
            <span className="badge">Supabase Cloud Connected</span>
            <h2 style={{ marginBottom: 4 }}>EduSync Admin Portal</h2>
            <p style={{ margin: 0, color: 'var(--muted)', fontSize: '0.9rem' }}>
              Masuk dengan akun Super Admin, Admin Sekolah, atau Guru.
            </p>
          </div>
          <label>
            Email
            <input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} placeholder="admin@sekolah.sch.id" />
          </label>
          <label>
            Kata Sandi
            <input type="password" required value={password} onChange={(e) => setPassword(e.target.value)} placeholder="••••••••" />
          </label>
          {(authError || errorMsg) && <div className="badge badge-warn">{authError || errorMsg}</div>}
          {connResult && (
            <div className={`badge ${connResult.ok ? '' : 'badge-warn'}`}>{connResult.text}</div>
          )}
          <button className="btn btn-primary" type="submit" disabled={authLoading}>
            {authLoading ? 'Memproses...' : 'Masuk ke Panel Admin'}
          </button>
          <button
            className="btn btn-outline"
            type="button"
            disabled={testingConn}
            onClick={testConnection}
          >
            {testingConn ? 'Menguji Koneksi...' : 'Tes Koneksi Database'}
          </button>
        </form>
      </div>
    )
  }

  const navItems = [
    { id: 'dashboard', label: 'Dashboard Statistik', icon: BarChart3 },
    { id: 'users', label: 'Akun & Role', icon: Users },
    { id: 'schools', label: 'Sekolah & Kelas', icon: Building2 },
    { id: 'materials', label: 'Materi', icon: BookOpen },
    { id: 'assignments', label: 'Tugas', icon: ClipboardList },
    { id: 'grades', label: 'Nilai Siswa', icon: GraduationCap },
    { id: 'documents', label: 'Dokumen', icon: FileText },
    { id: 'reports', label: 'Laporan & Ekspor', icon: Download },
    { id: 'audit', label: 'Riwayat Aktivitas', icon: History },
  ]

  return (
    <div className="layout">
      <aside className={`sidebar ${sidebarOpen ? 'open' : ''}`}>
        <div className="sidebar-brand">
          <h1>EduSync Cloud</h1>
          <p>{profile?.full_name || session.user.email}</p>
          <p style={{ opacity: 0.95, fontWeight: 600 }}>{ROLE_LABELS[role] || 'Memuat role...'}</p>
        </div>
        {navItems.map((item) => {
          const Icon = item.icon
          return (
            <button
              key={item.id}
              className={`nav-btn ${activeTab === item.id ? 'active' : ''}`}
              onClick={() => {
                setActiveTab(item.id)
                setSidebarOpen(false)
              }}
            >
              <Icon size={18} />
              <span>{item.label}</span>
            </button>
          )
        })}
        <button className="nav-btn" style={{ marginTop: 'auto' }} onClick={handleLogout}>
          <LogOut size={18} />
          <span>Keluar</span>
        </button>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <button className="btn btn-outline mobile-menu-btn" onClick={() => setSidebarOpen((v) => !v)}>
              <Menu size={18} />
            </button>
            <strong>{navItems.find((n) => n.id === activeTab)?.label}</strong>
            <span className={`badge ${realtimeConnected ? '' : 'badge-warn'}`}>
              {realtimeConnected ? 'Realtime Aktif' : 'Menghubungkan Realtime'}
            </span>
          </div>
          <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
            <button className="btn btn-outline" type="button" onClick={testConnection} disabled={testingConn}>
              <ShieldCheck size={16} />
              <span>{testingConn ? 'Menguji...' : 'Tes Koneksi'}</span>
            </button>
            <button className="btn btn-outline" onClick={() => loadAll(session.user.id)} disabled={loading}>
              <RefreshCw size={16} />
              <span>Refresh</span>
            </button>
          </div>
        </header>

        <main className="content">
          {!isStaff && role && (
            <div className="card" style={{ borderColor: 'var(--amber)' }}>
              <strong>Akses Terbatas ({ROLE_LABELS[role]})</strong> — Akun Siswa hanya dapat melihat data kelasnya sendiri melalui RLS. Hubungi Admin/Super Admin untuk penugasan role Guru/Admin.
            </div>
          )}
          {connResult && (
            <div className={`badge ${connResult.ok ? '' : 'badge-warn'}`}>{connResult.text}</div>
          )}
          {statusMsg && <div className="badge">{statusMsg}</div>}
          {errorMsg && <div className="badge badge-warn">{errorMsg}</div>}

          {activeTab === 'dashboard' && (
            <>
              <div className="stats-grid">
                <div className="stat-card"><span>Sekolah</span><strong>{stats.schools}</strong></div>
                <div className="stat-card"><span>Kelas</span><strong>{stats.classes}</strong></div>
                <div className="stat-card"><span>Pengguna</span><strong>{stats.users}</strong></div>
                <div className="stat-card"><span>Materi</span><strong>{stats.materials}</strong></div>
                <div className="stat-card"><span>Tugas</span><strong>{stats.assignments}</strong></div>
                <div className="stat-card"><span>Rata-Rata Nilai</span><strong>{stats.avgScore}</strong></div>
                <div className="stat-card"><span>Dokumen</span><strong>{stats.documents}</strong></div>
              </div>
              <div className="card">
                <h3 style={{ marginTop: 0 }}>Aktivitas Multi-Device Terbaru</h3>
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Waktu</th><th>Aktor</th><th>Role</th><th>Aksi</th><th>Tabel</th></tr></thead>
                    <tbody>
                      {auditLogs.slice(0, 12).map((l) => (
                        <tr key={l.id}>
                          <td>{new Date(l.created_at).toLocaleString('id-ID')}</td>
                          <td>{l.actor_email}</td>
                          <td><span className="badge">{l.actor_role}</span></td>
                          <td>{l.action}</td>
                          <td>{l.table_name}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </>
          )}

          {activeTab === 'users' && (
            <div className="card">
              <h3 style={{ marginTop: 0 }}>Pengelolaan Akun & Pengaturan Role (4 Tingkatan)</h3>
              <div className="table-wrap">
                <table>
                  <thead><tr><th>Nama</th><th>Email</th><th>NIP/NISN</th><th>Sekolah</th><th>Role</th><th>Aksi</th></tr></thead>
                  <tbody>
                    {profiles.map((u) => (
                      <tr key={u.id}>
                        <td>{u.full_name}</td>
                        <td>{u.email}</td>
                        <td>{u.nip_nisn || '-'}</td>
                        <td>
                          <select
                            disabled={!isAdmin}
                            value={u.school_id || ''}
                            onChange={(e) => updateUserRole(u, u.role, e.target.value)}
                          >
                            <option value="">-- Belum Ada --</option>
                            {schools.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                          </select>
                        </td>
                        <td>
                          <select
                            disabled={!isAdmin || (!isSuperAdmin && u.role === 'super_admin')}
                            value={u.role}
                            onChange={(e) => updateUserRole(u, e.target.value, u.school_id)}
                          >
                            {isSuperAdmin && <option value="super_admin">Super Admin</option>}
                            <option value="admin">Admin Sekolah</option>
                            <option value="guru">Guru</option>
                            <option value="siswa">Siswa</option>
                          </select>
                        </td>
                        <td><span className="badge"><ShieldCheck size={14} /> RLS Verified</span></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {activeTab === 'schools' && (
            <>
              {isAdmin && (
                <form className="card" onSubmit={createSchool}>
                  <h3 style={{ marginTop: 0 }}>Tambah Sekolah</h3>
                  <div className="form-grid">
                    <input required placeholder="Nama Sekolah" value={schoolForm.name} onChange={(e) => setSchoolForm({ ...schoolForm, name: e.target.value })} />
                    <input placeholder="NPSN" value={schoolForm.npsn} onChange={(e) => setSchoolForm({ ...schoolForm, npsn: e.target.value })} />
                    <input placeholder="Alamat" value={schoolForm.address} onChange={(e) => setSchoolForm({ ...schoolForm, address: e.target.value })} />
                    <input placeholder="Telepon" value={schoolForm.phone} onChange={(e) => setSchoolForm({ ...schoolForm, phone: e.target.value })} />
                  </div>
                  <button className="btn btn-primary" style={{ marginTop: 12 }} type="submit">Simpan Sekolah</button>
                </form>
              )}
              {isAdmin && (
                <form className="card" onSubmit={createClass}>
                  <h3 style={{ marginTop: 0 }}>Tambah Kelas</h3>
                  <div className="form-grid">
                    <select required value={classForm.school_id} onChange={(e) => setClassForm({ ...classForm, school_id: e.target.value })}>
                      <option value="">Pilih Sekolah</option>
                      {schools.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                    </select>
                    <input required placeholder="Nama Kelas (cth: VII-A)" value={classForm.name} onChange={(e) => setClassForm({ ...classForm, name: e.target.value })} />
                    <input placeholder="Tingkat" value={classForm.grade_level} onChange={(e) => setClassForm({ ...classForm, grade_level: e.target.value })} />
                    <select value={classForm.teacher_id} onChange={(e) => setClassForm({ ...classForm, teacher_id: e.target.value })}>
                      <option value="">Pilih Wali/Guru</option>
                      {profiles.filter((p) => p.role === 'guru').map((g) => <option key={g.id} value={g.id}>{g.full_name}</option>)}
                    </select>
                  </div>
                  <button className="btn btn-primary" style={{ marginTop: 12 }} type="submit">Simpan Kelas</button>
                </form>
              )}
              <div className="card">
                <h3 style={{ marginTop: 0 }}>Daftar Sekolah & Kelas</h3>
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Kelas</th><th>Sekolah</th><th>Tingkat</th><th>Tahun Ajaran</th><th>Aksi</th></tr></thead>
                    <tbody>
                      {classes.map((c) => (
                        <tr key={c.id}>
                          <td><strong>{c.name}</strong></td>
                          <td>{schools.find((s) => s.id === c.school_id)?.name || '-'}</td>
                          <td>{c.grade_level}</td>
                          <td>{c.academic_year}</td>
                          <td>{isAdmin && <button className="btn btn-danger" onClick={() => deleteRow('classes', c.id)}>Hapus</button>}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </>
          )}

          {activeTab === 'materials' && (
            <>
              {isStaff && (
                <form className="card" onSubmit={createMaterial}>
                  <h3 style={{ marginTop: 0 }}>Tambah Materi Pembelajaran</h3>
                  <div className="form-grid">
                    <select required value={materialForm.class_id} onChange={(e) => setMaterialForm({ ...materialForm, class_id: e.target.value })}>
                      <option value="">Pilih Kelas</option>
                      {classes.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                    </select>
                    <input required placeholder="Judul Materi" value={materialForm.title} onChange={(e) => setMaterialForm({ ...materialForm, title: e.target.value })} />
                    <input placeholder="Mata Pelajaran" value={materialForm.subject} onChange={(e) => setMaterialForm({ ...materialForm, subject: e.target.value })} />
                    <input placeholder="Ringkasan" value={materialForm.description} onChange={(e) => setMaterialForm({ ...materialForm, description: e.target.value })} />
                  </div>
                  <textarea rows={3} style={{ marginTop: 10 }} placeholder="Isi lengkap materi..." value={materialForm.content_body} onChange={(e) => setMaterialForm({ ...materialForm, content_body: e.target.value })} />
                  <button className="btn btn-primary" style={{ marginTop: 12 }} type="submit">Publikasikan Materi</button>
                </form>
              )}
              <div className="card">
                <h3 style={{ marginTop: 0 }}>Daftar Materi</h3>
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Judul</th><th>Mapel</th><th>Kelas</th><th>Versi</th><th>Aksi</th></tr></thead>
                    <tbody>
                      {materials.map((m) => (
                        <tr key={m.id}>
                          <td><strong>{m.title}</strong><div style={{ color: 'var(--muted)', fontSize: '0.82rem' }}>{m.description}</div></td>
                          <td>{m.subject}</td>
                          <td>{classes.find((c) => c.id === m.class_id)?.name || '-'}</td>
                          <td>v{m.version}</td>
                          <td>{isStaff && <button className="btn btn-danger" onClick={() => deleteRow('materials', m.id)}>Hapus</button>}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </>
          )}

          {activeTab === 'assignments' && (
            <>
              {isStaff && (
                <form className="card" onSubmit={createAssignment}>
                  <h3 style={{ marginTop: 0 }}>Buat Tugas Baru</h3>
                  <div className="form-grid">
                    <select required value={assignmentForm.class_id} onChange={(e) => setAssignmentForm({ ...assignmentForm, class_id: e.target.value })}>
                      <option value="">Pilih Kelas</option>
                      {classes.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                    </select>
                    <input required placeholder="Judul Tugas" value={assignmentForm.title} onChange={(e) => setAssignmentForm({ ...assignmentForm, title: e.target.value })} />
                    <input placeholder="Mata Pelajaran" value={assignmentForm.subject} onChange={(e) => setAssignmentForm({ ...assignmentForm, subject: e.target.value })} />
                    <input type="number" placeholder="Skor Maksimal" value={assignmentForm.max_score} onChange={(e) => setAssignmentForm({ ...assignmentForm, max_score: e.target.value })} />
                  </div>
                  <textarea rows={3} style={{ marginTop: 10 }} placeholder="Instruksi tugas..." value={assignmentForm.instructions} onChange={(e) => setAssignmentForm({ ...assignmentForm, instructions: e.target.value })} />
                  <button className="btn btn-primary" style={{ marginTop: 12 }} type="submit">Buat Tugas</button>
                </form>
              )}
              <div className="card">
                <h3 style={{ marginTop: 0 }}>Daftar Tugas</h3>
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Judul</th><th>Mapel</th><th>Kelas</th><th>Skor Maks</th><th>Aksi</th></tr></thead>
                    <tbody>
                      {assignments.map((a) => (
                        <tr key={a.id}>
                          <td><strong>{a.title}</strong></td>
                          <td>{a.subject}</td>
                          <td>{classes.find((c) => c.id === a.class_id)?.name || '-'}</td>
                          <td>{a.max_score}</td>
                          <td>{isStaff && <button className="btn btn-danger" onClick={() => deleteRow('assignments', a.id)}>Hapus</button>}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </>
          )}

          {activeTab === 'grades' && (
            <div className="card">
              <h3 style={{ marginTop: 0 }}>Pengelolaan Pengumpulan & Nilai Siswa</h3>
              <div className="table-wrap">
                <table>
                  <thead><tr><th>Tugas</th><th>Siswa</th><th>Jawaban</th><th>Nilai</th><th>Catatan</th><th>Simpan</th></tr></thead>
                  <tbody>
                    {submissions.map((s) => {
                      const task = assignments.find((a) => a.id === s.assignment_id)
                      const student = profiles.find((p) => p.id === s.student_id)
                      const draft = gradeDrafts[s.id] || {}
                      return (
                        <tr key={s.id}>
                          <td>{task?.title || '-'}</td>
                          <td>{student?.full_name || student?.email || '-'}</td>
                          <td style={{ maxWidth: 260 }}>{s.answer_text}</td>
                          <td style={{ width: 100 }}>
                            <input
                              type="number"
                              min="0"
                              max="100"
                              value={draft.score ?? s.score ?? ''}
                              onChange={(e) => setGradeDrafts({ ...gradeDrafts, [s.id]: { ...draft, score: e.target.value } })}
                            />
                          </td>
                          <td>
                            <input
                              placeholder="Umpan balik..."
                              value={draft.feedback ?? s.feedback ?? ''}
                              onChange={(e) => setGradeDrafts({ ...gradeDrafts, [s.id]: { ...draft, feedback: e.target.value } })}
                            />
                          </td>
                          <td>
                            {isStaff && <button className="btn btn-primary" onClick={() => saveGrade(s)}>Simpan</button>}
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {activeTab === 'documents' && (
            <>
              {isStaff && (
                <form className="card" onSubmit={uploadDocument}>
                  <h3 style={{ marginTop: 0 }}>Unggah Dokumen ke Supabase Storage</h3>
                  <div className="form-grid">
                    <select value={docForm.school_id} onChange={(e) => setDocForm({ ...docForm, school_id: e.target.value })}>
                      <option value="">Sekolah Default</option>
                      {schools.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                    </select>
                    <input required placeholder="Judul Dokumen" value={docForm.title} onChange={(e) => setDocForm({ ...docForm, title: e.target.value })} />
                    <select value={docForm.category} onChange={(e) => setDocForm({ ...docForm, category: e.target.value })}>
                      <option value="administrasi">Administrasi</option>
                      <option value="silabus">Silabus</option>
                      <option value="rpp">RPP / Modul Ajar</option>
                      <option value="sertifikat">Sertifikat</option>
                      <option value="lainnya">Lainnya</option>
                    </select>
                    <input type="file" onChange={(e) => setDocForm({ ...docForm, file: e.target.files?.[0] || null })} />
                  </div>
                  <button className="btn btn-primary" style={{ marginTop: 12 }} type="submit">Unggah Dokumen</button>
                </form>
              )}
              <div className="card">
                <h3 style={{ marginTop: 0 }}>Arsip Dokumen Cloud</h3>
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Judul</th><th>Kategori</th><th>Ukuran</th><th>Tautan</th><th>Aksi</th></tr></thead>
                    <tbody>
                      {documents.map((d) => (
                        <tr key={d.id}>
                          <td><strong>{d.title}</strong></td>
                          <td><span className="badge">{d.category}</span></td>
                          <td>{Math.round((d.file_size_bytes || 0) / 1024)} KB</td>
                          <td>{d.file_url ? <a href={d.file_url} target="_blank" rel="noreferrer">Buka Berkas</a> : '-'}</td>
                          <td>{isStaff && <button className="btn btn-danger" onClick={() => deleteRow('documents', d.id)}>Hapus</button>}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </>
          )}

          {activeTab === 'reports' && (
            <div className="card">
              <h3 style={{ marginTop: 0 }}>Laporan & Ekspor Data CSV / Cetak</h3>
              <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap' }} className="no-print">
                <button
                  className="btn btn-primary"
                  onClick={() =>
                    downloadCsv(
                      'rekap-nilai-edusync.csv',
                      ['Tugas', 'Siswa', 'Email', 'Status', 'Nilai', 'Catatan', 'Tanggal'],
                      submissions.map((s) => {
                        const t = assignments.find((a) => a.id === s.assignment_id)
                        const p = profiles.find((u) => u.id === s.student_id)
                        return [t?.title, p?.full_name, p?.email, s.status, s.score, s.feedback, s.updated_at]
                      }),
                    )
                  }
                >
                  <Download size={16} /> Ekspor Nilai (CSV)
                </button>
                <button
                  className="btn btn-outline"
                  onClick={() =>
                    downloadCsv(
                      'rekap-pengguna-edusync.csv',
                      ['Nama', 'Email', 'Role', 'NIP/NISN', 'Aktif'],
                      profiles.map((p) => [p.full_name, p.email, p.role, p.nip_nisn, p.is_active]),
                    )
                  }
                >
                  <Download size={16} /> Ekspor Pengguna (CSV)
                </button>
                <button className="btn btn-outline" onClick={() => window.print()}>
                  Cetak Laporan
                </button>
              </div>
            </div>
          )}

          {activeTab === 'audit' && (
            <div className="card">
              <h3 style={{ marginTop: 0 }}>Riwayat Aktivitas Lengkap (Audit Log)</h3>
              <div className="table-wrap">
                <table>
                  <thead><tr><th>Waktu</th><th>Aktor</th><th>Role</th><th>Aksi</th><th>Tabel</th><th>ID Record</th></tr></thead>
                  <tbody>
                    {auditLogs.map((l) => (
                      <tr key={l.id}>
                        <td>{new Date(l.created_at).toLocaleString('id-ID')}</td>
                        <td>{l.actor_email}</td>
                        <td>{l.actor_role}</td>
                        <td><strong>{l.action}</strong></td>
                        <td>{l.table_name}</td>
                        <td style={{ fontFamily: 'monospace', fontSize: '0.8rem' }}>{l.record_id}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </main>
      </div>
    </div>
  )
}