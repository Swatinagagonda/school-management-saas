import { apiClient } from '../client'
import type {
  AuthenticatedUser,
  LoginRequest,
  LoginResponse,
  RegisterSchoolRequest,
  RegisterSchoolResponse,
} from '../types'

export async function login(payload: LoginRequest): Promise<LoginResponse> {
  const { data } = await apiClient.post<LoginResponse>('/auth/login', payload)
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
