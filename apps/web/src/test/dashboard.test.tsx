import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  AuthContext,
  type AuthContextValue,
} from '@/features/auth/context/AuthContext'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import {
  careerProfileKey,
  getCareerProfile,
  type CareerProfile,
} from '@/features/dashboard/api/career-profile'
import { profileCompletion } from '@/features/dashboard/profile-completion'
import { ApiError } from '@/services/api/api-error'

vi.mock('@/features/dashboard/api/career-profile', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  getCareerProfile: vi.fn(),
}))

const profile: CareerProfile = {
  id: 'profile',
  createdAt: '2026-01-01',
  updatedAt: '2026-01-01',
  fullName: 'Ada Example',
  email: 'ada@example.test',
  phone: null,
  location: null,
  linkedinUrl: null,
  githubUrl: null,
  portfolioUrl: null,
  headline: 'Engineer',
  summary: 'Building things',
  workExperiences: [
    {
      id: 'experience',
      companyName: 'Company',
      jobTitle: 'Engineer',
      employmentType: null,
      location: null,
      startDate: '2020-01-01',
      endDate: null,
      currentlyWorking: false,
      description: null,
      createdAt: '2026',
      updatedAt: '2026',
    },
  ],
  skills: [
    {
      id: 'skill',
      name: 'Java',
      category: 'PROGRAMMING_LANGUAGE',
      proficiency: 'ADVANCED',
      yearsOfExperience: null,
      createdAt: '2026',
      updatedAt: '2026',
    },
  ],
  educations: [],
  projects: [],
  careerPreferences: null,
}

const auth: AuthContextValue = {
  status: 'AUTHENTICATED',
  isAuthenticated: true,
  accessToken: 'example',
  sessionId: 'session-one',
  notice: null,
  establishSession: vi.fn(),
  retrySession: vi.fn(),
  abandonRecovery: vi.fn(),
  logout: vi.fn(),
  logoutAll: vi.fn(),
}

function renderDashboard(
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } }),
  initialAuth = auth,
) {
  const view = (value: AuthContextValue) => (
    <QueryClientProvider client={client}>
      <AuthContext.Provider value={value}>
        <MemoryRouter>
          <DashboardPage />
        </MemoryRouter>
      </AuthContext.Provider>
    </QueryClientProvider>
  )
  return { ...render(view(initialAuth)), client, view }
}

beforeEach(() => {
  vi.resetAllMocks()
})

describe('profile completion', () => {
  it('uses seven equally weighted documented sections and trims text', () => {
    const result = profileCompletion(profile)
    expect(result.percentage).toBe(57)
    expect(result.completed).toBe(4)
    expect(
      result.sections
        .filter((section) => !section.complete)
        .map((section) => section.label),
    ).toEqual(['Education', 'Projects', 'Career preferences'])
    expect(
      profileCompletion({ ...profile, headline: '  ', email: ' ' }).percentage,
    ).toBe(29)
  })

  it('treats a meaningful preference, including zero notice, as complete', () => {
    const complete: CareerProfile = {
      ...profile,
      educations: [
        {
          id: 'education',
          institution: 'School',
          degree: 'Degree',
          fieldOfStudy: null,
          location: null,
          startDate: null,
          endDate: null,
          grade: null,
          gradeScale: null,
          createdAt: '2026',
          updatedAt: '2026',
        },
      ],
      projects: [
        {
          id: 'project',
          name: 'Project',
          description: 'Description',
          role: null,
          repositoryUrl: null,
          projectUrl: null,
          startDate: null,
          endDate: null,
          technologies: [],
          createdAt: '2026',
          updatedAt: '2026',
        },
      ],
      careerPreferences: {
        id: 'preference',
        createdAt: '2026',
        updatedAt: '2026',
        experienceLevel: null,
        workMode: null,
        minimumSalary: null,
        maximumSalary: null,
        currency: null,
        noticePeriodDays: 0,
        targetRoles: [],
        preferredLocations: [],
      },
    }
    expect(profileCompletion(complete).percentage).toBe(100)
    complete.careerPreferences!.noticePeriodDays = null
    expect(profileCompletion(complete).percentage).toBe(86)
  })
})

