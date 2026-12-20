import axios from 'axios'
import { z } from 'zod'

const backendErrorSchema = z.object({
  success: z.literal(false),
  code: z.string(),
  message: z.string(),
  errors: z.array(
    z.object({ field: z.string().nullable(), message: z.string() }),
  ),
  timestamp: z.string(),
})

export type BackendError = z.infer<typeof backendErrorSchema>

export class ApiError extends Error {
  readonly status: number | undefined
  readonly details: BackendError | undefined

  constructor(message: string, status?: number, details?: BackendError) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.details = details
  }
}

export function normalizeApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  if (axios.isAxiosError(error)) {
    const parsed = backendErrorSchema.safeParse(error.response?.data)
    return new ApiError(
      parsed.success
        ? parsed.data.message
        : 'The request could not be completed.',
      error.response?.status,
      parsed.success ? parsed.data : undefined,
    )
  }
  return new ApiError('An unexpected error occurred.')
}
