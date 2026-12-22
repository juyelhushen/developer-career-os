import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import {
  AuthContext,
  type AuthContextValue,
} from '@/features/auth/context/AuthContext'
import { ResumeLibraryPage } from '@/features/resumes/ResumeLibraryPage'
import * as api from '@/features/resumes/api/resumes'
import { ApiError } from '@/services/api/api-error'

vi.mock('@/features/resumes/api/resumes', async (original) => ({
  ...(await original<object>()),
  listResumes: vi.fn(),
  getResume: vi.fn(),
  createResume: vi.fn(),
  renameResume: vi.fn(),
  archiveResume: vi.fn(),
  restoreResume: vi.fn(),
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
const item: api.Resume = {
  id: 'r1',
  title: 'Engineering',
  activeVersionId: 'v1',
  version: 3,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
  archivedAt: null,
}
const page = (items: api.Resume[], number = 0, pages = 1): api.ResumePage => ({
  items,
  page: number,
  size: 20,
  totalElements: items.length,
  totalPages: pages,
})
function setup(initial = auth) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  const view = (value: AuthContextValue) => (
    <QueryClientProvider client={client}>
      <AuthContext.Provider value={value}>
        <ResumeLibraryPage />
      </AuthContext.Provider>
    </QueryClientProvider>
  )
  return { ...render(view(initial)), view, client }
}
beforeEach(() => {
  vi.resetAllMocks()
})

it('shows loading, data, active version and disabled upload', async () => {
  let resolve!: (value: api.ResumePage) => void
  vi.mocked(api.listResumes).mockImplementation(
    () =>
      new Promise((done) => {
        resolve = done
      }),
  )
  vi.mocked(api.getResume).mockResolvedValue({
    resume: item,
    versions: [{ id: 'v1', versionNumber: 2, status: 'READY' }],
  })
  setup()
  expect(screen.getByText('Loading resumes...')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Upload resume' })).toBeDisabled()
  expect(
    screen.getByText('Secure upload is not available yet.'),
  ).toBeInTheDocument()
  await act(async () => resolve(page([item])))
  expect(await screen.findByText('Engineering')).toBeInTheDocument()
  expect(await screen.findByText('Version 2 · READY')).toBeInTheDocument()
  expect(screen.getByText('Active', { selector: 'p' })).toBeInTheDocument()
})

it('retries list errors and renders empty state', async () => {
  vi.mocked(api.listResumes)
    .mockRejectedValueOnce(new Error())
    .mockResolvedValue(page([]))
  const user = userEvent.setup()
  setup()
  await screen.findByText('Resumes could not be loaded.')
  await user.click(screen.getByRole('button', { name: 'Try again' }))
  expect(await screen.findByText(/No resumes yet/)).toBeInTheDocument()
})

it('validates and creates a resume once', async () => {
  vi.mocked(api.listResumes).mockResolvedValue(page([]))
  let finish!: (value: api.Resume) => void
  vi.mocked(api.createResume).mockImplementation(
    () =>
      new Promise((done) => {
        finish = done
      }),
  )
  const user = userEvent.setup()
  setup()
  await screen.findByText(/No resumes yet/)
  await user.click(screen.getByRole('button', { name: 'Create resume' }))
  await user.click(screen.getByRole('button', { name: 'Save resume' }))
  expect(screen.getByRole('alert')).toHaveTextContent('Enter a title')
  await user.type(screen.getByLabelText('Resume title'), ' My resume ')
  await user.click(screen.getByRole('button', { name: 'Save resume' }))
  expect(screen.getByRole('button', { name: 'Saving...' })).toBeDisabled()
  expect(api.createResume).toHaveBeenCalledOnce()
  expect(api.createResume).toHaveBeenCalledWith('My resume')
  await act(async () => finish(item))
  expect(await screen.findByText('Resume created.')).toBeInTheDocument()
})

it('renames with the optimistic version and reports conflicts', async () => {
  vi.mocked(api.listResumes).mockResolvedValue(
    page([{ ...item, activeVersionId: null }]),
  )
  vi.mocked(api.renameResume).mockRejectedValue(new ApiError('Conflict', 409))
  const user = userEvent.setup()
  setup()
  await screen.findByText('Engineering')
  await user.click(screen.getByRole('button', { name: 'Rename Engineering' }))
  await user.clear(screen.getByLabelText('Resume title'))
  await user.type(screen.getByLabelText('Resume title'), 'Updated')
  await user.click(screen.getByRole('button', { name: 'Save resume' }))
  expect(await screen.findByRole('alert')).toHaveTextContent(
    'This resume changed',
  )
  expect(screen.getByRole('button', { name: 'Save resume' })).toBeDisabled()
  expect(api.renameResume).toHaveBeenCalledWith('r1', 'Updated', 3)
})

it('renames successfully and refreshes the list', async () => {
  const plain = { ...item, activeVersionId: null }
  vi.mocked(api.listResumes).mockResolvedValue(page([plain]))
  vi.mocked(api.renameResume).mockResolvedValue({
    ...plain,
    title: 'Updated',
    version: 4,
  })
  const user = userEvent.setup()
  setup()
  await screen.findByText('Engineering')
  await user.click(screen.getByRole('button', { name: 'Rename Engineering' }))
  await user.clear(screen.getByLabelText('Resume title'))
  await user.type(screen.getByLabelText('Resume title'), 'Updated')
  await user.click(screen.getByRole('button', { name: 'Save resume' }))
  expect(await screen.findByText('Resume renamed.')).toBeInTheDocument()
  expect(api.renameResume).toHaveBeenCalledWith('r1', 'Updated', 3)
  expect(api.listResumes).toHaveBeenCalledTimes(2)
})

it('offers a retry when active version details fail', async () => {
  vi.mocked(api.listResumes).mockResolvedValue(page([item]))
  vi.mocked(api.getResume)
    .mockRejectedValueOnce(new Error('offline'))
    .mockResolvedValue({
      resume: item,
      versions: [{ id: 'v1', versionNumber: 2, status: 'READY' }],
    })
  const user = userEvent.setup()
  setup()
  await user.click(
    await screen.findByRole('button', {
      name: 'Retry active version for Engineering',
    }),
  )
  expect(await screen.findByText('Version 2 · READY')).toBeInTheDocument()
})

it('loads archived resumes from the server and restores them after remount', async () => {
  const plain = { ...item, activeVersionId: null }
  const archived = { ...plain, archivedAt: '2026-02-01' }
  let isArchived = false
  vi.mocked(api.listResumes).mockImplementation(async (_page, archivedFilter) =>
    page(archivedFilter === isArchived ? [isArchived ? archived : plain] : []),
  )
  vi.mocked(api.archiveResume).mockImplementation(async () => {
    isArchived = true
    return archived
  })
  vi.mocked(api.restoreResume).mockImplementation(async () => {
    isArchived = false
    return plain
  })
  const user = userEvent.setup()
  const first = setup()
  const firstInvalidation = vi.spyOn(first.client, 'invalidateQueries')
  await screen.findByText('Engineering')
  await user.click(screen.getByRole('button', { name: 'Archive Engineering' }))
  await screen.findByText(/No resumes yet/)
  await waitFor(() =>
    expect(firstInvalidation).toHaveBeenCalledWith({
      queryKey: ['resumes', 'session-one', 'list'],
    }),
  )
  first.unmount()
  const second = setup()
  const secondInvalidation = vi.spyOn(second.client, 'invalidateQueries')
  await screen.findByText(/No resumes yet/)
  await user.selectOptions(screen.getByLabelText('Resume status'), 'archived')
  await user.click(
    await screen.findByRole('button', { name: 'Restore Engineering' }),
  )
  expect(api.archiveResume).toHaveBeenCalledWith('r1')
  expect(api.restoreResume).toHaveBeenCalledWith('r1')
  expect(await screen.findByText('No archived resumes.')).toBeInTheDocument()
  await waitFor(() =>
    expect(secondInvalidation).toHaveBeenCalledWith({
      queryKey: ['resumes', 'session-one', 'list'],
    }),
  )
  await user.selectOptions(screen.getByLabelText('Resume status'), 'active')
  expect(await screen.findByText('Engineering')).toBeInTheDocument()
})

it('requires status reconciliation after an uncertain archive', async () => {
  const plain = { ...item, activeVersionId: null }
  vi.mocked(api.listResumes).mockResolvedValue(page([plain]))
  vi.mocked(api.archiveResume).mockRejectedValue(new Error('offline'))
  vi.mocked(api.getResume).mockResolvedValue({
    resume: { ...plain, archivedAt: '2026-02-01' },
    versions: [],
  })
  const user = userEvent.setup()
  setup()
  await screen.findByText('Engineering')
  await user.click(screen.getByRole('button', { name: 'Archive Engineering' }))
  await user.click(
    await screen.findByRole('button', { name: 'Check status for Engineering' }),
  )
  expect(await screen.findByText('Resume is archived.')).toBeInTheDocument()
  expect(screen.queryByText('Unconfirmed changes')).not.toBeInTheDocument()
})

it('blocks repeat creation when its outcome is uncertain', async () => {
  vi.mocked(api.listResumes).mockResolvedValue(page([]))
  vi.mocked(api.createResume).mockRejectedValue(new Error('offline'))
  const user = userEvent.setup()
  setup()
  await screen.findByText(/No resumes yet/)
  await user.click(screen.getByRole('button', { name: 'Create resume' }))
  await user.type(screen.getByLabelText('Resume title'), 'New')
  await user.click(screen.getByRole('button', { name: 'Save resume' }))
  expect(await screen.findByRole('alert')).toHaveTextContent(
    'could not be confirmed',
  )
  expect(screen.getByRole('button', { name: 'Save resume' })).toBeDisabled()
})

it('paginates using server page numbers', async () => {
  vi.mocked(api.listResumes).mockImplementation(async (number) =>
    page([], number, 2),
  )
  const user = userEvent.setup()
  setup()
  await user.click(await screen.findByRole('button', { name: 'Next' }))
  expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument()
  expect(api.listResumes).toHaveBeenCalledWith(
    1,
    false,
    expect.any(AbortSignal),
  )
})

it('does not expose archived results from a prior session', async () => {
  const archived = { ...item, activeVersionId: null, archivedAt: '2026-02-01' }
  vi.mocked(api.listResumes)
    .mockResolvedValueOnce(page([]))
    .mockResolvedValueOnce(page([archived]))
    .mockResolvedValue(page([]))
  const user = userEvent.setup()
  const { rerender, view } = setup()
  await screen.findByText(/No resumes yet/)
  await user.selectOptions(screen.getByLabelText('Resume status'), 'archived')
  await screen.findByRole('button', { name: 'Restore Engineering' })
  rerender(view({ ...auth, sessionId: 'session-two' }))
  expect(
    screen.queryByRole('button', { name: 'Restore Engineering' }),
  ).not.toBeInTheDocument()
})

it('resets pagination on filter change and retries archived list errors', async () => {
  vi.mocked(api.listResumes).mockImplementation(async (number, archived) => {
    if (archived) throw new Error('offline')
    return page([], number, 2)
  })
  const user = userEvent.setup()
  setup()
  await user.click(await screen.findByRole('button', { name: 'Next' }))
  await screen.findByText('Page 2 of 2')
  await user.selectOptions(screen.getByLabelText('Resume status'), 'archived')
  await screen.findByText('Resumes could not be loaded.')
  expect(api.listResumes).toHaveBeenLastCalledWith(
    0,
    true,
    expect.any(AbortSignal),
  )
  vi.mocked(api.listResumes).mockResolvedValue(page([]))
  await user.click(screen.getByRole('button', { name: 'Try again' }))
  expect(await screen.findByText('No archived resumes.')).toBeInTheDocument()
})
