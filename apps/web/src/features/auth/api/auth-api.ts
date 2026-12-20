import { apiClient } from '@/services/api/api-client'
import { csrfHeaders } from './csrf'
export { getCsrf } from './csrf'
import type {
  ForgotPasswordRequest,
  LoginRequest,
  MessageResponse,
  RegisterRequest,
  RegisterResponse,
  ResendVerificationRequest,
  ResetPasswordRequest,
  SessionResponse,
  VerifyEmailRequest,
} from './auth-types'

const credentials = { withCredentials: true } as const

export async function register(
  request: RegisterRequest,
): Promise<RegisterResponse> {
  const response = await apiClient.post<RegisterResponse>(
    '/auth/register',
    request,
    credentials,
  )
  return response.data
}

export async function verifyEmail(
  request: VerifyEmailRequest,
): Promise<MessageResponse> {
  const response = await apiClient.post<MessageResponse>(
    '/auth/verify-email',
    request,
    credentials,
  )
  return response.data
}

export async function resendVerification(
  request: ResendVerificationRequest,
): Promise<MessageResponse> {
  const response = await apiClient.post<MessageResponse>(
    '/auth/resend-verification',
    request,
    credentials,
  )
  return response.data
}

export async function login(request: LoginRequest): Promise<SessionResponse> {
  const headers = await csrfHeaders()
  const response = await apiClient.post<SessionResponse>(
    '/auth/login',
    request,
    {
      ...credentials,
      headers,
      withXSRFToken: false,
    },
  )
  return response.data
}

export async function forgotPassword(
  request: ForgotPasswordRequest,
): Promise<MessageResponse> {
  const response = await apiClient.post<MessageResponse>(
    '/auth/forgot-password',
    request,
    credentials,
  )
  return response.data
}

export async function resetPassword(
  request: ResetPasswordRequest,
): Promise<MessageResponse> {
  const response = await apiClient.post<MessageResponse>(
    '/auth/reset-password',
    request,
    credentials,
  )
  return response.data
}

export async function refresh(): Promise<SessionResponse> {
  const headers = await csrfHeaders()
  const response = await apiClient.post<SessionResponse>(
    '/auth/refresh',
    undefined,
    {
      ...credentials,
      headers,
      withXSRFToken: false,
    },
  )
  return response.data
}

export async function logout(): Promise<void> {
  const headers = await csrfHeaders()
  await apiClient.post<void>('/auth/logout', undefined, {
    ...credentials,
    headers,
    withXSRFToken: false,
  })
}

export async function logoutAll(accessToken: string): Promise<void> {
  await apiClient.post<void>('/auth/logout-all', undefined, {
    ...credentials,
    headers: { Authorization: `Bearer ${accessToken}` },
  })
}
