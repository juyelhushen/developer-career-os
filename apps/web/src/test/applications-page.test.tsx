import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  AuthContext,
  type AuthContextValue,
} from '@/features/auth/context/AuthContext'
import { ApplicationsPage } from '@/features/applications/ApplicationsPage'
import * as api from '@/features/applications/api/applications'
import { applicationKeys } from '@/features/applications/api/query-keys'
import { ApiError } from '@/services/api/api-error'

vi.mock('@/features/applications/api/applications', async (original) => ({
  ...(await original<object>()),
  listApplications: vi.fn(),
  createApplication: vi.fn(),
}))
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
const item: api.Application = {
  id: 'a',
  companyName: 'Acme',
  jobTitle: 'Engineer',
  applicationStatus: 'SAVED',
  location: null,
  workMode: null,
  employmentType: null,
  description: null,
  jobUrl: null,
  minimumSalary: null,
  maximumSalary: null,
  currency: 'INR',
  source: null,
  postedDate: null,
  appliedDate: null,
  notes: null,
  version: 0,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
  archivedAt: null,
}
const page = (
  items: api.Application[],
  pageNumber = 0,
  total = items.length,
): api.ApplicationPage => ({
  items,
  page: pageNumber,
  size: 20,
  totalElements: total,
  totalPages: Math.ceil(total / 20),
})
function setup(initial = auth) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  const view = (value: AuthContextValue) => (
    <QueryClientProvider client={client}>
      <AuthContext.Provider value={value}>
        <MemoryRouter>
          <ApplicationsPage />
        </MemoryRouter>
      </AuthContext.Provider>
    </QueryClientProvider>
  )
  return { ...render(view(initial)), client, view }
}
beforeEach(() => vi.resetAllMocks())