describe('dashboard', () => {
  it('shows a loading skeleton before rendering the real profile and unavailable features', async () => {
    let resolve!: (value: CareerProfile) => void
    vi.mocked(getCareerProfile).mockImplementation(
      () =>
        new Promise((done) => {
          resolve = done
        }),
    )
    renderDashboard()
    expect(
      screen.getByRole('status', { name: 'Loading career profile' }),
    ).toBeInTheDocument()
    expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
    await act(async () => resolve(profile))
    expect(
      await screen.findByRole('heading', { name: 'Welcome, Ada Example.' }),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('progressbar', { name: 'Profile completion' }),
    ).toHaveAttribute('aria-valuenow', '57')
    const sections = screen.getByRole('list', { name: 'Profile sections' })
    expect(
      within(sections).getByText(/Complete · Name and email/),
    ).toBeInTheDocument()
    expect(
      within(sections).getByText(/Missing · At least one education/),
    ).toBeInTheDocument()
    expect(
      screen.getByText(
        /Track applications and prepare for upcoming interviews/,
      ),
    ).toBeInTheDocument()
    expect(
      screen.getByText(/Activity history is not available yet/),
    ).toBeInTheDocument()
    expect(screen.queryByText(/Example Co/)).not.toBeInTheDocument()
  })

  it('shows onboarding when no profile exists without inventing a percentage', async () => {
    vi.mocked(getCareerProfile).mockResolvedValue(null)
    renderDashboard()
    expect(
      await screen.findByText(/profile has not been created yet/),
    ).toBeInTheDocument()
    expect(screen.queryByRole('progressbar')).not.toBeInTheDocument()
    expect(
      screen.getByRole('link', { name: /manage profile/i }),
    ).toHaveAttribute('href', '/profile')
  })

  it('shows a safe error and retries on request', async () => {
    vi.mocked(getCareerProfile)
      .mockRejectedValueOnce(new ApiError('private backend detail', 503))
      .mockResolvedValueOnce(profile)
    renderDashboard()
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Your career profile could not be loaded.',
    )
    expect(screen.queryByText('private backend detail')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(
      await screen.findByRole('heading', { name: 'Welcome, Ada Example.' }),
    ).toBeInTheDocument()
    expect(getCareerProfile).toHaveBeenCalledTimes(2)
  })

  it('caches within a session, refetches on invalidation, and does not expose a previous session', async () => {
    vi.mocked(getCareerProfile)
      .mockResolvedValueOnce(profile)
      .mockResolvedValueOnce(profile)
      .mockResolvedValueOnce(null)
    const { client, rerender, view, unmount } = renderDashboard()
    await screen.findByText('Ada Example.', { exact: false })
    expect(client.getQueryData(careerProfileKey('session-one'))).toEqual(
      profile,
    )
    await act(async () => {
      await client.invalidateQueries({
        queryKey: careerProfileKey('session-one'),
      })
    })
    expect(getCareerProfile).toHaveBeenCalledTimes(2)
    rerender(view({ ...auth, sessionId: 'session-two' }))
    expect(
      screen.queryByText('Ada Example.', { exact: false }),
    ).not.toBeInTheDocument()
    expect(
      await screen.findByText(/profile has not been created yet/),
    ).toBeInTheDocument()
    await waitFor(() =>
      expect(
        client.getQueryData(careerProfileKey('session-one')),
      ).toBeUndefined(),
    )
    unmount()
    await waitFor(() =>
      expect(
        client.getQueryData(careerProfileKey('session-two')),
      ).toBeUndefined(),
    )
  })

  it('does not request protected data without an authenticated session', () => {
    renderDashboard(undefined, {
      ...auth,
      status: 'UNAUTHENTICATED',
      isAuthenticated: false,
      sessionId: null,
    })
    expect(getCareerProfile).not.toHaveBeenCalled()
  })
})
