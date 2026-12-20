import { z } from 'zod'

const environmentSchema = z.object({
  VITE_API_BASE_URL: z.url().refine((value) => {
    if (!URL.canParse(value)) return false
    const url = new URL(value)
    return (
      ['http:', 'https:'].includes(url.protocol) &&
      !url.username &&
      !url.password &&
      !url.search &&
      !url.hash
    )
  }, 'VITE_API_BASE_URL must be an HTTP(S) URL without credentials, query, or fragment'),
})

export function parseEnvironment(input: unknown) {
  const result = environmentSchema.safeParse(input)

  if (!result.success) {
    throw new Error(
      'Invalid frontend environment: set VITE_API_BASE_URL to an absolute HTTP(S) URL. See .env.example.',
    )
  }

  return { apiBaseUrl: result.data.VITE_API_BASE_URL } as const
}

export const env = parseEnvironment({
  VITE_API_BASE_URL: import.meta.env.VITE_API_BASE_URL,
})
