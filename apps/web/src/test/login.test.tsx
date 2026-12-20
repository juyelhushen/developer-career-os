import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useEffect } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { AuthContextValue } from '@/features/auth/context/AuthContext'
import { AuthProvider } from '@/features/auth/context/AuthProvider'
import { useAuth } from '@/features/auth/hooks/useAuth'
import LoginPage from '@/features/auth/pages/LoginPage'
import type { SessionResponse } from '@/features/auth/api/auth-types'
import { ApiError } from '@/services/api/api-error'

const api = vi.hoisted(() => ({ login: vi.fn(), refresh: vi.fn() }))
vi.mock('@/features/auth/api/auth-api', () => api)

const response: SessionResponse = {
  success: true,
  message: 'Signed in',
  data: {
    accessToken: 'private-access-token',
    tokenType: 'Bearer',
    expiresIn: 900,
    expiresAt: '2026-01-01T00:15:00Z',
    sessionId: '00000000-0000-0000-0000-000000000001',
  },
  timestamp: '2026-01-01T00:00:00Z',
}

let authState: AuthContextValue
function StateObserver() {
  const state = useAuth()
  useEffect(() => {
    authState = state
  }, [state])
  const location = useLocation()
  return <span data-testid="location">{location.pathname}</span>
}

function renderLogin() {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/login']}>
        <StateObserver />
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/dashboard" element={<h1>Dashboard</h1>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>,
  )
}

async function fillCredentials(user: ReturnType<typeof userEvent.setup>) {
  await user.type(screen.getByLabelText('Email address'), 'dev@example.test')
  await user.type(screen.getByLabelText('Password'), 'ExamplePassword@123')
}

beforeEach(() => {
  api.login.mockReset()
  api.login.mockResolvedValue(response)
  api.refresh.mockReset()
  api.refresh.mockRejectedValue(new ApiError('No session', 401))
})

afterEach(() => {
  vi.restoreAllMocks()
})

describe('login integration', () => {
  it('stores the access token only in memory and navigates to the dashboard', async () => {
    const user = userEvent.setup()
    const storage = vi.spyOn(Storage.prototype, 'setItem')
    const log = vi.spyOn(console, 'log')
    const warn = vi.spyOn(console, 'warn')
    const error = vi.spyOn(console, 'error')
    const cookie = vi.spyOn(document, 'cookie', 'get')
    renderLogin()
    expect(authState.isAuthenticated).toBe(false)
    expect(authState.accessToken).toBeNull()
    await fillCredentials(user)
    const password = screen.getByLabelText('Password') as HTMLInputElement
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(
      await screen.findByRole('heading', { name: 'Dashboard' }),
    ).toBeInTheDocument()
    expect(screen.getByTestId('location')).toHaveTextContent('/dashboard')
    expect(api.login).toHaveBeenCalledOnce()
    expect(api.login).toHaveBeenCalledWith({
      email: 'dev@example.test',
      password: 'ExamplePassword@123',
    })
    expect(password.value).toBe('')
    expect(authState.isAuthenticated).toBe(true)
    expect(authState.accessToken).toBe('private-access-token')
    expect(storage).not.toHaveBeenCalled()
    expect(cookie).not.toHaveBeenCalled()
    expect(document.body).not.toHaveTextContent('private-access-token')
    expect(log).not.toHaveBeenCalled()
    expect(warn).not.toHaveBeenCalled()
    expect(error).not.toHaveBeenCalled()
  })

  it('shows a generic invalid-credentials message and preserves the email', async () => {
    const user = userEvent.setup()
    api.login.mockRejectedValue(new ApiError('internal details', 401))
    renderLogin()
    await fillCredentials(user)
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Email or password is incorrect.',
    )
    expect(screen.getByLabelText('Email address')).toHaveValue(
      'dev@example.test',
    )
    expect(screen.getByLabelText('Password')).toHaveValue('')
    expect(screen.getByTestId('location')).toHaveTextContent('/login')
    expect(authState.accessToken).toBeNull()
    expect(document.body).not.toHaveTextContent('internal details')
  })

  it.each([
    ['network failure', new ApiError('internal network failure')],
    ['server failure', new ApiError('internal stack trace', 500)],
    ['unexpected failure', new Error('internal exception message')],
  ])('handles %s safely', async (_label, failure) => {
    const user = userEvent.setup()
    api.login.mockRejectedValue(failure)
    renderLogin()
    await fillCredentials(user)
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'We could not complete your request. Please try again.',
    )
    expect(document.body).not.toHaveTextContent(failure.message)
    expect(authState.isAuthenticated).toBe(false)
    expect(screen.getByLabelText('Email address')).toHaveValue(
      'dev@example.test',
    )
    expect(screen.getByLabelText('Password')).toHaveValue('')
  })

  it('disables submission and rejects duplicate events until login finishes', async () => {
    const user = userEvent.setup()
    let resolve!: (value: SessionResponse) => void
    api.login.mockReturnValue(
      new Promise<SessionResponse>((done) => {
        resolve = done
      }),
    )
    renderLogin()
    await fillCredentials(user)
    const button = screen.getByRole('button', { name: 'Sign in' })
    const form = button.closest('form')
    if (!form) throw new Error('Login form not found.')
    await user.click(button)
    expect(
      await screen.findByRole('button', { name: 'Please wait...' }),
    ).toBeDisabled()
    fireEvent.submit(form)
    fireEvent.submit(form)
    expect(api.login).toHaveBeenCalledOnce()
    resolve(response)
    await waitFor(() =>
      expect(screen.getByTestId('location')).toHaveTextContent('/dashboard'),
    )
  })

  it('rejects a malformed login response without establishing a session', async () => {
    const user = userEvent.setup()
    api.login.mockResolvedValue({ ...response, data: {} })
    renderLogin()
    await fillCredentials(user)
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'We could not complete your request.',
    )
    expect(authState.accessToken).toBeNull()
    expect(screen.getByTestId('location')).toHaveTextContent('/login')
  })

  it('clears in-memory authentication when the provider is remounted', async () => {
    const user = userEvent.setup()
    const view = renderLogin()
    await fillCredentials(user)
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    await screen.findByRole('heading', { name: 'Dashboard' })
    view.unmount()
    renderLogin()
    expect(authState.isAuthenticated).toBe(false)
    expect(authState.accessToken).toBeNull()
  })
})
