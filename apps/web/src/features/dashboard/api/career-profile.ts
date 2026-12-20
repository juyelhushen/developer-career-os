import { z } from 'zod'
import { apiClient } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'

export const employmentTypes = [
  'FULL_TIME',
  'PART_TIME',
  'CONTRACT',
  'INTERNSHIP',
  'FREELANCE',
] as const
export const skillCategories = [
  'PROGRAMMING_LANGUAGE',
  'FRAMEWORK',
  'DATABASE',
  'CLOUD',
  'DEVOPS',
  'MESSAGING',
  'TOOL',
  'AI_ML',
  'OTHER',
] as const
export const proficiencyLevels = [
  'BEGINNER',
  'INTERMEDIATE',
  'ADVANCED',
  'EXPERT',
] as const
export const experienceLevels = [
  'ENTRY_LEVEL',
  'SDE_I',
  'SDE_II',
  'SENIOR',
  'LEAD',
  'MANAGER',
] as const
export const workModes = ['ONSITE', 'HYBRID', 'REMOTE', 'ANY'] as const

const text = z.string().nullable()
const number = z.number().nullable()
const audit = { id: z.string(), createdAt: z.string(), updatedAt: z.string() }
export const experienceSchema = z.looseObject({
  ...audit,
  companyName: z.string(),
  jobTitle: z.string(),
  employmentType: z.enum(employmentTypes).nullable(),
  location: text,
  startDate: z.string(),
  endDate: text,
  currentlyWorking: z.boolean(),
  description: text,
})
export const skillSchema = z.looseObject({
  ...audit,
  name: z.string(),
  category: z.enum(skillCategories),
  proficiency: z.enum(proficiencyLevels),
  yearsOfExperience: number,
})
export const educationSchema = z.looseObject({
  ...audit,
  institution: z.string(),
  degree: z.string(),
  fieldOfStudy: text,
  location: text,
  startDate: text,
  endDate: text,
  grade: text,
  gradeScale: text,
})
export const projectSchema = z.looseObject({
  ...audit,
  name: z.string(),
  description: z.string(),
  role: text,
  repositoryUrl: text,
  projectUrl: text,
  startDate: text,
  endDate: text,
  technologies: z.array(z.string()),
})
export const preferenceSchema = z.looseObject({
  ...audit,
  experienceLevel: z.enum(experienceLevels).nullable(),
  workMode: z.enum(workModes).nullable(),
  minimumSalary: number,
  maximumSalary: number,
  currency: text,
  noticePeriodDays: number,
  targetRoles: z.array(z.string()),
  preferredLocations: z.array(z.string()),
})
export const profileSchema = z.looseObject({
  ...audit,
  fullName: z.string(),
  email: z.string(),
  phone: text,
  headline: text,
  summary: text,
  location: text,
  linkedinUrl: text,
  githubUrl: text,
  portfolioUrl: text,
  workExperiences: z.array(experienceSchema),
  skills: z.array(skillSchema),
  educations: z.array(educationSchema),
  projects: z.array(projectSchema),
  careerPreferences: preferenceSchema.nullable(),
})
export type CareerProfile = z.infer<typeof profileSchema>
export type Experience = z.infer<typeof experienceSchema>
export type Skill = z.infer<typeof skillSchema>
export type Education = z.infer<typeof educationSchema>
export type Project = z.infer<typeof projectSchema>
export type Preference = z.infer<typeof preferenceSchema>
export const careerProfileKey = (sessionId: string | null) =>
  ['career-profile', sessionId] as const

async function parseResponse<T>(
  response: unknown,
  schema: z.ZodType<T>,
): Promise<T> {
  const parsed = z
    .object({ success: z.literal(true), data: schema })
    .safeParse(response)
  if (!parsed.success) throw new ApiError('Invalid career profile response.')
  return parsed.data.data
}

