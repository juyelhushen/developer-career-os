export interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
  timestamp: string
}

export interface CredentialsRequest {
  email: string
  password: string
}

export type RegisterRequest = CredentialsRequest
export type LoginRequest = CredentialsRequest

export interface EmailRequest {
  email: string
}

export type ResendVerificationRequest = EmailRequest
export type ForgotPasswordRequest = EmailRequest

export interface VerifyEmailRequest {
  token: string
}

export interface ResetPasswordRequest {
  token: string
  newPassword: string
}

export interface RegisterData {
  message: string
}

export interface SessionData {
  accessToken: string
  tokenType: string
  expiresIn: number
  expiresAt: string
  sessionId: string
}

export type RegisterResponse = ApiResponse<RegisterData>
export type SessionResponse = ApiResponse<SessionData>
export type MessageResponse = ApiResponse<null>
export type CsrfResponse = ApiResponse<string>
