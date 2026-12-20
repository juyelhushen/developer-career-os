import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  AuthContext,
  type AuthContextValue,
} from '@/features/auth/context/AuthContext'
import { CareerProfilePage } from '@/features/career-profile/CareerProfilePage'
import { ApiError } from '@/services/api/api-error'
import * as api from '@/features/dashboard/api/career-profile'
import {
  sectionSchema,
  experience,
  preferences,
  projects,
} from '@/features/career-profile/sections'

vi.mock('@/features/dashboard/api/career-profile', async (original) => ({
  ...(await original<object>()),
  getCareerProfile: vi.fn(),
  createProfile: vi.fn(),
  updateProfile: vi.fn(),
  createSkill: vi.fn(),
  deleteSkill: vi.fn(),
  updateSkill: vi.fn(),
  updateExperience: vi.fn(),
  deleteExperience: vi.fn(),
  updateEducation: vi.fn(),
  deleteEducation: vi.fn(),
  updateProject: vi.fn(),
  deleteProject: vi.fn(),
  updatePreferences: vi.fn(),
}))
const auth: AuthContextValue = {
  status: 'AUTHENTICATED',
  isAuthenticated: true,
  sessionId: 'session',
  accessToken: 'token',
  notice: null,
  establishSession: vi.fn(),
  retrySession: vi.fn(),
  abandonRecovery: vi.fn(),
  logout: vi.fn(),
  logoutAll: vi.fn(),
}
const profile: api.CareerProfile = {
  id: 'p',
  createdAt: '2026',
  updatedAt: '2026',
  fullName: 'Ada',
  email: 'ada@example.test',
  phone: null,
  headline: 'Engineer',
  summary: 'Summary',
  location: null,
  linkedinUrl: null,
  githubUrl: null,
  portfolioUrl: null,
  workExperiences: [],
  skills: [],
  educations: [],
  projects: [],
  careerPreferences: null,
}
function setup() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={client}>
      <AuthContext.Provider value={auth}>
        <MemoryRouter>
          <CareerProfilePage />
        </MemoryRouter>
      </AuthContext.Provider>
    </QueryClientProvider>,
  )
}
beforeEach(() => {
  vi.resetAllMocks()
})

