import { useEffect, useRef, useState, type PropsWithChildren } from 'react'
import { setAuthBridge } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'
import * as authApi from '../api/auth-api'
import type { SessionData } from '../api/auth-types'
import { AuthContext, type AuthContextValue } from './AuthContext'

type AuthStatus = AuthContextValue['status']
interface State {
  status: AuthStatus
  session: SessionData | null
  notice: string | null
}

function isInvalidSession(error: unknown): boolean {
  return (
    error instanceof ApiError &&
    (error.details?.code === 'INVALID_TOKEN' ||
      error.details?.code === 'REFRESH_TOKEN_REUSE' ||
      error.status === 401)
  )
}

function validSession(
  session: SessionData | undefined,
): session is SessionData {
  return (
    !!session &&
    typeof session.accessToken === 'string' &&
    session.accessToken.trim().length > 0 &&
    typeof session.sessionId === 'string' &&
    session.sessionId.trim().length > 0
  )
}

export function AuthProvider({ children }: PropsWithChildren) {
  const [state, setState] = useState<State>({
    status: 'INITIALIZING',
    session: null,
    notice: null,
  })
  const current = useRef(state)
  const inFlight = useRef<Promise<string> | null>(null)
  const epoch = useRef(0)
  const mounted = useRef(false)

  function update(next: State) {
    current.current = next
    if (mounted.current) setState(next)
  }

  function renew(): Promise<string> {
    if (inFlight.current) return inFlight.current
    const generation = epoch.current
    const promise = (async () => {
      try {
        const response = await authApi.refresh()
        if (!validSession(response.data))
          throw new Error('Invalid session response.')
        if (generation !== epoch.current) throw new Error('Session changed.')
        update({
          status: 'AUTHENTICATED',
          session: response.data,
          notice: null,
        })
        return response.data.accessToken
      } catch (error) {
        if (generation === epoch.current) {
          update({
            status: isInvalidSession(error)
              ? 'UNAUTHENTICATED'
              : 'RECOVERY_ERROR',
            session: null,
            notice: null,
          })
        }
        throw error
      }
    })()
    inFlight.current = promise
    void promise
      .finally(() => {
        if (inFlight.current === promise) inFlight.current = null
      })
      .catch(() => {})
    return promise
  }

  useEffect(() => {
    mounted.current = true
    setAuthBridge({
      getToken: () =>
        current.current.status === 'AUTHENTICATED'
          ? (current.current.session?.accessToken ?? null)
          : null,
      getSessionId: () =>
        current.current.status === 'AUTHENTICATED'
          ? (current.current.session?.sessionId ?? null)
          : null,
      refresh: renew,
    })
    if (current.current.status === 'INITIALIZING') void renew().catch(() => {})
    return () => {
      mounted.current = false
      setAuthBridge(null)
    }
    // The coordinator intentionally lives for the lifetime of this provider.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  function establishSession(session: SessionData) {
    if (!validSession(session)) throw new Error('Invalid session response.')
    epoch.current++
    update({ status: 'AUTHENTICATED', session, notice: null })
  }

  function retrySession() {
    if (current.current.status !== 'RECOVERY_ERROR') return
    update({ status: 'INITIALIZING', session: null, notice: null })
    void renew().catch(() => {})
  }

  async function endSession(all: boolean) {
    if (current.current.status === 'LOGGING_OUT') return
    const token = current.current.session?.accessToken
    epoch.current++
    update({ status: 'LOGGING_OUT', session: null, notice: null })
    try {
      if (inFlight.current) await inFlight.current.catch(() => {})
      if (all) {
        if (!token) throw new Error('No active access token.')
        try {
          await authApi.logoutAll(token)
        } catch (error) {
          if (!(error instanceof ApiError) || error.status !== 401) throw error
          const response = await authApi.refresh()
          if (!validSession(response.data)) throw error
          await authApi.logoutAll(response.data.accessToken)
        }
      } else {
        await authApi.logout()
      }
      update({ status: 'UNAUTHENTICATED', session: null, notice: null })
    } catch {
      update({
        status: 'UNAUTHENTICATED',
        session: null,
        notice:
          'Sign-out could not be confirmed by the server. Your local session was cleared; try signing in and signing out again.',
      })
    }
  }

  const value: AuthContextValue = {
    status: state.status,
    accessToken: state.session?.accessToken ?? null,
    sessionId: state.session?.sessionId ?? null,
    isAuthenticated: state.status === 'AUTHENTICATED',
    notice: state.notice,
    establishSession,
    retrySession,
    abandonRecovery: () => {
      if (current.current.status === 'RECOVERY_ERROR') {
        epoch.current++
        update({ status: 'UNAUTHENTICATED', session: null, notice: null })
      }
    },
    logout: () => endSession(false),
    logoutAll: () => endSession(true),
  }
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
