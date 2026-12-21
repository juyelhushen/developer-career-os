import { z } from 'zod'
import {
  employmentTypes,
  workModes,
} from '@/features/dashboard/api/career-profile'
import { apiClient } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'

export const applicationStatuses = [
  'SAVED',
  'APPLIED',
  'ASSESSMENT',
  'INTERVIEW',
  'OFFER',
  'REJECTED',
  'WITHDRAWN',
] as const
export const interviewTypes = [
  'HR',
  'TECHNICAL',
  'CODING',
  'SYSTEM_DESIGN',
  'MANAGERIAL',
  'BEHAVIORAL',
  'OTHER',
] as const
export const interviewStatuses = [
  'SCHEDULED',
  'COMPLETED',
  'CANCELLED',
] as const

const nullableText = z.string().nullable()
const nullableNumber = z.number().nullable()
const status = z.enum(applicationStatuses)
const interviewType = z.enum(interviewTypes)
const interviewStatus = z.enum(interviewStatuses)

export const applicationSchema = z.looseObject({
  id: z.string(),
  companyName: z.string(),
  jobTitle: z.string(),
  description: nullableText,
  jobUrl: nullableText,
  location: nullableText,
  workMode: z.enum(workModes).nullable(),
  employmentType: z.enum(employmentTypes).nullable(),
  minimumSalary: nullableNumber,
  maximumSalary: nullableNumber,
  currency: z.string(),
  source: nullableText,
  postedDate: nullableText,
  applicationStatus: status,
  appliedDate: nullableText,
  notes: nullableText,
  version: z.number().int(),
  createdAt: z.string(),
  updatedAt: z.string(),
  archivedAt: nullableText,
})
export const statusHistorySchema = z.looseObject({
  previousStatus: status.nullable(),
  newStatus: status,
  changedAt: z.string(),
  note: nullableText,
})
export const interviewSchema = z.looseObject({
  id: z.string(),
  applicationId: z.string(),
  roundName: z.string(),
  interviewType,
  scheduledAt: nullableText,
  status: interviewStatus,
  interviewerName: nullableText,
  notes: nullableText,
  feedback: nullableText,
  outcome: nullableText,
  version: z.number().int(),
  createdAt: z.string(),
  updatedAt: z.string(),
})
export const upcomingInterviewSchema = z.looseObject({
  interview: interviewSchema,
  companyName: z.string(),
  jobTitle: z.string(),
})
const page = <T extends z.ZodType>(item: T) =>
  z.looseObject({
    items: z.array(item),
    page: z.number().int(),
    size: z.number().int(),
    totalElements: z.number().int(),
    totalPages: z.number().int(),
  })
export const applicationPageSchema = page(applicationSchema)
export const upcomingInterviewPageSchema = page(upcomingInterviewSchema)

export type Application = z.infer<typeof applicationSchema>
export type ApplicationPage = z.infer<typeof applicationPageSchema>
export type StatusHistoryEntry = z.infer<typeof statusHistorySchema>
export type Interview = z.infer<typeof interviewSchema>
export type UpcomingInterview = z.infer<typeof upcomingInterviewSchema>
export type UpcomingInterviewPage = z.infer<typeof upcomingInterviewPageSchema>
export type ApplicationStatus = z.infer<typeof status>

export interface ApplicationCreateRequest {
  companyName: string
  jobTitle: string
  description?: string | null
  jobUrl?: string | null
  location?: string | null
  workMode?: (typeof workModes)[number] | null
  employmentType?: (typeof employmentTypes)[number] | null
  minimumSalary?: number | null
  maximumSalary?: number | null
  currency?: string | null
  source?: string | null
  postedDate?: string | null
  appliedDate?: string | null
  notes?: string | null
}
export type ApplicationUpdateRequest = ApplicationCreateRequest & {
  expectedVersion: number
}
export interface StatusTransitionRequest {
  status: ApplicationStatus
  expectedVersion: number
  note?: string | null
}
export interface InterviewCreateRequest {
  roundName: string
  interviewType: (typeof interviewTypes)[number]
  scheduledAt?: string | null
  status: (typeof interviewStatuses)[number]
  interviewerName?: string | null
  notes?: string | null
  feedback?: string | null
  outcome?: string | null
}
export type InterviewUpdateRequest = InterviewCreateRequest & {
  expectedVersion: number
}
export interface PaginationParams {
  page?: number
  size?: number
}
export interface ApplicationListParams extends PaginationParams {
  sort?: `${'updatedAt' | 'createdAt' | 'companyName' | 'jobTitle' | 'applicationStatus' | 'id'},${'asc' | 'desc'}`
  status?: ApplicationStatus
  company?: string
  title?: string
}

