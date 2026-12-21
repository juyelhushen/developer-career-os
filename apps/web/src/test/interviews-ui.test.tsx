import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { InterviewsSection } from '@/features/applications/InterviewsSection'
import { UpcomingInterviewsPage } from '@/features/applications/UpcomingInterviewsPage'
import * as api from '@/features/applications/api/applications'
import { applicationKeys } from '@/features/applications/api/query-keys'
import {
  AuthContext,
  type AuthContextValue,
} from '@/features/auth/context/AuthContext'
import { ApiError } from '@/services/api/api-error'

vi.mock('@/features/applications/api/applications', async (original) => ({
  ...(await original<object>()),
  listInterviews: vi.fn(),
  createInterview: vi.fn(),
  updateInterview: vi.fn(),
  deleteInterview: vi.fn(),
  listUpcomingInterviews: vi.fn(),
}))
const id = '10000000-0000-0000-0000-000000000001'
const interview: api.Interview = {
  id: 'round-1',
  applicationId: id,
  roundName: 'Technical round',
  interviewType: 'TECHNICAL',
  scheduledAt: '2027-01-02T10:15:30.123Z',
  status: 'SCHEDULED',
  interviewerName: 'Alex',
  notes: 'Private notes',
  feedback: null,
  outcome: 'Pending',
  version: 5,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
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
const emptyPage: api.UpcomingInterviewPage = {
  items: [],
  page: 0,
  size: 20,
  totalElements: 0,
  totalPages: 0,
}
function setup(mode: 'section' | 'upcoming' = 'section') {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  const view = (value: AuthContextValue) => (
    <QueryClientProvider client={client}>
      <AuthContext.Provider value={value}>
        <MemoryRouter>
          {mode === 'section' ? (
            <InterviewsSection
              key={value.sessionId}
              sessionId={value.sessionId!}
              applicationId={id}
            />
          ) : (
            <UpcomingInterviewsPage />
          )}
        </MemoryRouter>
      </AuthContext.Provider>
    </QueryClientProvider>
  )
  return { ...render(view(auth)), client, view }
}
beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(api.listInterviews).mockResolvedValue([])
  vi.mocked(api.listUpcomingInterviews).mockResolvedValue(emptyPage)
})

