import { AxiosError, type AxiosAdapter } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import * as api from '@/features/dashboard/api/career-profile'
import { apiClient } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'

const original = apiClient.defaults.adapter
const audit = { id: 'resource', createdAt: '2026', updatedAt: '2026' }
const experience = {
  ...audit,
  companyName: 'Company',
  jobTitle: 'Engineer',
  employmentType: null,
  location: null,
  startDate: '2020-01-01',
  endDate: null,
  currentlyWorking: false,
  description: null,
}
const skill = {
  ...audit,
  name: 'Java',
  category: 'PROGRAMMING_LANGUAGE' as const,
  proficiency: 'ADVANCED' as const,
  yearsOfExperience: null,
}
const education = {
  ...audit,
  institution: 'School',
  degree: 'Degree',
  fieldOfStudy: null,
  location: null,
  startDate: null,
  endDate: null,
  grade: null,
  gradeScale: null,
}
const project = {
  ...audit,
  name: 'Project',
  description: 'Description',
  role: null,
  repositoryUrl: null,
  projectUrl: null,
  startDate: null,
  endDate: null,
  technologies: ['Java'],
}
const preference = {
  ...audit,
  experienceLevel: null,
  workMode: null,
  minimumSalary: null,
  maximumSalary: null,
  currency: 'INR',
  noticePeriodDays: null,
  targetRoles: ['Developer'],
  preferredLocations: ['Pune'],
}
const profile = {
  ...audit,
  fullName: 'Ada',
  email: 'ada@example.test',
  phone: null,
  headline: null,
  summary: null,
  location: null,
  linkedinUrl: null,
  githubUrl: null,
  portfolioUrl: null,
  workExperiences: [experience],
  skills: [skill],
  educations: [education],
  projects: [project],
  careerPreferences: preference,
  extraField: 'retained',
}

afterEach(() => {
  apiClient.defaults.adapter = original
})

describe('profile API contracts', () => {
  it('parses all nested profile fields and retains new response fields', async () => {
    apiClient.defaults.adapter = async (config) => ({
      data: { success: true, data: profile },
      status: 200,
      statusText: 'OK',
      headers: {},
      config,
    })
    expect(await api.getCareerProfile()).toEqual(profile)
  })

  it('sends every supported write and preference read to the correct endpoint', async () => {
    const calls: {
      method: string | undefined
      url: string | undefined
      body: unknown
    }[] = []
    let response: unknown
    apiClient.defaults.adapter = (async (config) => {
      calls.push({
        method: config.method,
        url: config.url,
        body: config.data ? JSON.parse(config.data) : undefined,
      })
      return {
        data: { success: true, data: response },
        status: 200,
        statusText: 'OK',
        headers: {},
        config,
      }
    }) satisfies AxiosAdapter
    response = profile
    await api.createProfile(profile)
    await api.updateProfile(profile)
    response = experience
    await api.createExperience(experience)
    await api.updateExperience('id', experience)
    await api.deleteExperience('id')
    response = skill
    await api.createSkill(skill)
    await api.updateSkill('id', skill)
    await api.deleteSkill('id')
    response = education
    await api.createEducation(education)
    await api.updateEducation('id', education)
    await api.deleteEducation('id')
    response = project
    await api.createProject(project)
    await api.updateProject('id', project)
    await api.deleteProject('id')
    response = preference
    await api.getPreferences()
    await api.updatePreferences(preference)
    expect(calls.map(({ method, url }) => `${method} ${url}`)).toEqual([
      'post /career-profile',
      'put /career-profile',
      'post /career-profile/experiences',
      'put /career-profile/experiences/id',
      'delete /career-profile/experiences/id',
      'post /career-profile/skills',
      'put /career-profile/skills/id',
      'delete /career-profile/skills/id',
      'post /career-profile/education',
      'put /career-profile/education/id',
      'delete /career-profile/education/id',
      'post /career-profile/projects',
      'put /career-profile/projects/id',
      'delete /career-profile/projects/id',
      'get /career-profile/preferences',
      'put /career-profile/preferences',
    ])
    expect(calls[12]?.body).toMatchObject({ technologies: ['Java'] })
    expect(calls[15]?.body).toMatchObject({
      targetRoles: ['Developer'],
      preferredLocations: ['Pune'],
    })
  })

  it('returns normalized errors without replaying a failed write', async () => {
    let calls = 0
    apiClient.defaults.adapter = async (config) => {
      calls++
      throw new AxiosError('offline', 'ERR_NETWORK', config)
    }
    await expect(api.createSkill(skill)).rejects.toBeInstanceOf(ApiError)
    expect(calls).toBe(1)
  })
})
