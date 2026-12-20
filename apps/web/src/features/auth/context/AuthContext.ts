import { createContext } from 'react'
import type { SessionData } from '../api/auth-types'

export interface AuthContextValue {
  status:
    | 'INITIALIZING'
    | 'AUTHENTICATED'
    | 'UNAUTHENTICATED'
    | 'RECOVERY_ERROR'
    | 'LOGGING_OUT'
  accessToken: string | null
  sessionId: string | null
  isAuthenticated: boolean
  notice: string | null
  establishSession: (session: SessionData) => void
  retrySession: () => void
  abandonRecovery: () => void
  logout: () => Promise<void>
  logoutAll: () => Promise<void>
}

export const AuthContext = createContext<AuthContextValue | null>(null)