describe('interview management', () => {
  it('shows loading, empty, error and retry states', async () => {
    let resolve!: (value: api.Interview[]) => void
    vi.mocked(api.listInterviews).mockImplementationOnce(
      () =>
        new Promise((done) => {
          resolve = done
        }),
    )
    const first = setup()
    expect(screen.getByText('Loading interviews...')).toBeInTheDocument()
    await act(async () => resolve([]))
    expect(await screen.findByText('No interviews yet.')).toBeInTheDocument()
    first.unmount()
    vi.mocked(api.listInterviews)
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue([interview])
    setup()
    expect(
      await screen.findByText('Interviews could not be loaded.'),
    ).toBeInTheDocument()
    await userEvent.click(
      screen.getByRole('button', { name: 'Retry interviews' }),
    )
    expect(await screen.findByText('Technical round')).toBeInTheDocument()
  })

  it('keeps the backend interview ordering and displays outcome and interviewer', async () => {
    vi.mocked(api.listInterviews).mockResolvedValue([
      interview,
      {
        ...interview,
        id: 'round-2',
        roundName: 'Manager round',
        scheduledAt: null,
      },
    ])
    setup()
    const first = await screen.findByText('Technical round')
    const second = screen.getByText('Manager round')
    expect(
      first.compareDocumentPosition(second) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy()
    expect(screen.getAllByText('Interviewer: Alex')).toHaveLength(2)
    expect(screen.getAllByText('Outcome: Pending')).toHaveLength(2)
    expect(screen.getByText('Not scheduled')).toBeInTheDocument()
  })

  it('validates required fields and a scheduled time, creates and invalidates queries', async () => {
    vi.mocked(api.createInterview).mockResolvedValue(interview)
    const user = userEvent.setup()
    const { client } = setup()
    const upcomingKey = applicationKeys.upcoming('session-one', {
      page: 0,
      size: 20,
    })
    client.setQueryData(upcomingKey, emptyPage)
    await screen.findByText('No interviews yet.')
    await user.click(screen.getByRole('button', { name: 'Add interview' }))
    await user.click(screen.getByRole('button', { name: 'Save interview' }))
    expect(
      await screen.findByText('Round name is required.'),
    ).toBeInTheDocument()
    expect(screen.getByText('Select an interview type.')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Round name *'), 'Screening')
    await user.selectOptions(screen.getByLabelText('Interview type *'), 'HR')
    await user.selectOptions(
      screen.getByLabelText('Interview status *'),
      'SCHEDULED',
    )
    await user.click(screen.getByRole('button', { name: 'Save interview' }))
    expect(
      await screen.findByText(
        'A scheduled interview requires a scheduled time.',
      ),
    ).toBeInTheDocument()
    expect(api.createInterview).not.toHaveBeenCalled()
    await user.type(
      screen.getByLabelText('Scheduled date and time (local)'),
      '2027-02-01T10:30',
    )
    await user.click(screen.getByRole('button', { name: 'Save interview' }))
    await waitFor(() =>
      expect(api.createInterview).toHaveBeenCalledWith(id, {
        roundName: 'Screening',
        interviewType: 'HR',
        status: 'SCHEDULED',
        scheduledAt: new Date('2027-02-01T10:30').toISOString(),
        interviewerName: null,
        notes: null,
        feedback: null,
        outcome: null,
      }),
    )
    await waitFor(() => expect(api.listInterviews).toHaveBeenCalledTimes(2))
    expect(client.getQueryState(upcomingKey)?.isInvalidated).toBe(true)
    expect(
      screen.queryByRole('button', { name: 'Save interview' }),
    ).not.toBeInTheDocument()
  })

  it('edits with the captured version and preserves unedited timestamps and nullable fields', async () => {
    vi.mocked(api.listInterviews).mockResolvedValue([interview])
    vi.mocked(api.updateInterview).mockResolvedValue(interview)
    const user = userEvent.setup()
    const { client } = setup()
    await screen.findByText('Technical round')
    await user.click(
      screen.getByRole('button', { name: 'Edit Technical round' }),
    )
    await user.clear(screen.getByLabelText('Round name *'))
    await user.type(screen.getByLabelText('Round name *'), 'Updated round')
    act(() =>
      client.setQueryData(applicationKeys.interviews('session-one', id), [
        { ...interview, version: 6, notes: 'Newer' },
      ]),
    )
    await user.click(screen.getByRole('button', { name: 'Save interview' }))
    await waitFor(() =>
      expect(api.updateInterview).toHaveBeenCalledWith(id, interview.id, {
        roundName: 'Updated round',
        interviewType: 'TECHNICAL',
        status: 'SCHEDULED',
        scheduledAt: interview.scheduledAt,
        interviewerName: 'Alex',
        notes: 'Private notes',
        feedback: null,
        outcome: 'Pending',
        expectedVersion: 5,
      }),
    )
  })

  it('reschedules an interview using the selected local time', async () => {
    vi.mocked(api.listInterviews).mockResolvedValue([interview])
    vi.mocked(api.updateInterview).mockResolvedValue(interview)
    const user = userEvent.setup()
    setup()
    await screen.findByText('Technical round')
    await user.click(
      screen.getByRole('button', { name: 'Edit Technical round' }),
    )
    const input = screen.getByLabelText('Scheduled date and time (local)')
    await user.clear(input)
    await user.type(input, '2027-03-04T15:45')
    await user.click(screen.getByRole('button', { name: 'Save interview' }))
    await waitFor(() =>
      expect(api.updateInterview).toHaveBeenCalledWith(
        id,
        interview.id,
        expect.objectContaining({
          scheduledAt: new Date('2027-03-04T15:45').toISOString(),
          expectedVersion: 5,
        }),
      ),
    )
  })

  it('blocks conflict retries until a successful explicit reload', async () => {
    vi.mocked(api.listInterviews)
      .mockResolvedValueOnce([interview])
      .mockResolvedValue([
        { ...interview, version: 6, roundName: 'Latest round' },
      ])
    vi.mocked(api.updateInterview).mockRejectedValue(
      new ApiError('conflict', 409),
    )
    const user = userEvent.setup()
    setup()
    await screen.findByText('Technical round')
    await user.click(
      screen.getByRole('button', { name: 'Edit Technical round' }),
    )
    await user.click(screen.getByRole('button', { name: 'Save interview' }))
    expect(
      await screen.findByText(/This interview changed/),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Save interview' }),
    ).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Reload interviews' }))
    expect(await screen.findByText('Latest round')).toBeInTheDocument()
    expect(
      screen.queryByRole('button', { name: 'Save interview' }),
    ).not.toBeInTheDocument()
  })

  it('confirms deletion without optimistic removal and invalidates both queries', async () => {
    let finish!: () => void
    vi.mocked(api.listInterviews).mockResolvedValue([interview])
    vi.mocked(api.deleteInterview).mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const user = userEvent.setup()
    const { client } = setup()
    const upcomingKey = applicationKeys.upcoming('session-one', {
      page: 0,
      size: 20,
    })
    client.setQueryData(upcomingKey, emptyPage)
    await screen.findByText('Technical round')
    await user.click(
      screen.getByRole('button', { name: 'Delete Technical round' }),
    )
    expect(api.deleteInterview).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Confirm delete' }))
    expect(screen.getByText('Technical round')).toBeInTheDocument()
    await act(async () => finish())
    await waitFor(() => expect(api.listInterviews).toHaveBeenCalledTimes(2))
    expect(api.deleteInterview).toHaveBeenCalledWith(id, interview.id)
    expect(client.getQueryState(upcomingKey)?.isInvalidated).toBe(true)
  })

  it('requires reload for ambiguous failures without replaying writes', async () => {
    vi.mocked(api.createInterview).mockRejectedValue(new ApiError('offline'))
    const user = userEvent.setup()
    setup()
    await screen.findByText('No interviews yet.')
    await user.click(screen.getByRole('button', { name: 'Add interview' }))
    await user.type(screen.getByLabelText('Round name *'), 'Review')
    await user.selectOptions(screen.getByLabelText('Interview type *'), 'OTHER')
    await user.selectOptions(
      screen.getByLabelText('Interview status *'),
      'COMPLETED',
    )
    await user.click(screen.getByRole('button', { name: 'Save interview' }))
    expect(
      await screen.findByText(/change could not be confirmed/),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Save interview' }),
    ).toBeDisabled()
    expect(api.createInterview).toHaveBeenCalledTimes(1)
  })

  it('prevents duplicate submissions while a create is pending', async () => {
    let finish!: (value: api.Interview) => void
    vi.mocked(api.createInterview).mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const user = userEvent.setup()
    setup()
    await screen.findByText('No interviews yet.')
    await user.click(screen.getByRole('button', { name: 'Add interview' }))
    await user.type(screen.getByLabelText('Round name *'), 'Review')
    await user.selectOptions(screen.getByLabelText('Interview type *'), 'OTHER')
    await user.selectOptions(
      screen.getByLabelText('Interview status *'),
      'COMPLETED',
    )
    await user.click(screen.getByRole('button', { name: 'Save interview' }))
    expect(
      await screen.findByRole('button', { name: 'Saving...' }),
    ).toBeDisabled()
    expect(api.createInterview).toHaveBeenCalledTimes(1)
    await act(async () => finish(interview))
    await waitFor(() =>
      expect(
        screen.queryByRole('button', { name: 'Saving...' }),
      ).not.toBeInTheDocument(),
    )
  })

  it('shows delete failures without removing the interview', async () => {
    vi.mocked(api.listInterviews).mockResolvedValue([interview])
    vi.mocked(api.deleteInterview).mockRejectedValue(
      new ApiError('Access denied', 403),
    )
    const user = userEvent.setup()
    setup()
    await screen.findByText('Technical round')
    await user.click(
      screen.getByRole('button', { name: 'Delete Technical round' }),
    )
    await user.click(screen.getByRole('button', { name: 'Confirm delete' }))
    expect(await screen.findByText('Access denied')).toBeInTheDocument()
    expect(screen.getByText('Technical round')).toBeInTheDocument()
  })

  it('does not expose prior session data after a session change', async () => {
    vi.mocked(api.listInterviews)
      .mockResolvedValueOnce([interview])
      .mockImplementation(() => new Promise(() => {}))
    const { rerender, view } = setup()
    await screen.findByText('Technical round')
    rerender(view({ ...auth, sessionId: 'session-two' }))
    expect(screen.queryByText('Technical round')).not.toBeInTheDocument()
    expect(screen.getByText('Loading interviews...')).toBeInTheDocument()
  })

  it('does not apply a late mutation result to a new session', async () => {
    let finish!: (value: api.Interview) => void
    vi.mocked(api.createInterview).mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const user = userEvent.setup()
    const { rerender, view } = setup()
    await screen.findByText('No interviews yet.')
    await user.click(screen.getByRole('button', { name: 'Add interview' }))
    await user.type(screen.getByLabelText('Round name *'), 'Review')
    await user.selectOptions(screen.getByLabelText('Interview type *'), 'HR')
    await user.selectOptions(
      screen.getByLabelText('Interview status *'),
      'COMPLETED',
    )
    await user.click(screen.getByRole('button', { name: 'Save interview' }))
    vi.mocked(api.listInterviews).mockImplementation(
      () => new Promise(() => {}),
    )
    rerender(view({ ...auth, sessionId: 'session-two' }))
    await act(async () => finish(interview))
    expect(screen.getByText('Loading interviews...')).toBeInTheDocument()
    expect(screen.queryByText('Technical round')).not.toBeInTheDocument()
  })
})

describe('upcoming interviews', () => {
  it('renders the backend page, links to the application, and paginates', async () => {
    vi.mocked(api.listUpcomingInterviews).mockImplementation(
      async (params = {}) => ({
        items:
          params.page === 0
            ? [{ interview, companyName: 'Acme', jobTitle: 'Engineer' }]
            : [],
        page: params.page ?? 0,
        size: 20,
        totalElements: 21,
        totalPages: 2,
      }),
    )
    const user = userEvent.setup()
    setup('upcoming')
    const link = await screen.findByRole('link', {
      name: /Technical round at Acme for Engineer/,
    })
    expect(link).toHaveAttribute('href', `/applications/${id}`)
    expect(screen.getByText('Acme · Engineer')).toBeInTheDocument()
    expect(screen.getByText('TECHNICAL')).toBeInTheDocument()
    expect(screen.getByText('Page 1 of 2 · 21 total')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Next' }))
    expect(
      await screen.findByText('No upcoming interviews on this page.'),
    ).toBeInTheDocument()
    expect(api.listUpcomingInterviews).toHaveBeenCalledWith(
      { page: 1, size: 20 },
      expect.any(AbortSignal),
    )
    await user.click(screen.getByRole('button', { name: 'Previous' }))
    expect(await screen.findByText('Acme · Engineer')).toBeInTheDocument()
  })

  it('shows loading, error, retry, empty and isolates sessions', async () => {
    let resolve!: (value: api.UpcomingInterviewPage) => void
    vi.mocked(api.listUpcomingInterviews).mockImplementationOnce(
      () =>
        new Promise((done) => {
          resolve = done
        }),
    )
    const first = setup('upcoming')
    expect(
      screen.getByText('Loading upcoming interviews...'),
    ).toBeInTheDocument()
    await act(async () => resolve(emptyPage))
    expect(
      await screen.findByText('No upcoming interviews on this page.'),
    ).toBeInTheDocument()
    first.unmount()
    vi.mocked(api.listUpcomingInterviews)
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce({
        items: [{ interview, companyName: 'Acme', jobTitle: 'Engineer' }],
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
      })
      .mockImplementation(() => new Promise(() => {}))
    const { rerender, view } = setup('upcoming')
    expect(
      await screen.findByText('Upcoming interviews could not be loaded.'),
    ).toBeInTheDocument()
    await userEvent.click(
      screen.getByRole('button', { name: 'Retry upcoming interviews' }),
    )
    expect(await screen.findByText('Acme · Engineer')).toBeInTheDocument()
    rerender(view({ ...auth, sessionId: 'session-two' }))
    expect(screen.queryByText('Acme · Engineer')).not.toBeInTheDocument()
    expect(
      within(screen.getByRole('status')).getByText(
        'Loading upcoming interviews...',
      ),
    ).toBeInTheDocument()
  })
})
