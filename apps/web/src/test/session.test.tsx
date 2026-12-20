import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import {
  AxiosError,
  type AxiosAdapter,
  type InternalAxiosRequestConfig,
} from 'axios'
import { StrictMode } from 'react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { AppRouter } from '@/app/router'
import { QueryProvider } from '@/app/providers/QueryProvider'
import { AuthProvider } from '@/features/auth/context/AuthProvider'
import { useAuth } from '@/features/auth/hooks/useAuth'
import { apiClient } from '@/services/api/api-client'

const originalAdapter = apiClient.defaults.adapter
const session = (token: string) => ({
  success: true,
  message: 'ok',
  timestamp: '2026-01-01',
  data: {
    accessToken: token,
    tokenType: 'Bearer',
    expiresIn: 900,
    expiresAt: '2026-01-01T00:15:00Z',
    sessionId: 'session-one',
  },
})
type Handler = (config: InternalAxiosRequestConfig) => Promise<unknown>
let handler: Handler
let calls: InternalAxiosRequestConfig[]

function failure(
  config: InternalAxiosRequestConfig,
  status: number,
  code: string,
) {
  return new AxiosError('request failed', undefined, config, undefined, {
    status,
    statusText: 'Error',
    config,
    headers: {},
    data: {
      success: false,
      code,
      message: 'private error',
      errors: [],
      timestamp: '2026-01-01',
    },
  })
}

function Controls() {
  const { status, sessionId, logout, logoutAll } = useAuth()
  return (
    <div>
      <span data-testid="state">{status}</span>
      <span data-testid="session">{sessionId}</span>
      <button
        onClick={() => {
          void logout()
        }}
      >
        Test logout
      </button>
      <button
        onClick={() => {
          void logoutAll()
        }}
      >
        Test logout all
      </button>
    </div>
  )
}

function renderSession(path = '/dashboard') {
  return render(
    <StrictMode>
      <QueryProvider>
        <AuthProvider>
          <MemoryRouter initialEntries={[path]}>
            <Controls />
            <AppRouter />
          </MemoryRouter>
        </AuthProvider>
      </QueryProvider>
    </StrictMode>,
  )
}

beforeEach(() => {
  calls = []
  document.cookie = 'XSRF-TOKEN=csrf-example; Path=/'
  handler = async (config) => {
    if (config.url === '/auth/refresh') return session('initial-token')
    return { success: true, data: null, message: 'ok', timestamp: '2026-01-01' }
  }
  const adapter: AxiosAdapter = async (config) => {
    calls.push(config)
    return {
      data: await handler(config),
      status: 200,
      statusText: 'OK',
      headers: {},
      config,
    }
  }
  apiClient.defaults.adapter = adapter
})

afterEach(() => {
  apiClient.defaults.adapter = originalAdapter
  document.cookie = 'XSRF-TOKEN=; Max-Age=0; Path=/'
})