export async function getCareerProfile(
  signal?: AbortSignal,
): Promise<CareerProfile | null> {
  try {
    const response = await apiClient.get<unknown>('/career-profile', { signal })
    return await parseResponse(response.data, profileSchema)
  } catch (error) {
    if (
      error instanceof ApiError &&
      error.status === 404 &&
      error.details?.code === 'RESOURCE_NOT_FOUND'
    )
      return null
    throw error
  }
}

export const profileRequestSchema = profileSchema
  .pick({
    fullName: true,
    email: true,
    phone: true,
    headline: true,
    summary: true,
    location: true,
    linkedinUrl: true,
    githubUrl: true,
    portfolioUrl: true,
  })
  .partial()
  .extend({ fullName: z.string(), email: z.string() })
export const experienceRequestSchema = experienceSchema.omit({
  id: true,
  createdAt: true,
  updatedAt: true,
})
export const skillRequestSchema = skillSchema.omit({
  id: true,
  createdAt: true,
  updatedAt: true,
})
export const educationRequestSchema = educationSchema.omit({
  id: true,
  createdAt: true,
  updatedAt: true,
})
export const projectRequestSchema = projectSchema.omit({
  id: true,
  createdAt: true,
  updatedAt: true,
})
export const preferenceRequestSchema = preferenceSchema.omit({
  id: true,
  createdAt: true,
  updatedAt: true,
})
type Payload = Record<string, unknown>
async function write<T>(
  method: 'post' | 'put',
  path: string,
  payload: Payload,
  schema: z.ZodType<T>,
): Promise<T> {
  const response = await apiClient[method]<unknown>(
    `/career-profile${path}`,
    payload,
  )
  return parseResponse(response.data, schema)
}
async function remove(path: string): Promise<void> {
  await apiClient.delete(`/career-profile${path}`)
}
export const createProfile = (payload: z.infer<typeof profileRequestSchema>) =>
  write('post', '', payload, profileSchema)
export const updateProfile = (payload: z.infer<typeof profileRequestSchema>) =>
  write('put', '', payload, profileSchema)
export const createExperience = (
  payload: z.infer<typeof experienceRequestSchema>,
) => write('post', '/experiences', payload, experienceSchema)
export const updateExperience = (
  id: string,
  payload: z.infer<typeof experienceRequestSchema>,
) =>
  write(
    'put',
    `/experiences/${encodeURIComponent(id)}`,
    payload,
    experienceSchema,
  )
export const deleteExperience = (id: string) =>
  remove(`/experiences/${encodeURIComponent(id)}`)
export const createSkill = (payload: z.infer<typeof skillRequestSchema>) =>
  write('post', '/skills', payload, skillSchema)
export const updateSkill = (
  id: string,
  payload: z.infer<typeof skillRequestSchema>,
) => write('put', `/skills/${encodeURIComponent(id)}`, payload, skillSchema)
export const deleteSkill = (id: string) =>
  remove(`/skills/${encodeURIComponent(id)}`)
export const createEducation = (
  payload: z.infer<typeof educationRequestSchema>,
) => write('post', '/education', payload, educationSchema)
export const updateEducation = (
  id: string,
  payload: z.infer<typeof educationRequestSchema>,
) =>
  write('put', `/education/${encodeURIComponent(id)}`, payload, educationSchema)
export const deleteEducation = (id: string) =>
  remove(`/education/${encodeURIComponent(id)}`)
export const createProject = (payload: z.infer<typeof projectRequestSchema>) =>
  write('post', '/projects', payload, projectSchema)
export const updateProject = (
  id: string,
  payload: z.infer<typeof projectRequestSchema>,
) => write('put', `/projects/${encodeURIComponent(id)}`, payload, projectSchema)
export const deleteProject = (id: string) =>
  remove(`/projects/${encodeURIComponent(id)}`)
export async function getPreferences(
  signal?: AbortSignal,
): Promise<Preference> {
  const response = await apiClient.get<unknown>('/career-profile/preferences', {
    signal,
  })
  return parseResponse(response.data, preferenceSchema)
}
export const updatePreferences = (
  payload: z.infer<typeof preferenceRequestSchema>,
) => write('put', '/preferences', payload, preferenceSchema)
