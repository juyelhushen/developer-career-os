import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  AuthContext,
  type AuthContextValue,
} from '@/features/auth/context/AuthContext'
import { ApplicationDetailPage } from '@/features/applications/ApplicationDetailPage'
import * as api from '@/features/applications/api/applications'
import { applicationKeys } from '@/features/applications/api/query-keys'
import { ApiError } from '@/services/api/api-error'

vi.mock('@/features/applications/api/applications', async (original) => ({
  ...(await original<object>()),
  getApplication: vi.fn(),
  getStatusHistory: vi.fn(),
  listInterviews: vi.fn(),
  updateApplication: vi.fn(),
  changeApplicationStatus: vi.fn(),
  archiveApplication: vi.fn(),
  restoreApplication: vi.fn(),
}))
const id = '10000000-0000-0000-0000-000000000001'
const app: api.Application = {
  id,
  companyName: 'Acme',
  jobTitle: 'Engineer',
  applicationStatus: 'SAVED',
  location: null,
  workMode: 'REMOTE',
  employmentType: 'FULL_TIME',
  description: 'Role details',
  jobUrl: 'https://example.test/job',
  minimumSalary: 10,
  maximumSalary: 20,
  currency: 'INR',
  source: 'Referral',
  postedDate: '2026-01-01',
  appliedDate: null,
  notes: 'Private note',
  version: 3,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-02T00:00:00Z',
  archivedAt: null,
}
const auth: AuthContextValue = {
  status: 'AUTHENTICATED',
  isAuthenticated: true,
  sessionId: 'session-one',
  accessToken: 'token',
  notice: null,
  establishSession: vi.fn(),
  retrySession: vi.fn(),
  abandonRecovery: vi.fn(),
  logout: vi.fn(),
  logoutAll: vi.fn(),
}
const entries: api.StatusHistoryEntry[] = [
  {
    previousStatus: null,
    newStatus: 'SAVED',
    changedAt: '2026-01-01T00:00:00Z',
    note: null,
  },
  {
    previousStatus: 'SAVED',
    newStatus: 'APPLIED',
    changedAt: '2026-01-02T00:00:00Z',
    note: 'Sent',
  },
]
function setup(initial = auth, path = `/applications/${id}`) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  const view = (value: AuthContextValue) => (
    <QueryClientProvider client={client}>
      <AuthContext.Provider value={value}>
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route
              path="/applications/:applicationId"
              element={<ApplicationDetailPage />}
            />
            <Route path="/applications" element={<p>Applications list</p>} />
          </Routes>
        </MemoryRouter>
      </AuthContext.Provider>
    </QueryClientProvider>
  )
  return { ...render(view(initial)), client, view }
}
beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(api.getApplication).mockResolvedValue(app)
  vi.mocked(api.getStatusHistory).mockResolvedValue(entries)
  vi.mocked(api.listInterviews).mockResolvedValue([])
})