describe('applications page', () => {
  it('renders loading, real data and missing fields', async () => {
    let resolve!: (value: api.ApplicationPage) => void
    vi.mocked(api.listApplications).mockImplementation(
      () =>
        new Promise((done) => {
          resolve = done
        }),
    )
    setup()
    expect(
      screen.getByRole('status', { name: 'Loading applications' }),
    ).toBeInTheDocument()
    await act(async () => resolve(page([item])))
    expect(await screen.findByText('Acme')).toBeInTheDocument()
    expect(screen.getByText('1 application')).toBeInTheDocument()
    expect(screen.getAllByText('Not specified')).toHaveLength(2)
    expect(
      screen.getByRole('link', { name: /Acme.*Engineer details/ }),
    ).toHaveAttribute('href', '/applications/a')
  })

  it('shows errors and retries, then offers creation on empty', async () => {
    vi.mocked(api.listApplications)
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue(page([]))
    const user = userEvent.setup()
    setup()
    expect(
      await screen.findByText('Applications could not be loaded.'),
    ).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText(/No applications yet/)).toBeInTheDocument()
    await user.click(
      screen.getByRole('button', { name: 'Add your first application' }),
    )
    expect(
      screen.getByRole('button', { name: 'Save application' }),
    ).toBeInTheDocument()
  })

  it('sends debounced filters to the server and resets pagination', async () => {
    vi.mocked(api.listApplications).mockImplementation(async (params) =>
      page(
        params?.company ? [] : [item],
        params?.page ?? 0,
        params?.company ? 0 : 41,
      ),
    )
    const user = userEvent.setup()
    setup()
    await screen.findByText('Acme')
    await user.click(screen.getByRole('button', { name: 'Next' }))
    await screen.findByText('Page 2 of 3')
    await user.type(screen.getByLabelText('Company name'), 'Acme')
    await user.type(screen.getByLabelText('Job title filter'), 'Engineer')
    await user.selectOptions(screen.getByLabelText('Status'), 'APPLIED')
    expect(
      await screen.findByText('No applications match these filters.'),
    ).toBeInTheDocument()
    expect(vi.mocked(api.listApplications).mock.lastCall?.[0]).toEqual({
      page: 0,
      size: 20,
      company: 'Acme',
      title: 'Engineer',
      status: 'APPLIED',
    })
    await user.click(screen.getByRole('button', { name: 'Clear filters' }))
    await screen.findByText('Acme')
    expect(vi.mocked(api.listApplications).mock.lastCall?.[0]).toEqual({
      page: 0,
      size: 20,
    })
  })

  it('validates input then creates once and invalidates list and dashboard', async () => {
    vi.mocked(api.listApplications).mockResolvedValue(page([]))
    let finish!: (value: api.Application) => void
    vi.mocked(api.createApplication).mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const user = userEvent.setup()
    const { client } = setup()
    client.setQueryData(applicationKeys.dashboard('session-one'), 'cached')
    await screen.findByText(/No applications yet/)
    await user.click(screen.getByRole('button', { name: 'Add application' }))
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    expect(await screen.findByText('Company is required.')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Company *'), 'Acme')
    await user.type(screen.getByLabelText('Job title *'), 'Engineer')
    await user.type(screen.getByLabelText('Job URL'), 'ftp://invalid.test')
    await user.type(screen.getByLabelText('Minimum salary'), '20')
    await user.type(screen.getByLabelText('Maximum salary'), '10')
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    expect(await screen.findByText(/absolute HTTP/)).toBeInTheDocument()
    expect(
      screen.getByText('Maximum salary must be at least the minimum.'),
    ).toBeInTheDocument()
    await user.clear(screen.getByLabelText('Job URL'))
    await user.clear(screen.getByLabelText('Maximum salary'))
    await user.type(screen.getByLabelText('Maximum salary'), '30')
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    expect(screen.getByRole('button', { name: 'Saving...' })).toBeDisabled()
    expect(api.createApplication).toHaveBeenCalledTimes(1)
    expect(api.createApplication).toHaveBeenCalledWith(
      expect.objectContaining({
        companyName: 'Acme',
        minimumSalary: 20,
        maximumSalary: 30,
        currency: 'INR',
      }),
    )
    await act(async () => finish(item))
    await waitFor(() =>
      expect(
        screen.queryByRole('button', { name: 'Save application' }),
      ).not.toBeInTheDocument(),
    )
    expect(
      client.getQueryState(applicationKeys.dashboard('session-one'))
        ?.isInvalidated,
    ).toBe(true)
    expect(api.listApplications).toHaveBeenCalledTimes(2)
  })

  it('shows server field errors and keeps the form available', async () => {
    vi.mocked(api.listApplications).mockResolvedValue(page([]))
    vi.mocked(api.createApplication).mockRejectedValue(
      new ApiError('Rejected', 400, {
        success: false,
        code: 'VALIDATION_ERROR',
        message: 'Rejected',
        errors: [{ field: 'companyName', message: 'Invalid company' }],
        timestamp: '2026',
      }),
    )
    const user = userEvent.setup()
    setup()
    await screen.findByText(/No applications yet/)
    await user.click(screen.getByRole('button', { name: 'Add application' }))
    await user.type(screen.getByLabelText('Company *'), 'Acme')
    await user.type(screen.getByLabelText('Job title *'), 'Engineer')
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    expect(await screen.findByText('Invalid company')).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Save application' }),
    ).toBeEnabled()
  })

  it('refetches after an ambiguous failure without replaying the write', async () => {
    vi.mocked(api.listApplications).mockResolvedValue(page([]))
    vi.mocked(api.createApplication).mockRejectedValue(new ApiError('offline'))
    const user = userEvent.setup()
    setup()
    await screen.findByText(/No applications yet/)
    await user.click(screen.getByRole('button', { name: 'Add application' }))
    await user.type(screen.getByLabelText('Company *'), 'Acme')
    await user.type(screen.getByLabelText('Job title *'), 'Engineer')
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    expect(
      await screen.findByText(/Save could not be confirmed/),
    ).toBeInTheDocument()
    expect(api.createApplication).toHaveBeenCalledTimes(1)
    expect(api.listApplications).toHaveBeenCalledTimes(2)
  })

  it('does not apply an old session create result to the next session', async () => {
    vi.mocked(api.listApplications).mockResolvedValue(page([]))
    let finish!: (value: api.Application) => void
    vi.mocked(api.createApplication).mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const user = userEvent.setup()
    const { rerender, view, client } = setup()
    await screen.findByText(/No applications yet/)
    await user.click(screen.getByRole('button', { name: 'Add application' }))
    await user.type(screen.getByLabelText('Company *'), 'Acme')
    await user.type(screen.getByLabelText('Job title *'), 'Engineer')
    await user.click(screen.getByRole('button', { name: 'Save application' }))
    rerender(view({ ...auth, sessionId: 'session-two' }))
    await screen.findByText(/No applications yet/)
    await act(async () => finish(item))
    expect(screen.queryByText('Acme')).not.toBeInTheDocument()
    expect(
      client.getQueryState(
        applicationKeys.list('session-two', { page: 0, size: 20 }),
      )?.isInvalidated,
    ).toBe(false)
  })

  it('does not show data from the previous session', async () => {
    vi.mocked(api.listApplications)
      .mockResolvedValueOnce(page([item]))
      .mockImplementationOnce(() => new Promise(() => {}))
    const { rerender, view } = setup()
    await screen.findByText('Acme')
    rerender(view({ ...auth, sessionId: 'session-two' }))
    expect(screen.queryByText('Acme')).not.toBeInTheDocument()
    expect(
      within(
        screen.getByRole('status', { name: 'Loading applications' }),
      ).queryByText('Acme'),
    ).not.toBeInTheDocument()
  })
})
