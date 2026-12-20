import axios, { type InternalAxiosRequestConfig } from 'axios'
import { env } from '@/lib/env'
import { normalizeApiError } from './api-error'

const apiOrigin = new URL(env.apiBaseUrl).origin
const apiPath = new URL(env.apiBaseUrl).pathname.replace(/\/+$/, '')

interface AuthBridge {
  getToken: () => string | null
  getSessionId: () => string | null
  refresh: () => Promise<string>
}

let authBridge: AuthBridge | null = null

export function setAuthBridge(bridge: AuthBridge | null) {
  authBridge = bridge
}

interface AuthRequestConfig extends InternalAxiosRequestConfig {
  authTokenUsed?: string
  authSessionId?: string
  authRetried?: boolean
}

function isProtectedApiRequest(config: InternalAxiosRequestConfig): boolean {
  const url = new URL(apiClient.getUri(config), window.location.href)
  return (
    url.origin === apiOrigin &&
    url.pathname.startsWith(`${apiPath}/`) &&
    !url.pathname.startsWith(`${apiPath}/auth/`)
  )
}

export const apiClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 15_000,
  withCredentials: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
  withXSRFToken: (config) => {
    const base = new URL(config.baseURL ?? env.apiBaseUrl, window.location.href)
    return new URL(config.url ?? '', base).origin === apiOrigin
  },
})

apiClient.interceptors.request.use((config: AuthRequestConfig) => {
  const token = authBridge?.getToken()
  if (token && isProtectedApiRequest(config)) {
    config.headers.set('Authorization', `Bearer ${token}`)
    config.authTokenUsed = token
    config.authSessionId = authBridge?.getSessionId() ?? undefined
  }
  return config
})

apiClient.interceptors.response.use(undefined, async (error: unknown) => {
  if (axios.isAxiosError(error)) {
    const config: AuthRequestConfig | undefined = error.config
    const bridge = authBridge
    if (
      config &&
      bridge &&
      error.response?.status === 401 &&
      config.authTokenUsed &&
      config.authSessionId &&
      !config.authRetried &&
      isProtectedApiRequest(config)
    ) {
      const currentToken = bridge.getToken()
      if (currentToken && config.authSessionId === bridge.getSessionId()) {
        config.authRetried = true
        try {
          if (currentToken === config.authTokenUsed) await bridge.refresh()
          if (
            !bridge.getToken() ||
            config.authSessionId !== bridge.getSessionId()
          ) {
            return Promise.reject(normalizeApiError(error))
          }
          if (
            config.method?.toLowerCase() === 'get' ||
            config.method?.toLowerCase() === 'head'
          ) {
            return await apiClient.request(config)
          }
        } catch (refreshError) {
          return Promise.reject(normalizeApiError(refreshError))
        }
      }
    }
  }
  return Promise.reject(normalizeApiError(error))
})
