import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AppProviders } from '@/app/providers/AppProviders'
import { AppRouter } from '@/app/router'
import { passwordSchema } from '@/features/auth/schemas/authSchemas'
import { ApiError } from '@/services/api/api-error'

const api = vi.hoisted(() => ({
  register: vi.fn(),
  verifyEmail: vi.fn(),
  resendVerification: vi.fn(),
  forgotPassword: vi.fn(),
  resetPassword: vi.fn(),
  login: vi.fn(),
  refresh: vi.fn(),
}))
vi.mock('@/features/auth/api/auth-api', () => api)

beforeEach(() => {
  vi.resetAllMocks()
  Object.values(api).forEach((fn) =>
    fn.mockResolvedValue({
      success: true,
      message: 'accepted',
      data: null,
      timestamp: '2026-01-01',
    }),
  )
  api.refresh.mockRejectedValue(new ApiError('No session', 401))
})

function renderRoute(path: string) {
  return render(
    <AppProviders>
      <MemoryRouter initialEntries={[path]}>
        <AppRouter />
      </MemoryRouter>
    </AppProviders>,
  )
}

describe('public authentication UI', () => {
  it.each([
    ['/login', 'Welcome back'],
    ['/register', 'Start your next chapter'],
    ['/verify-email', 'Verify your email'],
    ['/forgot-password', 'Forgot your password?'],
    ['/reset-password', 'Choose a new password'],
  ])('renders %s outside the workspace shell', async (path, title) => {
    renderRoute(path)
    expect(
      await screen.findByRole('heading', { level: 1, name: title }),
    ).toBeInTheDocument()
    expect(
      screen.queryByRole('navigation', { name: 'Main navigation' }),
    ).not.toBeInTheDocument()
  })

  it('validates login email and password before authentication', async () => {
    const user = userEvent.setup()
    renderRoute('/login')
    const submit = await screen.findByRole('button', { name: 'Sign in' })
    await user.click(submit)
    expect(
      await screen.findByText('Enter your email address.'),
    ).toBeInTheDocument()
    expect(screen.getByText('Enter your password.')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Email address'), 'invalid')
    await user.type(screen.getByLabelText('Password'), 'password')
    await user.click(submit)
    expect(
      await screen.findByText('Enter a valid email address.'),
    ).toBeInTheDocument()
    expect(api.login).not.toHaveBeenCalled()
  })

  it('toggles password visibility without submitting', async () => {
    const user = userEvent.setup()
    renderRoute('/login')
    const password = await screen.findByLabelText('Password')
    expect(password).toHaveAttribute('type', 'password')
    await user.click(screen.getByRole('button', { name: 'Show Password' }))
    expect(password).toHaveAttribute('type', 'text')
    expect(
      screen.getByRole('button', { name: 'Hide Password' }),
    ).toHaveAttribute('aria-pressed', 'true')
    await user.click(screen.getByRole('button', { name: 'Hide Password' }))
    expect(password).toHaveAttribute('type', 'password')
    expect(screen.queryByText(/Nothing was sent/)).not.toBeInTheDocument()
  })

  it('validates registration password rules and confirmation', async () => {
    const user = userEvent.setup()
    renderRoute('/register')
    await user.type(
      await screen.findByLabelText('Email address'),
      'dev@example.com',
    )
    await user.type(screen.getByLabelText('Password'), 'short')
    await user.type(screen.getByLabelText('Confirm password'), 'different')
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(
      await screen.findByText('Use at least 12 characters.'),
    ).toBeInTheDocument()
    expect(screen.getByText('Passwords do not match.')).toBeInTheDocument()
    await user.clear(screen.getByLabelText('Password'))
    await user.clear(screen.getByLabelText('Confirm password'))
    await user.type(screen.getByLabelText('Password'), 'StrongPassword@123')
    await user.type(
      screen.getByLabelText('Confirm password'),
      'StrongPassword@123',
    )
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(await screen.findByRole('status')).toHaveTextContent(
      'If the address is eligible',
    )
    expect(api.register).toHaveBeenCalledWith({
      email: 'dev@example.com',
      password: 'StrongPassword@123',
    })
    expect(
      screen.getByRole('link', { name: 'Request verification instructions' }),
    ).toBeInTheDocument()
  })

  it('matches backend password length and character rules, including UTF-8 byte limit', () => {
    expect(passwordSchema.safeParse('StrongPassword@123').success).toBe(true)
    expect(passwordSchema.safeParse('alllowercase123!').success).toBe(false)
    expect(passwordSchema.safeParse('ALLUPPERCASE123!').success).toBe(false)
    expect(passwordSchema.safeParse('NoNumberSpecial!').success).toBe(false)
    expect(passwordSchema.safeParse('NoSpecialNumber123').success).toBe(false)
    expect(passwordSchema.safeParse('Aa1!' + 'x'.repeat(68)).success).toBe(true)
    expect(passwordSchema.safeParse('Aa1!' + 'x'.repeat(69)).success).toBe(
      false,
    )
    expect(passwordSchema.safeParse('Aa1!' + 'é'.repeat(35)).success).toBe(
      false,
    )
    expect(passwordSchema.safeParse('StrongPassword@123\n').success).toBe(false)
  })

  it('validates forgot-password email and gives a non-enumerating confirmation', async () => {
    const user = userEvent.setup()
    renderRoute('/forgot-password')
    await user.click(
      await screen.findByRole('button', { name: 'Send reset link' }),
    )
    expect(
      await screen.findByText('Enter your email address.'),
    ).toBeInTheDocument()
    await user.type(screen.getByLabelText('Email address'), 'dev@example.com')
    await user.click(screen.getByRole('button', { name: 'Send reset link' }))
    expect(await screen.findByRole('status')).toHaveTextContent(
      'If an active account exists',
    )
    expect(api.forgotPassword).toHaveBeenCalledWith({
      email: 'dev@example.com',
    })
  })

  it('requires a reset token and validates the new password and confirmation', async () => {
    const user = userEvent.setup()
    const view = renderRoute('/reset-password')
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'missing a usable token',
    )
    expect(
      screen.getByRole('button', { name: 'Reset password' }),
    ).toBeDisabled()
    view.unmount()
    renderRoute('/reset-password?token=sample-token')
    await user.type(await screen.findByLabelText('New password'), 'short')
    await user.type(screen.getByLabelText('Confirm new password'), 'short')
    await user.click(screen.getByRole('button', { name: 'Reset password' }))
    expect(
      await screen.findByText('Use at least 12 characters.'),
    ).toBeInTheDocument()
    await user.clear(screen.getByLabelText('New password'))
    await user.clear(screen.getByLabelText('Confirm new password'))
    await user.type(
      await screen.findByLabelText('New password'),
      'StrongPassword@123',
    )
    await user.type(
      screen.getByLabelText('Confirm new password'),
      'WrongPassword@123',
    )
    await user.click(screen.getByRole('button', { name: 'Reset password' }))
    expect(
      await screen.findByText('Passwords do not match.'),
    ).toBeInTheDocument()
    await user.clear(screen.getByLabelText('Confirm new password'))
    await user.type(
      screen.getByLabelText('Confirm new password'),
      'StrongPassword@123',
    )
    await user.click(screen.getByRole('button', { name: 'Reset password' }))
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Password has been reset',
    )
    expect(api.resetPassword).toHaveBeenCalledWith({
      token: 'sample-token',
      newPassword: 'StrongPassword@123',
    })
    expect(screen.queryByLabelText('New password')).not.toBeInTheDocument()
  })

  it('extracts verification token without exposing it and links to resend', async () => {
    const user = userEvent.setup()
    renderRoute('/verify-email?token=private-test-token')
    expect(
      await screen.findByText(/Confirm your email to continue/i),
    ).toBeInTheDocument()
    expect(document.body).not.toHaveTextContent('private-test-token')
    await user.click(screen.getByRole('button', { name: 'Verify email' }))
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Email verification completed',
    )
    expect(api.verifyEmail).toHaveBeenCalledWith({
      token: 'private-test-token',
    })
    expect(document.body).not.toHaveTextContent('private-test-token')
  })

  it('reports missing tokens without claiming an expiry check', async () => {
    renderRoute('/verify-email?token=%20')
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'missing a usable verification token',
    )
    expect(screen.getByRole('button', { name: 'Verify email' })).toBeDisabled()
  })

  it('validates resend email and reports generic success', async () => {
    const user = userEvent.setup()
    renderRoute('/verify-email?resend=1')
    const submit = await screen.findByRole('button', {
      name: 'Resend verification',
    })
    await user.click(submit)
    expect(
      await screen.findByText('Enter your email address.'),
    ).toBeInTheDocument()
    await user.type(screen.getByLabelText('Email address'), 'dev@example.com')
    await user.click(submit)
    expect(await screen.findByRole('status')).toHaveTextContent(
      'If the account requires verification',
    )
    expect(api.resendVerification).toHaveBeenCalledWith({
      email: 'dev@example.com',
    })
    expect(
      screen.queryByRole('button', { name: 'Resend verification' }),
    ).not.toBeInTheDocument()
  })

  it('shows safe registration errors without reflecting backend details', async () => {
    const user = userEvent.setup()
    api.register.mockRejectedValue(
      new ApiError('secret account detail', 400, {
        success: false,
        code: 'VALIDATION_ERROR',
        message: 'secret account detail',
        errors: [{ field: 'email', message: 'secret account detail' }],
        timestamp: '2026-01-01',
      }),
    )
    renderRoute('/register')
    await user.type(
      await screen.findByLabelText('Email address'),
      'dev@example.com',
    )
    await user.type(screen.getByLabelText('Password'), 'StrongPassword@123')
    await user.type(
      screen.getByLabelText('Confirm password'),
      'StrongPassword@123',
    )
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(
      await screen.findByText(
        'Enter a valid email address of 254 characters or fewer.',
      ),
    ).toBeInTheDocument()
    expect(document.body).not.toHaveTextContent('secret account detail')
  })

  it.each([
    ['/verify-email?token=private-test-token', 'verifyEmail', 'Verify email'],
    [
      '/reset-password?token=private-test-token',
      'resetPassword',
      'Reset password',
    ],
  ] as const)(
    'shows invalid token errors without exposing sensitive data on %s',
    async (path, method, button) => {
      api[method].mockRejectedValue(
        new ApiError('private-test-token', 400, {
          success: false,
          code: 'INVALID_TOKEN',
          message: 'private-test-token',
          errors: [],
          timestamp: '2026-01-01',
        }),
      )
      const user = userEvent.setup()
      renderRoute(path)
      if (method === 'resetPassword') {
        await user.type(
          await screen.findByLabelText('New password'),
          'StrongPassword@123',
        )
        await user.type(
          screen.getByLabelText('Confirm new password'),
          'StrongPassword@123',
        )
      }
      await user.click(await screen.findByRole('button', { name: button }))
      expect(await screen.findByRole('alert')).toHaveTextContent(
        'invalid or has expired',
      )
      expect(document.body).not.toHaveTextContent('private-test-token')
      expect(document.body).not.toHaveTextContent('StrongPassword@123')
    },
  )

  it('prevents repeated resend submissions while pending and after success', async () => {
    let resolve: (() => void) | undefined
    api.resendVerification.mockReturnValue(
      new Promise<void>((done) => {
        resolve = done
      }),
    )
    const user = userEvent.setup()
    renderRoute('/verify-email?resend=1')
    await user.type(
      await screen.findByLabelText('Email address'),
      'dev@example.com',
    )
    await user.click(
      screen.getByRole('button', { name: 'Resend verification' }),
    )
    expect(
      await screen.findByRole('button', { name: 'Please wait...' }),
    ).toBeDisabled()
    expect(api.resendVerification).toHaveBeenCalledTimes(1)
    if (!resolve) throw new Error('Missing resolver')
    resolve()
    await waitFor(() =>
      expect(screen.getByRole('status')).toHaveTextContent(
        'If the account requires verification',
      ),
    )
    expect(
      screen.queryByRole('button', { name: 'Resend verification' }),
    ).not.toBeInTheDocument()
  })

  it('disables registration while the request is pending', async () => {
    let resolve: (() => void) | undefined
    api.register.mockReturnValue(
      new Promise<void>((done) => {
        resolve = done
      }),
    )
    const user = userEvent.setup()
    renderRoute('/register')
    await user.type(
      await screen.findByLabelText('Email address'),
      'dev@example.com',
    )
    await user.type(screen.getByLabelText('Password'), 'StrongPassword@123')
    await user.type(
      screen.getByLabelText('Confirm password'),
      'StrongPassword@123',
    )
    await user.click(screen.getByRole('button', { name: 'Create account' }))
    expect(
      await screen.findByRole('button', { name: 'Please wait...' }),
    ).toBeDisabled()
    expect(api.register).toHaveBeenCalledTimes(1)
    if (!resolve) throw new Error('Missing resolver')
    resolve()
    await waitFor(() =>
      expect(screen.getByRole('status')).toHaveTextContent(
        'If the address is eligible',
      ),
    )
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument()
  })

  it('disables verification during the request and surfaces a safe network error', async () => {
    let reject: ((reason: Error) => void) | undefined
    api.verifyEmail.mockReturnValue(
      new Promise<void>((_, fail) => {
        reject = fail
      }),
    )
    const user = userEvent.setup()
    renderRoute('/verify-email?token=private-test-token')
    await user.click(
      await screen.findByRole('button', { name: 'Verify email' }),
    )
    expect(
      await screen.findByRole('button', { name: 'Verifying...' }),
    ).toBeDisabled()
    if (!reject) throw new Error('Missing reject handler')
    reject(new Error('private-test-token'))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'could not complete your request',
    )
    expect(screen.getByRole('button', { name: 'Verify email' })).toBeEnabled()
    expect(document.body).not.toHaveTextContent('private-test-token')
  })

  it('reports recovery network failures without confirming account existence', async () => {
    api.forgotPassword.mockRejectedValue(new Error('secret account detail'))
    const user = userEvent.setup()
    renderRoute('/forgot-password')
    await user.type(
      await screen.findByLabelText('Email address'),
      'dev@example.com',
    )
    await user.click(screen.getByRole('button', { name: 'Send reset link' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'could not complete your request',
    )
    expect(document.body).not.toHaveTextContent('secret account detail')
  })
})
