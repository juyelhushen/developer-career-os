import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import App from '@/App'
import { AppProviders } from '@/app/providers/AppProviders'
import { AppRouter } from '@/app/router'
import type { PropsWithChildren } from 'react'

vi.mock('@/features/dashboard/api/career-profile', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  getCareerProfile: vi.fn().mockResolvedValue(null),
}))

vi.mock('@/features/auth/context/AuthProvider', async () => {
  const { AuthContext } = await import('@/features/auth/context/AuthContext')
  return {
    AuthProvider: ({ children }: PropsWithChildren) => (
      <AuthContext.Provider
        value={{
          status: 'AUTHENTICATED',
          isAuthenticated: true,
          accessToken: 'test-token',
          sessionId: 'test-session',
          notice: null,
          establishSession: vi.fn(),
          retrySession: vi.fn(),
          abandonRecovery: vi.fn(),
          logout: vi.fn(),
          logoutAll: vi.fn(),
        }}
      >
        {children}
      </AuthContext.Provider>
    ),
  }
})

function renderRoute(path = '/dashboard') {
  return render(
    <AppProviders>
      <MemoryRouter initialEntries={[path]}>
        <AppRouter />
      </MemoryRouter>
    </AppProviders>,
  )
}

describe('application shell', () => {
  it('redirects the root to the dashboard without showing sample data', () => {
    window.history.replaceState({}, '', '/')
    render(<App />)
    expect(
      screen.getByRole('heading', { name: 'A clearer path forward.' }),
    ).toBeInTheDocument()
    expect(
      screen.queryByText(/example profile completeness/i),
    ).not.toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Notifications coming soon' }),
    ).toBeDisabled()
  })

  it.each([
    ['/dashboard', 'Dashboard', 'A clearer path forward.'],
    ['/jobs', 'Discover Jobs', 'Discover Jobs'],
    ['/applications', 'My Applications', 'My Applications'],
    ['/resumes', 'Resume Library', 'Resume Library'],
    ['/profile', 'Career Profile', 'Career Profile'],
    ['/interview-prep', 'Interview Preparation', 'Interview Preparation'],
  ])(
    'renders %s with its active navigation indicator',
    (path, title, heading) => {
      renderRoute(path)
      expect(
        screen.getByRole('heading', { level: 1, name: heading }),
      ).toBeInTheDocument()
      const navigation = screen.getByRole('navigation', {
        name: 'Main navigation',
      })
      expect(
        within(navigation).getByRole('link', { name: title }),
      ).toHaveAttribute('aria-current', 'page')
    },
  )

  it('navigates between workspace pages', async () => {
    const user = userEvent.setup()
    renderRoute()
    const nav = screen.getByRole('navigation', { name: 'Main navigation' })
    await user.click(within(nav).getByRole('link', { name: 'My Applications' }))
    expect(
      screen.getByRole('heading', { level: 1, name: 'My Applications' }),
    ).toBeInTheDocument()
    expect(
      within(nav).getByRole('link', { name: 'My Applications' }),
    ).toHaveAttribute('aria-current', 'page')
    await user.click(within(nav).getByRole('link', { name: 'Dashboard' }))
    expect(
      screen.getByRole('heading', { name: 'A clearer path forward.' }),
    ).toBeInTheDocument()
  })

  it('opens the mobile navigation and closes it after navigation', async () => {
    const user = userEvent.setup()
    renderRoute()
    await user.click(screen.getByRole('button', { name: 'Open navigation' }))
    const dialog = screen.getByRole('dialog', { name: 'Navigation menu' })
    expect(dialog).toBeInTheDocument()
    await user.click(
      within(dialog).getByRole('link', { name: 'Discover Jobs' }),
    )
    await waitFor(() =>
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument(),
    )
    expect(
      screen.getByRole('heading', { level: 1, name: 'Discover Jobs' }),
    ).toBeInTheDocument()
  })

  it('closes mobile navigation with Escape and returns focus to its trigger', async () => {
    const user = userEvent.setup()
    renderRoute()
    const trigger = screen.getByRole('button', { name: 'Open navigation' })
    await user.click(trigger)
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    await user.keyboard('{Escape}')
    await waitFor(() =>
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument(),
    )
    expect(trigger).toHaveFocus()
  })

  it('closes the mobile modal when the viewport becomes desktop sized', async () => {
    const user = userEvent.setup()
    const desktop = Object.assign(new EventTarget(), {
      matches: false,
      addListener: vi.fn(),
      removeListener: vi.fn(),
    })
    vi.stubGlobal(
      'matchMedia',
      vi.fn(() => desktop),
    )
    renderRoute()
    await user.click(screen.getByRole('button', { name: 'Open navigation' }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    desktop.dispatchEvent(Object.assign(new Event('change'), { matches: true }))
    await waitFor(() =>
      expect(screen.queryByRole('dialog')).not.toBeInTheDocument(),
    )
  })

  it('switches between dark and light themes', async () => {
    const user = userEvent.setup()
    renderRoute()
    await waitFor(() => expect(document.documentElement).toHaveClass('dark'))
    await user.click(
      screen.getByRole('button', { name: 'Switch to light theme' }),
    )
    await waitFor(() => expect(document.documentElement).toHaveClass('light'))
    await user.click(
      screen.getByRole('button', { name: 'Switch to dark theme' }),
    )
    await waitFor(() => expect(document.documentElement).toHaveClass('dark'))
  })

  it('opens the account menu with the keyboard and navigates to the profile', async () => {
    const user = userEvent.setup()
    renderRoute()
    screen.getByRole('button', { name: 'Account menu' }).focus()
    await user.keyboard('{Enter}')
    await user.click(
      await screen.findByRole('menuitem', { name: 'Career Profile' }),
    )
    expect(
      screen.getByRole('heading', { level: 1, name: 'Career Profile' }),
    ).toBeInTheDocument()
  })

  it('renders the not-found page and navigates back to the dashboard', async () => {
    const user = userEvent.setup()
    renderRoute('/missing')
    expect(
      screen.getByRole('heading', { name: 'Page not found' }),
    ).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'Back to dashboard' }))
    expect(
      screen.getByRole('heading', { name: 'A clearer path forward.' }),
    ).toBeInTheDocument()
  })
})
