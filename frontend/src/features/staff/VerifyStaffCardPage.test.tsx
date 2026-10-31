import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as api from '@/api/endpoints/staff'
import { VerifyStaffCardPage } from './VerifyStaffCardPage'

const auth = vi.hoisted(() => ({ can: (() => true) as (permission: string) => boolean }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => auth }))
vi.mock('@/api/endpoints/staff', () => ({ checkStaffCard: vi.fn() }))

const mocked = vi.mocked(api)
const CODE = '3F9A1C7E5B2D4A6F8E0C1B3D5F7A9C2E'

function Where() {
  return <p data-testid="where">{useLocation().pathname}</p>
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/v" element={<><VerifyStaffCardPage /><Where /></>} />
          <Route path="/v/:code" element={<><VerifyStaffCardPage /><Where /></>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  auth.can = () => true
})

describe('Checking a staff ID card', () => {
  it('valid: photo, name, designation and Valid; the code leaves the address and is never on the page', async () => {
    mocked.checkStaffCard.mockResolvedValue({
      result: 'VALID', fullName: 'Lakshmi Narayanan', designation: 'Senior Teacher', photo: 'data:image/png;base64,AAAA',
    })
    const { container } = renderAt(`/V/${CODE}`)

    expect(await screen.findByRole('status')).toHaveTextContent('Valid')
    expect(screen.getByText('Lakshmi Narayanan')).toBeInTheDocument()
    expect(screen.getByText('Senior Teacher')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Photo of Lakshmi Narayanan' })).toHaveAttribute('src', 'data:image/png;base64,AAAA')
    expect(mocked.checkStaffCard).toHaveBeenCalledWith(CODE.toLowerCase())
    expect(screen.getByTestId('where')).toHaveTextContent(/^\/v$/)
    expect(container.innerHTML.toUpperCase()).not.toContain(CODE)
  })

  it('not valid, with the reason', async () => {
    mocked.checkStaffCard.mockResolvedValue({
      result: 'NOT_VALID', reason: 'The office switched this card off on 31 Oct 2026: Reported lost',
      fullName: 'Ravi Kumar', designation: 'Driver',
    })
    renderAt(`/v/${CODE.toLowerCase()}`)
    expect(await screen.findByRole('status')).toHaveTextContent('Not valid')
    expect(screen.getByText('The office switched this card off on 31 Oct 2026: Reported lost')).toBeInTheDocument()
    expect(screen.getByText('No photo')).toBeInTheDocument()
  })

  it("not one of this school's cards: no name, the reason only", async () => {
    mocked.checkStaffCard.mockResolvedValue({
      result: 'UNKNOWN', reason: "This is not one of your school's current staff cards.",
    })
    renderAt(`/v/${CODE}`)
    expect(await screen.findByRole('status')).toHaveTextContent('Not valid')
    expect(screen.getByText("This is not one of your school's current staff cards.")).toBeInTheDocument()
    expect(screen.queryByRole('img')).not.toBeInTheDocument()
  })

  it('an error never shows the code', async () => {
    mocked.checkStaffCard.mockRejectedValue(new ApiError(400, 'MALFORMED_REQUEST', `Failed for ${CODE}`))
    const { container } = renderAt(`/v/${CODE}`)
    expect(await screen.findByRole('alert')).toHaveTextContent('The card could not be checked.')
    expect(container.innerHTML.toUpperCase()).not.toContain(CODE)
  })

  it('someone who may not check cards is told so, and nothing is sent', async () => {
    auth.can = (p) => p !== 'staff_card:verify'
    renderAt(`/v/${CODE}`)
    expect(await screen.findByRole('alert')).toHaveTextContent("Only the school's staff can check staff ID cards.")
    expect(mocked.checkStaffCard).not.toHaveBeenCalled()
  })

  it('opened without a card: how to check one', () => {
    renderAt('/v')
    expect(screen.getByText(/Scan the QR code on a staff ID card with your phone's camera/)).toBeInTheDocument()
    expect(mocked.checkStaffCard).not.toHaveBeenCalled()
  })
})