function parseResponse<T>(response: unknown, schema: z.ZodType<T>): T {
  const parsed = z
    .object({ success: z.literal(true), data: schema })
    .safeParse(response)
  if (!parsed.success) throw new ApiError('Invalid application response.')
  return parsed.data.data
}

const root = '/applications'
const applicationPath = (id: string) => `${root}/${encodeURIComponent(id)}`
const interviewsPath = (id: string) => `${applicationPath(id)}/interviews`
const interviewPath = (applicationId: string, interviewId: string) =>
  `${interviewsPath(applicationId)}/${encodeURIComponent(interviewId)}`

export async function createApplication(
  payload: ApplicationCreateRequest,
): Promise<Application> {
  const response = await apiClient.post<unknown>(root, payload)
  return parseResponse(response.data, applicationSchema)
}
export async function listApplications(
  params: ApplicationListParams = {},
  signal?: AbortSignal,
): Promise<ApplicationPage> {
  const response = await apiClient.get<unknown>(root, { params, signal })
  return parseResponse(response.data, applicationPageSchema)
}
export async function getApplication(
  id: string,
  signal?: AbortSignal,
): Promise<Application> {
  const response = await apiClient.get<unknown>(applicationPath(id), { signal })
  return parseResponse(response.data, applicationSchema)
}
export async function updateApplication(
  id: string,
  payload: ApplicationUpdateRequest,
): Promise<Application> {
  const response = await apiClient.put<unknown>(applicationPath(id), payload)
  return parseResponse(response.data, applicationSchema)
}
export async function archiveApplication(id: string): Promise<Application> {
  const response = await apiClient.post<unknown>(
    `${applicationPath(id)}/archive`,
  )
  return parseResponse(response.data, applicationSchema)
}
export async function restoreApplication(id: string): Promise<Application> {
  const response = await apiClient.post<unknown>(
    `${applicationPath(id)}/restore`,
  )
  return parseResponse(response.data, applicationSchema)
}
export async function changeApplicationStatus(
  id: string,
  payload: StatusTransitionRequest,
): Promise<Application> {
  const response = await apiClient.post<unknown>(
    `${applicationPath(id)}/status`,
    payload,
  )
  return parseResponse(response.data, applicationSchema)
}
export async function getStatusHistory(
  id: string,
  signal?: AbortSignal,
): Promise<StatusHistoryEntry[]> {
  const response = await apiClient.get<unknown>(
    `${applicationPath(id)}/status-history`,
    { signal },
  )
  return parseResponse(response.data, z.array(statusHistorySchema))
}
export async function createInterview(
  applicationId: string,
  payload: InterviewCreateRequest,
): Promise<Interview> {
  const response = await apiClient.post<unknown>(
    interviewsPath(applicationId),
    payload,
  )
  return parseResponse(response.data, interviewSchema)
}
export async function listInterviews(
  applicationId: string,
  signal?: AbortSignal,
): Promise<Interview[]> {
  const response = await apiClient.get<unknown>(interviewsPath(applicationId), {
    signal,
  })
  return parseResponse(response.data, z.array(interviewSchema))
}
export async function updateInterview(
  applicationId: string,
  interviewId: string,
  payload: InterviewUpdateRequest,
): Promise<Interview> {
  const response = await apiClient.put<unknown>(
    interviewPath(applicationId, interviewId),
    payload,
  )
  return parseResponse(response.data, interviewSchema)
}
export async function deleteInterview(
  applicationId: string,
  interviewId: string,
): Promise<void> {
  await apiClient.delete(interviewPath(applicationId, interviewId))
}
export async function listUpcomingInterviews(
  params: PaginationParams = {},
  signal?: AbortSignal,
): Promise<UpcomingInterviewPage> {
  const response = await apiClient.get<unknown>(`${root}/upcoming-interviews`, {
    params,
    signal,
  })
  return parseResponse(response.data, upcomingInterviewPageSchema)
}
