import { ApiError } from '@/services/api/api-error'

export function loginErrorMessage(error: unknown): string {
  if (
    error instanceof ApiError &&
    (error.details?.code === 'AUTHENTICATION_FAILED' || error.status === 401)
  )
    return 'Email or password is incorrect.'
  return authErrorMessage(error)
}

export function authErrorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.details?.code === 'INVALID_TOKEN')
      return 'This link is invalid or has expired. Request a new link.'
    if (error.details?.code === 'INVALID_PASSWORD')
      return 'The password does not meet the password requirements.'
    if (error.status === 429)
      return 'Too many requests. Please try again later.'
    if (error.details?.code === 'VALIDATION_ERROR')
      return 'Please check your information and try again.'
  }
  return 'We could not complete your request. Please try again.'
}

export function registrationFieldErrors(error: unknown): {
  email?: string
  password?: string
} {
  if (
    !(error instanceof ApiError) ||
    error.details?.code !== 'VALIDATION_ERROR'
  )
    return {}
  const result: { email?: string; password?: string } = {}
  for (const field of error.details.errors) {
    if (field.field === 'email')
      result.email = 'Enter a valid email address of 254 characters or fewer.'
    if (field.field === 'password')
      result.password = 'Password does not meet the requirements below.'
  }
  return result
}
