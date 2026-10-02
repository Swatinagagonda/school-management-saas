import { render, screen } from '@testing-library/react'
import { StrictMode } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as authApi from '@/api/endpoints/auth'
import { tokenStore } from '@/api/tokenStore'
import type { LoginResponse } from '@/api/types'
import { AuthProvider, useAuth } from './AuthProvider'

vi.mock('@/api/endpoints/auth', () => ({ refresh: vi.fn(), login: vi.fn(), logout: vi.fn() }))

function Who() {
  const { user, isInitialising } = useAuth()
  return <p>{isInitialising ? 'loading' : (user?.firstName ?? 'signed out')}</p>
}

const session = {
  accessToken: 'access-2',
  refreshToken: 'refresh-2',
  user: { firstName: 'Meena', permissions: [], roles: [] },
} as unknown as LoginResponse

beforeEach(() => {
  vi.clearAllMocks()
  tokenStore.clear()
})

describe('AuthProvider', () => {
  it('restores a session with one refresh, even when React runs the effect twice', async () => {
    tokenStore.set('access-1', 'refresh-1')
    // A second exchange of the same token would be refused: tokens rotate.
    vi.mocked(authApi.refresh).mockResolvedValueOnce(session).mockRejectedValue(new Error('token already used'))

    render(
      <StrictMode>
        <AuthProvider>
          <Who />
        </AuthProvider>
      </StrictMode>,
    )

    expect(await screen.findByText('Meena')).toBeInTheDocument()
    expect(authApi.refresh).toHaveBeenCalledTimes(1)
    expect(tokenStore.getRefreshToken()).toBe('refresh-2')
  })

  it('signs out when the stored token is refused', async () => {
    tokenStore.set('access-1', 'refresh-old')
    vi.mocked(authApi.refresh).mockRejectedValue(new Error('expired'))

    render(
      <AuthProvider>
        <Who />
      </AuthProvider>,
    )

    expect(await screen.findByText('signed out')).toBeInTheDocument()
    expect(tokenStore.getRefreshToken()).toBeNull()
  })
})
