import { apiClient } from '@/services/api/api-client'
import { ApiError } from '@/services/api/api-error'
import type { CsrfResponse } from './auth-types'

const csrfCookieName = 'XSRF-TOKEN'
const csrfHeaderName = 'X-XSRF-TOKEN'

export async function getCsrf(): Promise<CsrfResponse> {
  const response = await apiClient.get<CsrfResponse>('/auth/csrf', {
    withCredentials: true,
  })
  return response.data
}

export async function csrfHeaders(): Promise<Record<string, string>> {
  await getCsrf()

  const cookie = document.cookie
    .split(';')
    .map((part) => part.trim())
    .find((part) => part.startsWith(`${csrfCookieName}=`))

  if (!cookie) {
    throw new ApiError(
      'CSRF cookie is unavailable. Check the API cookie and browser configuration.',
    )
  }

  let token: string
  try {
    token = decodeURIComponent(cookie.slice(csrfCookieName.length + 1))
  } catch {
    throw new ApiError('The CSRF cookie is invalid. Request a new token.')
  }
  if (!token)
    throw new ApiError('The CSRF cookie is empty. Request a new token.')

  return { [csrfHeaderName]: token }
}
