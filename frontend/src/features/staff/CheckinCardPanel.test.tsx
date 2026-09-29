import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/staff'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { CheckinCardPanel } from './CheckinCardPanel'

vi.mock('@/api/endpoints/staff', () => ({ fetchCheckinCard: vi.fn(), reissueCheckinCard: vi.fn() }))
const mocked = vi.mocked(api)

const CARD = {
  staffId: 's1', employeeNumber: 'EMP-2026-000001', fullName: 'Priya Nair', designation: 'Teacher',
  qrPayload: `SMSTAFF1:${'a'.repeat(32)}`,
}

function renderPanel() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter>
            <CheckinCardPanel staffId="s1" firstName="Priya" />
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('CheckinCardPanel', () => {
  beforeEach(() => vi.resetAllMocks())

  it('shows the QR code and a printable ID card', async () => {
    mocked.fetchCheckinCard.mockResolvedValue(CARD)
    renderPanel()

    expect(await screen.findByRole('img', { name: 'Check-in QR code for Priya Nair' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Print ID card/ })).toHaveAttribute('href', '/print/staff-card/s1')
  })

  it('issues a new card only after confirming, and shows the new code', async () => {
    mocked.fetchCheckinCard.mockResolvedValue(CARD)
    mocked.reissueCheckinCard.mockResolvedValue({ ...CARD, qrPayload: `SMSTAFF1:${'b'.repeat(32)}` })
    renderPanel()

    const before = (await screen.findByRole('img', { name: /Check-in QR code/ })).innerHTML
    await userEvent.click(screen.getByRole('button', { name: 'Issue new card' }))
    expect(mocked.reissueCheckinCard).not.toHaveBeenCalled()
    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent('The old card stops working straight away.')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Issue new card' }))

    await waitFor(() => expect(mocked.reissueCheckinCard).toHaveBeenCalledWith('s1'))
    await waitFor(() =>
      expect(screen.getByRole('img', { name: /Check-in QR code/ }).innerHTML).not.toEqual(before))
  })
})