describe('application detail', () => {
  it('renders loading, all data and ordered read-only history', async () => {
    let resolve!: (value: api.Application) => void
    vi.mocked(api.getApplication).mockImplementation(
      () =>
        new Promise((done) => {
          resolve = done
        }),
    )
    setup()
    expect(screen.getByText('Loading application...')).toBeInTheDocument()
    await act(async () => resolve(app))
    expect(
      await screen.findByRole('heading', { name: 'Engineer' }),
    ).toBeInTheDocument()
    expect(screen.getByText('Role details')).toBeInTheDocument()
    expect(screen.getByText('Private note')).toBeInTheDocument()
    expect(screen.getByText('10 INR')).toBeInTheDocument()
    expect(
      screen.getByRole('link', { name: 'https://example.test/job' }),
    ).toHaveAttribute('href', app.jobUrl)
    const first = await screen.findByText('Initially SAVED')
    const second = screen.getByText('SAVED → APPLIED')
    expect(
      first.compareDocumentPosition(second) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy()
    expect(screen.getByText('Sent')).toBeInTheDocument()
  })

  it('handles invalid IDs, 404, general errors and retries', async () => {
    const first = setup(auth, '/applications/not-a-uuid')
    expect(screen.getByText('Invalid application ID.')).toBeInTheDocument()
    first.unmount()
    vi.mocked(api.getApplication).mockRejectedValueOnce(
      new ApiError('Not found', 404),
    )
    const second = setup()
    expect(
      await screen.findByText('Application not found.'),
    ).toBeInTheDocument()
    second.unmount()
    vi.mocked(api.getApplication)
      .mockRejectedValueOnce(new ApiError('Offline'))
      .mockResolvedValue(app)
    setup()
    expect(
      await screen.findByText('Application could not be loaded.'),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Role details')).toBeInTheDocument()
  })

  it('validates edit and submits all fields with the version captured on entry', async () => {
    vi.mocked(api.updateApplication).mockResolvedValue({
      ...app,
      companyName: 'New',
      version: 4,
    })
    const user = userEvent.setup()
    const { client } = setup()
    client.setQueryData(applicationKeys.list('session-one'), 'old')
    await screen.findByText('Role details')
    await user.click(screen.getByRole('button', { name: 'Edit application' }))
    await user.clear(screen.getByLabelText('Company *'))
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    expect(await screen.findByText('Company is required.')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Company *'), 'New')
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    await waitFor(() =>
      expect(api.updateApplication).toHaveBeenCalledWith(id, {
        companyName: 'New',
        jobTitle: 'Engineer',
        description: 'Role details',
        jobUrl: app.jobUrl,
        location: null,
        workMode: 'REMOTE',
        employmentType: 'FULL_TIME',
        minimumSalary: 10,
        maximumSalary: 20,
        currency: 'INR',
        source: 'Referral',
        postedDate: '2026-01-01',
        appliedDate: null,
        notes: 'Private note',
        expectedVersion: 3,
      }),
    )
    expect(
      client.getQueryState(applicationKeys.list('session-one'))?.isInvalidated,
    ).toBe(true)
    expect(api.getApplication).toHaveBeenCalledTimes(2)
  })

  it('blocks stale edits on conflict until reload succeeds', async () => {
    vi.mocked(api.updateApplication).mockRejectedValue(
      new ApiError('conflict', 409),
    )
    vi.mocked(api.getApplication)
      .mockResolvedValueOnce(app)
      .mockResolvedValue({ ...app, companyName: 'Updated', version: 4 })
    const user = userEvent.setup()
    setup()
    await screen.findByText('Role details')
    await user.click(screen.getByRole('button', { name: 'Edit application' }))
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    expect(
      await screen.findByRole('button', { name: 'Reload latest' }),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Save application' }),
    ).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Reload latest' }))
    expect(
      await screen.findByRole('button', { name: 'Edit application' }),
    ).toBeInTheDocument()
    expect(api.getStatusHistory).toHaveBeenCalledTimes(2)
    await user.click(screen.getByRole('button', { name: 'Edit application' }))
    expect(screen.getByLabelText('Company *')).toHaveValue('Updated')
  })

  it('retains the edit snapshot version and values after a background refresh', async () => {
    vi.mocked(api.updateApplication).mockResolvedValue(app)
    const user = userEvent.setup()
    const { client } = setup()
    await screen.findByText('Role details')
    await user.click(screen.getByRole('button', { name: 'Edit application' }))
    await user.clear(screen.getByLabelText('Job title *'))
    await user.type(screen.getByLabelText('Job title *'), 'Designer')
    act(() =>
      client.setQueryData(applicationKeys.detail('session-one', id), {
        ...app,
        companyName: 'Newer company',
        version: 4,
      }),
    )
    expect(screen.getByLabelText('Company *')).toHaveValue('Acme')
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    await waitFor(() =>
      expect(api.updateApplication).toHaveBeenCalledWith(
        id,
        expect.objectContaining({
          companyName: 'Acme',
          jobTitle: 'Designer',
          expectedVersion: 3,
        }),
      ),
    )
  })

  it('submits status and note, refetches history, and handles same-status rejection', async () => {
    vi.mocked(api.changeApplicationStatus).mockResolvedValue({
      ...app,
      applicationStatus: 'APPLIED',
      version: 4,
    })
    const user = userEvent.setup()
    const { client } = setup()
    client.setQueryData(applicationKeys.list('session-one'), 'old')
    await screen.findByText('Initially SAVED')
    expect(
      screen.queryByRole('option', { name: 'SAVED' }),
    ).not.toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('New status'), 'APPLIED')
    await user.type(screen.getByLabelText('History note (optional)'), 'Sent')
    await user.click(screen.getByRole('button', { name: 'Change status' }))
    await waitFor(() =>
      expect(api.changeApplicationStatus).toHaveBeenCalledWith(id, {
        status: 'APPLIED',
        expectedVersion: 3,
        note: 'Sent',
      }),
    )
    await waitFor(() => expect(api.getStatusHistory).toHaveBeenCalledTimes(2))
    expect(
      client.getQueryState(applicationKeys.list('session-one'))?.isInvalidated,
    ).toBe(true)
    vi.mocked(api.changeApplicationStatus).mockRejectedValue(
      new ApiError('same', 400, {
        success: false,
        code: 'SAME_APPLICATION_STATUS',
        message: 'same',
        errors: [],
        timestamp: '2026',
      }),
    )
    await user.selectOptions(screen.getByLabelText('New status'), 'OFFER')
    await user.click(screen.getByRole('button', { name: 'Change status' }))
    expect(
      await screen.findByText(/already has that status/),
    ).toBeInTheDocument()
  })

  it('shows empty and failed history states', async () => {
    vi.mocked(api.getStatusHistory)
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue([])
    setup()
    expect(
      await screen.findByText('Status history could not be loaded.'),
    ).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Retry history' }))
    expect(
      await screen.findByText('No status history yet.'),
    ).toBeInTheDocument()
  })

  it('requires reload after uncertain status writes and surfaces archive failures', async () => {
    vi.mocked(api.changeApplicationStatus).mockRejectedValue(
      new ApiError('offline'),
    )
    vi.mocked(api.archiveApplication).mockRejectedValue(
      new ApiError('Access denied', 403),
    )
    const user = userEvent.setup()
    setup()
    await screen.findByText('Role details')
    await user.selectOptions(screen.getByLabelText('New status'), 'OFFER')
    await user.click(screen.getByRole('button', { name: 'Change status' }))
    expect(
      await screen.findByText(/change could not be confirmed/),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Change status' })).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Reload latest' }))
    await waitFor(() =>
      expect(
        screen.queryByRole('button', { name: 'Reload latest' }),
      ).not.toBeInTheDocument(),
    )
    await user.click(
      screen.getByRole('button', { name: 'Archive application' }),
    )
    await user.click(screen.getByRole('button', { name: 'Confirm archive' }))
    expect(await screen.findByText('Access denied')).toBeInTheDocument()
  })

  it('confirms archive before navigating and restores archived applications', async () => {
    vi.mocked(api.archiveApplication).mockResolvedValue({
      ...app,
      archivedAt: '2026',
    })
    const user = userEvent.setup()
    const first = setup()
    first.client.setQueryData(applicationKeys.list('session-one'), 'old')
    await screen.findByText('Role details')
    await user.click(
      screen.getByRole('button', { name: 'Archive application' }),
    )
    expect(api.archiveApplication).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Confirm archive' }))
    expect(await screen.findByText('Applications list')).toBeInTheDocument()
    expect(
      first.client.getQueryState(applicationKeys.list('session-one'))
        ?.isInvalidated,
    ).toBe(true)
    first.unmount()
    vi.mocked(api.getApplication).mockResolvedValue({
      ...app,
      archivedAt: '2026',
    })
    vi.mocked(api.restoreApplication).mockResolvedValue(app)
    setup()
    await screen.findByText('This application is archived.')
    await user.click(
      screen.getByRole('button', { name: 'Restore application' }),
    )
    await waitFor(() => expect(api.restoreApplication).toHaveBeenCalledWith(id))
  })

  it('does not expose prior session data or apply late mutation results', async () => {
    let resolve!: (value: api.Application) => void
    vi.mocked(api.updateApplication).mockImplementation(
      () =>
        new Promise((done) => {
          resolve = done
        }),
    )
    const user = userEvent.setup()
    const { rerender, view } = setup()
    await screen.findByText('Role details')
    await user.click(screen.getByRole('button', { name: 'Edit application' }))
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    vi.mocked(api.getApplication).mockImplementation(
      () => new Promise(() => {}),
    )
    rerender(view({ ...auth, sessionId: 'session-two' }))
    expect(screen.queryByText('Private note')).not.toBeInTheDocument()
    await act(async () => resolve(app))
    expect(screen.getByText('Loading application...')).toBeInTheDocument()
  })
})
