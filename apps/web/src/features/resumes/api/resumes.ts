import { z } from 'zod'
import { apiClient } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'

export const resumeSchema = z.looseObject({
  id: z.string(),
  title: z.string(),
  activeVersionId: z.string().nullable(),
  version: z.number().int().nonnegative(),
  createdAt: z.string(),
  updatedAt: z.string(),
  archivedAt: z.string().nullable(),
})
const versionSchema = z.looseObject({
  id: z.string(),
  versionNumber: z.number().int().positive(),
  status: z.enum(['PROCESSING', 'READY', 'FAILED', 'REJECTED']),
})
const detailSchema = z.looseObject({
  resume: resumeSchema,
  versions: z.array(versionSchema),
})
const pageSchema = z.looseObject({
  items: z.array(resumeSchema),
  page: z.number().int().nonnegative(),
  size: z.number().int().positive(),
  totalElements: z.number().int().nonnegative(),
  totalPages: z.number().int().nonnegative(),
})
export type Resume = z.infer<typeof resumeSchema>
export type ResumeDetail = z.infer<typeof detailSchema>
export type ResumePage = z.infer<typeof pageSchema>

function parse<T>(value: unknown, schema: z.ZodType<T>): T {
  const parsed = z
    .object({ success: z.literal(true), data: schema })
    .safeParse(value)
  if (!parsed.success) throw new ApiError('Invalid resume response.')
  return parsed.data.data
}

const root = '/resumes'
const path = (id: string) => `${root}/${encodeURIComponent(id)}`

export async function listResumes(
  page: number,
  archived: boolean,
  signal?: AbortSignal,
): Promise<ResumePage> {
  const response = await apiClient.get<unknown>(root, {
    params: { page, size: 20, archived },
    signal,
  })
  return parse(response.data, pageSchema)
}

export async function getResume(
  id: string,
  signal?: AbortSignal,
): Promise<ResumeDetail> {
  const response = await apiClient.get<unknown>(path(id), { signal })
  return parse(response.data, detailSchema)
}

export async function createResume(title: string): Promise<Resume> {
  const response = await apiClient.post<unknown>(root, { title })
  return parse(response.data, resumeSchema)
}

export async function renameResume(
  id: string,
  title: string,
  expectedVersion: number,
): Promise<Resume> {
  const response = await apiClient.put<unknown>(path(id), {
    title,
    expectedVersion,
  })
  return parse(response.data, resumeSchema)
}

export async function archiveResume(id: string): Promise<Resume> {
  const response = await apiClient.post<unknown>(`${path(id)}/archive`)
  return parse(response.data, resumeSchema)
}

export async function restoreResume(id: string): Promise<Resume> {
  const response = await apiClient.post<unknown>(`${path(id)}/restore`)
  return parse(response.data, resumeSchema)
}
