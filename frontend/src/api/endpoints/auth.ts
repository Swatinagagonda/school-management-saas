import { apiClient } from '../client'
import type {
  AuthenticatedUser,
  LoginRequest,
  LoginResponse,
  RegisterSchoolRequest,
  RegisterSchoolResponse,
  SendPhoneCodeResponse,
  VerifyPhoneCodeResponse,
} from '../types'

export async function login(payload: LoginRequest): Promise<LoginResponse> {
  const { data } = await apiClient.post<LoginResponse>('/auth/login', payload)
  return data
}

/** The Super Admin's own door (2026-11-07): platform accounts only. */
export async function platformLogin(payload: LoginRequest): Promise<LoginResponse> {
  const { data } = await apiClient.post<LoginResponse>('/auth/platform/login', payload)
  return data
}

/** The demo school (2026-11-09): which account to open. */
export type DemoRole = 'PRINCIPAL' | 'TEACHER' | 'PARENT'

/** Opens the read-only demo school as its Principal, a Teacher or a Parent. No password; rate-limited. */
export async function demoSignIn(role: DemoRole): Promise<LoginResponse> {
  const { data } = await apiClient.post<LoginResponse>('/auth/demo', { role })
  return data
}

/** Sends a 6-digit code to the number; the answer is the same whether or not it has a login. */
export async function sendPhoneCode(phone: string): Promise<SendPhoneCodeResponse> {
  const { data } = await apiClient.post<SendPhoneCodeResponse>('/auth/phone/send-code', { phone })
  return data
}

export async function verifyPhoneCode(phone: string, code: string): Promise<VerifyPhoneCodeResponse> {
  const { data } = await apiClient.post<VerifyPhoneCodeResponse>('/auth/phone/verify', { phone, code })
  return data
}

/** After a right code, when the number has more than one login. */
export async function choosePhoneAccount(choiceToken: string, accountId: string): Promise<LoginResponse> {
  const { data } = await apiClient.post<LoginResponse>('/auth/phone/choose', { choiceToken, accountId })
  return data
}

export async function refresh(refreshToken: string): Promise<LoginResponse> {
  const { data } = await apiClient.post<LoginResponse>('/auth/refresh', { refreshToken })
  return data
}

export async function logout(refreshToken: string | null): Promise<void> {
  await apiClient.post('/auth/logout', refreshToken ? { refreshToken } : undefined)
}

export async function fetchCurrentUser(): Promise<AuthenticatedUser> {
  const { data } = await apiClient.get<AuthenticatedUser>('/auth/me')
  return data
}

/** Self-service school signup. Public: the caller has no account yet. */
export async function registerSchool(
  payload: RegisterSchoolRequest,
): Promise<RegisterSchoolResponse> {
  const { data } = await apiClient.post<RegisterSchoolResponse>('/auth/register-school', payload)
  return data
}

/**
 * Replaces the caller's own password.
 *
 * The server ends every other session when this succeeds, including the
 * refresh token this tab holds, so the caller should sign in again with the
 * new password to carry on.
 */
export async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
  await apiClient.post('/auth/change-password', { currentPassword, newPassword })
}

/**
 * Asks for a password-reset link by email. Public.
 *
 * Resolves with the server's message whether or not the address has an
 * account -- the reply is deliberately the same either way.
 */
export async function requestPasswordReset(email: string): Promise<string> {
  const { data } = await apiClient.post<{ message: string }>('/auth/forgot-password', { email })
  return data.message
}

/** Sets a new password with the token from an emailed link. Public. */
export async function resetPasswordWithLink(token: string, newPassword: string): Promise<void> {
  await apiClient.post('/auth/reset-password', { token, newPassword })
}
