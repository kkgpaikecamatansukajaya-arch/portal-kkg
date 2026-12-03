import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { createSupabaseClient, isSupabaseConfigured, SUPABASE_URL } from '../lib/supabase'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const supabase = useMemo(() => createSupabaseClient(), [])
  const [session, setSession] = useState(null)
  const [profile, setProfile] = useState(null)
  const [role, setRole] = useState(null)
  const [authLoading, setAuthLoading] = useState(Boolean(supabase))
  const [authError, setAuthError] = useState('')

  const fetchUserProfile = useCallback(
    async (userId) => {
      if (!supabase || !userId) {
        setProfile(null)
        setRole(null)
        return null
      }
      const { data, error } = await supabase
        .from('profiles')
        .select('*')
        .eq('id', userId)
        .maybeSingle()

      if (error) {
        setAuthError(error.message || 'Gagal memuat profil pengguna.')
        return null
      }

      setProfile(data || null)
      setRole(data?.role ?? 'siswa')
      return data || null
    },
    [supabase],
  )

  useEffect(() => {
    if (!supabase) {
      setAuthLoading(false)
      return undefined
    }

    let mounted = true

    supabase.auth
      .getSession()
      .then(async ({ data, error }) => {
        if (!mounted) return
        if (error) {
          setAuthError(error.message)
        }
        const currentSession = data?.session ?? null
        setSession(currentSession)
        if (currentSession?.user?.id) {
          await fetchUserProfile(currentSession.user.id)
        } else {
          setProfile(null)
          setRole(null)
        }
      })
      .finally(() => {
        if (mounted) setAuthLoading(false)
      })

    const { data: authListener } = supabase.auth.onAuthStateChange((_event, nextSession) => {
      if (!mounted) return
      setSession(nextSession ?? null)
      if (nextSession?.user?.id) {
        fetchUserProfile(nextSession.user.id)
      } else {
        setProfile(null)
        setRole(null)
      }
    })

    return () => {
      mounted = false
      authListener.subscription.unsubscribe()
    }
  }, [supabase, fetchUserProfile])

  useEffect(() => {
    const uid = session?.user?.id
    if (!supabase || !uid) return undefined

    const channel = supabase
      .channel(`auth-profile-${uid}`)
      .on(
        'postgres_changes',
        { event: '*', schema: 'public', table: 'profiles', filter: `id=eq.${uid}` },
        (payload) => {
          if (payload.eventType === 'DELETE') {
            setProfile(null)
            setRole(null)
          } else if (payload.new) {
            setProfile(payload.new)
            setRole(payload.new.role ?? 'siswa')
          }
        },
      )
      .subscribe()

    return () => {
      supabase.removeChannel(channel)
    }
  }, [supabase, session?.user?.id])

  const signIn = useCallback(
    async (email, password) => {
      if (!supabase) {
        return { error: new Error('Supabase client belum terkonfigurasi.') }
      }
      setAuthError('')
      setAuthLoading(true)
      try {
        const result = await supabase.auth.signInWithPassword({
          email: email.trim(),
          password,
        })
        if (result.error) {
          setAuthError(result.error.message)
        } else if (result.data?.user?.id) {
          await fetchUserProfile(result.data.user.id)
        }
        return result
      } finally {
        setAuthLoading(false)
      }
    },
    [supabase, fetchUserProfile],
  )

  const signOut = useCallback(async () => {
    if (!supabase) return
    setAuthError('')
    await supabase.auth.signOut()
    setSession(null)
    setProfile(null)
    setRole(null)
  }, [supabase])

  const refreshProfile = useCallback(async () => {
    if (!session?.user?.id) return null
    return fetchUserProfile(session.user.id)
  }, [session?.user?.id, fetchUserProfile])

  const value = useMemo(
    () => ({
      supabase,
      supabaseUrl: SUPABASE_URL,
      isConfigured: isSupabaseConfigured,
      session,
      user: session?.user ?? null,
      profile,
      role,
      isSuperAdmin: role === 'super_admin',
      isAdmin: role === 'super_admin' || role === 'admin',
      isStaff: role === 'super_admin' || role === 'admin' || role === 'guru',
      authLoading,
      authError,
      signIn,
      signOut,
      refreshProfile,
    }),
    [supabase, session, profile, role, authLoading, authError, signIn, signOut, refreshProfile],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) {
    throw new Error('useAuth harus digunakan di dalam <AuthProvider>.')
  }
  return context
}
