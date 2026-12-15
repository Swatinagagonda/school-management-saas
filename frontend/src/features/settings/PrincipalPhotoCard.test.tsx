import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as client from '@/api/client'
import * as staffApi from '@/api/endpoints/staff'
import { PrincipalPhotoCard } from './PrincipalPhotoCard'

const auth = vi.hoisted(() => ({ roles: ['PRINCIPAL'], staffMember: true }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ user: { fullName: 'Mahesh Murge', firstName: 'Mahesh', roles: auth.roles, staffMember: auth.staffMember } }),
}))
vi.mock('@/api/client', async (original) => ({ ...(await original<typeof import('@/api/client')>()), fetchImageDataUrl: vi.fn() }))
vi.mock('@/api/endpoints/staff', () => ({ uploadMyPhoto: vi.fn(), removeMyPhoto: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => async () => true }))

function renderCard() {
  const queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={queries}><PrincipalPhotoCard /></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.roles = ['PRINCIPAL']
  auth.staffMember = true
  vi.mocked(client.fetchImageDataUrl).mockResolvedValue(null as never)
  vi.mocked(staffApi.uploadMyPhoto).mockResolvedValue(undefined)
})

/* The principal's own photo on School profile (owner, 2026-12-11), shown in the top bar; the dashboard keeps the school logo. */
describe("School profile: the principal's photo", () => {
  it('the principal uploads their own photo', async () => {
    const user = userEvent.setup()
    renderCard()
    expect(await screen.findByRole('heading', { name: "Principal's photo" })).toBeInTheDocument()
    const file = new File(['x'], 'me.png', { type: 'image/png' })
    await user.upload(screen.getByLabelText('Choose a photo file'), file)
    await waitFor(() => expect(staffApi.uploadMyPhoto).toHaveBeenCalled())
    expect(vi.mocked(staffApi.uploadMyPhoto).mock.calls[0]![0]).toBe(file)
  })

  it('anyone else does not see the card', () => {
    auth.roles = ['SCHOOL_ADMIN']
    const { container } = renderCard()
    expect(container).toBeEmptyDOMElement()
  })
})