describe('profile forms', () => {
  it('rejects invalid dates, lists, and salary ranges', () => {
    expect(
      sectionSchema(experience).safeParse({
        companyName: 'A',
        jobTitle: 'B',
        employmentType: '',
        location: '',
        startDate: '2020-02-01',
        endDate: '2020-01-01',
        currentlyWorking: false,
        description: '',
      }).success,
    ).toBe(false)
    expect(
      sectionSchema(projects).safeParse({
        name: 'A',
        description: 'B',
        role: '',
        repositoryUrl: 'ftp://invalid',
        projectUrl: '',
        startDate: '',
        endDate: '',
        technologies: ['Java', ' java '],
      }).success,
    ).toBe(false)
    expect(
      sectionSchema(preferences).safeParse({
        experienceLevel: '',
        workMode: '',
        minimumSalary: '20',
        maximumSalary: '10',
        currency: 'INR',
        noticePeriodDays: '0',
        targetRoles: [],
        preferredLocations: [],
      }).success,
    ).toBe(false)
  })

  it('creates a profile and loads the sections after invalidation', async () => {
    vi.mocked(api.getCareerProfile)
      .mockResolvedValueOnce(null)
      .mockResolvedValue(profile)
    vi.mocked(api.createProfile).mockResolvedValue(profile)
    setup()
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText(/Full name/), 'Ada')
    await user.type(screen.getByLabelText(/Contact email/), 'ada@example.test')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(
      await screen.findByRole('navigation', { name: 'Profile sections' }),
    ).toBeInTheDocument()
    expect(api.createProfile).toHaveBeenCalledWith(
      expect.objectContaining({ fullName: 'Ada', email: 'ada@example.test' }),
    )
  })

  it('preserves personal data when editing summary and supports creating skills', async () => {
    vi.mocked(api.getCareerProfile).mockResolvedValue(profile)
    vi.mocked(api.updateProfile).mockResolvedValue(profile)
    vi.mocked(api.createSkill).mockResolvedValue({
      id: 's',
      name: 'Java',
      category: 'PROGRAMMING_LANGUAGE',
      proficiency: 'ADVANCED',
      yearsOfExperience: null,
      createdAt: '2026',
      updatedAt: '2026',
    })
    setup()
    const user = userEvent.setup()
    await user.click(
      await screen.findByRole('button', { name: 'Edit Professional summary' }),
    )
    await user.clear(screen.getByLabelText('Summary'))
    await user.type(screen.getByLabelText('Summary'), 'New summary')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(api.updateProfile).toHaveBeenCalledWith(
      expect.objectContaining({
        fullName: 'Ada',
        email: 'ada@example.test',
        headline: 'Engineer',
        summary: 'New summary',
      }),
    )
    await user.click(
      await screen.findByRole('button', { name: 'Add technical skills' }),
    )
    const section = document.getElementById('skills')!
    await user.type(within(section).getByLabelText(/Name/), 'Java')
    await user.selectOptions(
      within(section).getByLabelText(/Category/),
      'PROGRAMMING_LANGUAGE',
    )
    await user.selectOptions(
      within(section).getByLabelText(/Proficiency/),
      'ADVANCED',
    )
    await user.click(within(section).getByRole('button', { name: 'Save' }))
    expect(api.createSkill).toHaveBeenCalledWith(
      expect.objectContaining({
        name: 'Java',
        category: 'PROGRAMMING_LANGUAGE',
        proficiency: 'ADVANCED',
      }),
    )
  })

  it('preserves project technologies and confirms deletion', async () => {
    const project = {
      id: 'project',
      name: 'Portfolio',
      description: 'Old',
      role: null,
      repositoryUrl: null,
      projectUrl: null,
      startDate: null,
      endDate: null,
      technologies: ['Java'],
      createdAt: '2026',
      updatedAt: '2026',
    }
    const skill = {
      id: 'skill',
      name: 'Java',
      category: 'PROGRAMMING_LANGUAGE' as const,
      proficiency: 'ADVANCED' as const,
      yearsOfExperience: null,
      createdAt: '2026',
      updatedAt: '2026',
    }
    vi.mocked(api.getCareerProfile).mockResolvedValue({
      ...profile,
      projects: [project],
      skills: [skill],
    })
    vi.mocked(api.updateProject).mockResolvedValue(project)
    vi.mocked(api.deleteSkill).mockResolvedValue()
    setup()
    const user = userEvent.setup()
    await user.click(
      await screen.findByRole('button', { name: 'Edit Portfolio' }),
    )
    const projectSection = document.getElementById('projects')!
    await user.clear(within(projectSection).getByLabelText('Description *'))
    await user.type(
      within(projectSection).getByLabelText('Description *'),
      'Updated',
    )
    await user.click(
      within(projectSection).getByRole('button', { name: 'Save' }),
    )
    expect(api.updateProject).toHaveBeenCalledWith(
      'project',
      expect.objectContaining({
        description: 'Updated',
        technologies: ['Java'],
      }),
    )
    await user.click(await screen.findByRole('button', { name: 'Delete Java' }))
    expect(api.deleteSkill).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Confirm delete' }))
    expect(api.deleteSkill).toHaveBeenCalledWith('skill')
  })

  it('preserves preference lists when changing an unrelated preference', async () => {
    const saved = {
      id: 'pref',
      createdAt: '2026',
      updatedAt: '2026',
      experienceLevel: null,
      workMode: null,
      minimumSalary: null,
      maximumSalary: null,
      currency: 'INR',
      noticePeriodDays: null,
      targetRoles: ['Developer'],
      preferredLocations: ['Pune'],
    }
    vi.mocked(api.getCareerProfile).mockResolvedValue({
      ...profile,
      careerPreferences: saved,
    })
    vi.mocked(api.updatePreferences).mockResolvedValue(saved)
    setup()
    const user = userEvent.setup()
    await user.click(
      await screen.findByRole('button', { name: 'Edit Career preferences' }),
    )
    await user.selectOptions(screen.getByLabelText('Work mode'), 'REMOTE')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(api.updatePreferences).toHaveBeenCalledWith(
      expect.objectContaining({
        workMode: 'REMOTE',
        targetRoles: ['Developer'],
        preferredLocations: ['Pune'],
      }),
    )
  })

  it('creates preferences with INR defaults and clears the end date for current work', async () => {
    const work = {
      id: 'work',
      companyName: 'Acme',
      jobTitle: 'Engineer',
      employmentType: null,
      location: null,
      startDate: '2020-01-01',
      endDate: '2021-01-01',
      currentlyWorking: false,
      description: null,
      createdAt: '2026',
      updatedAt: '2026',
    }
    const saved = {
      id: 'pref',
      createdAt: '2026',
      updatedAt: '2026',
      experienceLevel: null,
      workMode: null,
      minimumSalary: null,
      maximumSalary: null,
      currency: 'INR',
      noticePeriodDays: null,
      targetRoles: [],
      preferredLocations: [],
    }
    vi.mocked(api.getCareerProfile).mockResolvedValue({
      ...profile,
      workExperiences: [work],
    })
    vi.mocked(api.updatePreferences).mockResolvedValue(saved)
    vi.mocked(api.updateExperience).mockResolvedValue(work)
    setup()
    const user = userEvent.setup()
    await user.click(
      await screen.findByRole('button', { name: 'Edit Career preferences' }),
    )
    await user.click(
      within(document.getElementById('preferences')!).getByRole('button', {
        name: 'Save',
      }),
    )
    expect(api.updatePreferences).toHaveBeenCalledWith(
      expect.objectContaining({
        currency: 'INR',
        targetRoles: [],
        preferredLocations: [],
      }),
    )
    await user.click(
      await screen.findByRole('button', { name: 'Edit Engineer at Acme' }),
    )
    const section = document.getElementById('experience')!
    await user.click(within(section).getByLabelText('Currently working'))
    expect(within(section).getByLabelText('End date')).toBeDisabled()
    expect(within(section).getByLabelText('End date')).toHaveValue('')
    await user.click(within(section).getByRole('button', { name: 'Save' }))
    expect(api.updateExperience).toHaveBeenCalledWith(
      'work',
      expect.objectContaining({ currentlyWorking: true, endDate: null }),
    )
  })

  it('refetches after an ambiguous write without replaying it', async () => {
    vi.mocked(api.getCareerProfile).mockResolvedValue(profile)
    vi.mocked(api.createSkill).mockRejectedValue(new ApiError('offline'))
    setup()
    const user = userEvent.setup()
    await user.click(
      await screen.findByRole('button', { name: 'Add technical skills' }),
    )
    const section = document.getElementById('skills')!
    await user.type(within(section).getByLabelText(/Name/), 'Java')
    await user.selectOptions(
      within(section).getByLabelText(/Category/),
      'PROGRAMMING_LANGUAGE',
    )
    await user.selectOptions(
      within(section).getByLabelText(/Proficiency/),
      'ADVANCED',
    )
    await user.click(within(section).getByRole('button', { name: 'Save' }))
    expect(
      await within(section).findByText(/Save could not be confirmed/),
    ).toBeInTheDocument()
    expect(api.createSkill).toHaveBeenCalledTimes(1)
    expect(api.getCareerProfile).toHaveBeenCalledTimes(2)
  })

  it('does not invalidate the old session after logout during a write', async () => {
    vi.mocked(api.getCareerProfile).mockResolvedValue(profile)
    let finish!: (value: api.Skill) => void
    vi.mocked(api.createSkill).mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const client = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    })
    const invalidate = vi.spyOn(client, 'invalidateQueries')
    const view = (value: AuthContextValue) => (
      <QueryClientProvider client={client}>
        <AuthContext.Provider value={value}>
          <MemoryRouter>
            <CareerProfilePage />
          </MemoryRouter>
        </AuthContext.Provider>
      </QueryClientProvider>
    )
    const rendered = render(view(auth))
    const user = userEvent.setup()
    await user.click(
      await screen.findByRole('button', { name: 'Add technical skills' }),
    )
    const section = document.getElementById('skills')!
    await user.type(within(section).getByLabelText(/Name/), 'Java')
    await user.selectOptions(
      within(section).getByLabelText(/Category/),
      'PROGRAMMING_LANGUAGE',
    )
    await user.selectOptions(
      within(section).getByLabelText(/Proficiency/),
      'ADVANCED',
    )
    await user.click(within(section).getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.createSkill).toHaveBeenCalledTimes(1))
    rendered.rerender(
      view({
        ...auth,
        status: 'UNAUTHENTICATED',
        isAuthenticated: false,
        sessionId: null,
      }),
    )
    await act(async () =>
      finish({
        id: 's',
        name: 'Java',
        category: 'PROGRAMMING_LANGUAGE',
        proficiency: 'ADVANCED',
        yearsOfExperience: null,
        createdAt: '2026',
        updatedAt: '2026',
      }),
    )
    expect(invalidate).not.toHaveBeenCalled()
  })

  it('edits and deletes education using its resource endpoint', async () => {
    const item = {
      id: 'edu',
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
    }
    vi.mocked(api.getCareerProfile).mockResolvedValue({
      ...profile,
      educations: [item],
    })
    vi.mocked(api.updateEducation).mockResolvedValue(item)
    vi.mocked(api.deleteEducation).mockResolvedValue()
    setup()
    const user = userEvent.setup()
    await user.click(
      await screen.findByRole('button', { name: 'Edit Degree · School' }),
    )
    const section = document.getElementById('education')!
    await user.clear(within(section).getByLabelText('Grade'))
    await user.type(within(section).getByLabelText('Grade'), '8.5')
    await user.click(within(section).getByRole('button', { name: 'Save' }))
    expect(api.updateEducation).toHaveBeenCalledWith(
      'edu',
      expect.objectContaining({
        institution: 'School',
        degree: 'Degree',
        grade: '8.5',
      }),
    )
    await user.click(
      await screen.findByRole('button', { name: 'Delete Degree · School' }),
    )
    await user.click(screen.getByRole('button', { name: 'Confirm delete' }))
    expect(api.deleteEducation).toHaveBeenCalledWith('edu')
  })
})
