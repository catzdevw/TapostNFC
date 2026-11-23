import { createContext, useContext, useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { api, clearCsrf } from '../lib/api'
import type { Account } from '../lib/api'

type AuthState = {
  account: Account | null
  loading: boolean
  refresh: () => Promise<void>
  signOut: () => Promise<void>
}
const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [account, setAccount] = useState<Account | null>(null)
  const [loading, setLoading] = useState(true)
  async function refresh() {
    try { setAccount(await api.get<Account>('/auth/me')) }
    catch { setAccount(null) }
    finally { setLoading(false) }
  }
  useEffect(() => { void refresh() }, [])

  async function signOut() {
    await api.post('/auth/logout')
    clearCsrf()
    setAccount(null)
  }
  return <AuthContext.Provider value={{ account, loading, refresh, signOut }}>
    {children}
  </AuthContext.Provider>
}

export function useAuth() {
  const state = useContext(AuthContext)
  if (!state) throw new Error('useAuth must run inside AuthProvider')
  return state
}