describe('session lifecycle', () => {
  it('waits for one StrictMode initialization and renders protected content only afterward', async () => {
    let resolve!: (value: unknown) => void
    handler = async (config) =>
      config.url === '/auth/refresh'
        ? new Promise((done) => {
            resolve = done
          })
        : {}
    renderSession()
    expect(screen.getByTestId('state')).toHaveTextContent('INITIALIZING')
    expect(
      screen.queryByText('A clearer path forward.'),
    ).not.toBeInTheDocument()
    await waitFor(() =>
      expect(calls.filter((call) => call.url === '/auth/refresh')).toHaveLength(
        1,
      ),
    )
    await act(async () => {
      resolve(session('initial-token'))
    })
    expect(
      await screen.findByText('A clearer path forward.'),
    ).toBeInTheDocument()
    expect(screen.getByTestId('session')).toHaveTextContent('session-one')
  })

  it('redirects an invalid session to login and restores the requested destination after login', async () => {
    handler = async (config) => {
      if (config.url === '/auth/refresh')
        throw failure(config, 400, 'INVALID_TOKEN')
      if (config.url === '/auth/login') return session('login-token')
      return {}
    }
    renderSession('/jobs?filter=remote')
    const user = userEvent.setup()
    expect(
      await screen.findByRole('heading', { name: 'Welcome back' }),
    ).toBeInTheDocument()
    await user.type(screen.getByLabelText('Email address'), 'dev@example.test')
    await user.type(screen.getByLabelText('Password'), 'ExamplePassword@123')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(
      await screen.findByRole('heading', { name: 'Discover Jobs' }),
    ).toBeInTheDocument()
    expect(screen.getByTestId('state')).toHaveTextContent('AUTHENTICATED')
  })

  it.each(['/login', '/register'])(
    'redirects authenticated users away from %s',
    async (path) => {
      renderSession(path)
      expect(
        await screen.findByText('A clearer path forward.'),
      ).toBeInTheDocument()
    },
  )

  it('does not assume a network failure means revocation and requires an explicit retry', async () => {
    handler = async (config) => {
      if (config.url === '/auth/refresh')
        throw new AxiosError('offline', 'ERR_NETWORK', config)
      return {}
    }
    renderSession()
    expect(
      await screen.findByRole('heading', {
        name: 'Unable to restore your session',
      }),
    ).toBeInTheDocument()
    expect(
      screen.queryByText('A clearer path forward.'),
    ).not.toBeInTheDocument()
    expect(calls.filter((call) => call.url === '/auth/refresh')).toHaveLength(1)
    handler = async (config) =>
      config.url === '/auth/refresh' ? session('new-token') : {}
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(
      await screen.findByText('A clearer path forward.'),
    ).toBeInTheDocument()
  })

  it('shares a refresh across concurrent 401 responses and retries safe requests once', async () => {
    let refreshes = 0
    let release!: (value: unknown) => void
    handler = async (config) => {
      if (config.url === '/auth/refresh') {
        refreshes++
        return refreshes === 1
          ? session('initial-token')
          : new Promise((done) => {
              release = done
            })
      }
      if (config.url?.startsWith('/career/')) {
        if (config.headers.get('Authorization') === 'Bearer initial-token')
          throw failure(config, 401, 'EXPIRED')
        return {}
      }
      return {}
    }
    renderSession()
    await screen.findByText('A clearer path forward.')
    let first!: Promise<unknown>
    let second!: Promise<unknown>
    await act(async () => {
      first = apiClient.get('/career/one')
      second = apiClient.get('/career/two')
      await waitFor(() => expect(refreshes).toBe(2))
      release(session('rotated-token'))
      await Promise.all([first, second])
    })
    expect(refreshes).toBe(2)
    const protectedCalls = calls.filter((call) =>
      call.url?.startsWith('/career/'),
    )
    expect(protectedCalls).toHaveLength(4)
    expect(
      protectedCalls.filter(
        (call) => call.headers.get('Authorization') === 'Bearer rotated-token',
      ),
    ).toHaveLength(2)
  })

  it('does not replay writes or leak bearer tokens to external hosts', async () => {
    let refreshes = 0
    handler = async (config) => {
      if (config.url === '/auth/refresh')
        return session(++refreshes === 1 ? 'initial-token' : 'rotated-token')
      if (config.url === '/career/write') throw failure(config, 401, 'EXPIRED')
      return {}
    }
    renderSession()
    await screen.findByText('A clearer path forward.')
    await act(async () => {
      await expect(apiClient.post('/career/write', {})).rejects.toBeDefined()
    })
    await apiClient.get('https://outside.example/resource')
    expect(calls.filter((call) => call.url === '/career/write')).toHaveLength(1)
    expect(
      calls
        .find((call) => call.url?.includes('outside.example'))
        ?.headers.get('Authorization'),
    ).toBeUndefined()
    expect(refreshes).toBe(2)
  })

  it('clears authentication when refresh reports replay and does not recurse', async () => {
    let refreshes = 0
    handler = async (config) => {
      if (config.url === '/auth/refresh') {
        if (++refreshes === 1) return session('initial-token')
        throw failure(config, 401, 'REFRESH_TOKEN_REUSE')
      }
      if (config.url === '/career') throw failure(config, 401, 'EXPIRED')
      return {}
    }
    renderSession()
    await screen.findByText('A clearer path forward.')
    await act(async () => {
      await expect(apiClient.get('/career')).rejects.toBeDefined()
    })
    expect(
      await screen.findByRole('heading', { name: 'Welcome back' }),
    ).toBeInTheDocument()
    expect(refreshes).toBe(2)
    expect(calls.filter((call) => call.url === '/career')).toHaveLength(1)
  })

  it('does not refresh recursively after the retried request or on login failure', async () => {
    let refreshes = 0
    handler = async (config) => {
      if (config.url === '/auth/refresh')
        return session(++refreshes === 1 ? 'initial-token' : 'rotated-token')
      if (config.url === '/career' || config.url === '/auth/login')
        throw failure(config, 401, 'AUTHENTICATION_FAILED')
      return {}
    }
    renderSession()
    await screen.findByText('A clearer path forward.')
    await act(async () => {
      await expect(apiClient.get('/career')).rejects.toBeDefined()
    })
    expect(calls.filter((call) => call.url === '/career')).toHaveLength(2)
    await expect(apiClient.post('/auth/login', {})).rejects.toBeDefined()
    expect(refreshes).toBe(2)
  })

  it.each([
    ['Test logout', '/auth/logout'],
    ['Test logout all', '/auth/logout-all'],
  ])('clears local state and calls %s', async (button, endpoint) => {
    renderSession()
    await screen.findByText('A clearer path forward.')
    await userEvent.click(screen.getByRole('button', { name: button }))
    expect(
      await screen.findByRole('heading', { name: 'Welcome back' }),
    ).toBeInTheDocument()
    expect(screen.getByTestId('state')).toHaveTextContent('UNAUTHENTICATED')
    expect(calls.filter((call) => call.url === endpoint)).toHaveLength(1)
  })

  it('warns when server logout fails and still clears the local session', async () => {
    handler = async (config) => {
      if (config.url === '/auth/refresh') return session('initial-token')
      if (config.url === '/auth/logout')
        throw new AxiosError('offline', 'ERR_NETWORK', config)
      return {}
    }
    renderSession()
    await screen.findByText('A clearer path forward.')
    await userEvent.click(screen.getByRole('button', { name: 'Test logout' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Sign-out could not be confirmed',
    )
    expect(screen.getByTestId('state')).toHaveTextContent('UNAUTHENTICATED')
  })

  it('refreshes an expired access token once to revoke all sessions', async () => {
    let refreshes = 0
    let attempts = 0
    handler = async (config) => {
      if (config.url === '/auth/refresh')
        return session(++refreshes === 1 ? 'initial-token' : 'rotated-token')
      if (config.url === '/auth/logout-all' && ++attempts === 1)
        throw failure(config, 401, 'EXPIRED')
      return {}
    }
    renderSession()
    await screen.findByText('A clearer path forward.')
    await userEvent.click(
      screen.getByRole('button', { name: 'Test logout all' }),
    )
    expect(
      await screen.findByRole('heading', { name: 'Welcome back' }),
    ).toBeInTheDocument()
    expect(refreshes).toBe(2)
    expect(attempts).toBe(2)
    expect(
      calls
        .filter((call) => call.url === '/auth/logout-all')[1]
        ?.headers.get('Authorization'),
    ).toBe('Bearer rotated-token')
  })

  it('does not restore a session after logout races a refresh', async () => {
    let refreshes = 0
    let release!: (value: unknown) => void
    handler = async (config) => {
      if (config.url === '/auth/refresh') {
        return ++refreshes === 1
          ? session('initial-token')
          : new Promise((done) => {
              release = done
            })
      }
      if (config.url === '/career') throw failure(config, 401, 'EXPIRED')
      return {}
    }
    renderSession()
    await screen.findByText('A clearer path forward.')
    let request!: Promise<unknown>
    await act(async () => {
      request = apiClient.get('/career').catch(() => undefined)
      await waitFor(() => expect(refreshes).toBe(2))
    })
    await userEvent.click(screen.getByRole('button', { name: 'Test logout' }))
    await act(async () => {
      release(session('rotated-token'))
      await request
    })
    expect(
      await screen.findByRole('heading', { name: 'Welcome back' }),
    ).toBeInTheDocument()
    expect(screen.getByTestId('state')).toHaveTextContent('UNAUTHENTICATED')
    expect(calls.filter((call) => call.url === '/career')).toHaveLength(1)
    expect(calls.filter((call) => call.url === '/auth/logout')).toHaveLength(1)
  })
})
