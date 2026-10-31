import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/staff'
import { StaffCardPanel } from './StaffCardPanel'

const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
const confirm = vi.hoisted(() => ({ answer: true, asked: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))
vi.mock('@/components/ui/ConfirmProvider', () => ({
  useConfirm: () => (options: unknown) => { confirm.asked(options); return Promise.resolve(confirm.answer) },
}))
vi.mock('@/api/endpoints/staff', () => ({
  fetchStaffCard: vi.fn(),
  switchOffStaffCard: vi.fn(),
  switchOnStaffCard: vi.fn(),
  reissueStaffCard: vi.fn(),
}))

const mocked = vi.mocked(api)
const ON = { on: true }
const OFF = { on: false, switchedOffAt: '2026-10-31T05:00:00Z', switchedOffReason: 'Reported lost', switchedOffByName: 'Swati Office' }

function renderPanel() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><StaffCardPanel staffId="sf-1" firstName="Ravi" /></QueryClientProvider>)
}

beforeEach(() => {
  vi.clearAllMocks()
  confirm.answer = true
  mocked.fetchStaffCard.mockResolvedValue(ON)
})

describe('The ID card panel', () => {
  it('a working card: says so, and that printing again keeps the code; never shows the code', async () => {
    const { container } = renderPanel()
    expect(await screen.findByText('Working')).toBeInTheDocument()
    expect(screen.getByText('Shows as valid and checks in.')).toBeInTheDocument()
    expect(screen.getByText('Printing the card again keeps the same code. Only a new card changes it.')).toBeInTheDocument()
    expect(container.querySelector('svg[aria-label*="QR"], canvas, img')).toBeNull()
  })

  it('Switch off asks why, sends it, and shows who switched it off, when and why; Switch on brings it back', async () => {
    const user = userEvent.setup()
    mocked.switchOffStaffCard.mockResolvedValue(OFF)
    mocked.switchOnStaffCard.mockResolvedValue(ON)
    renderPanel()
    await user.click(await screen.findByRole('button', { name: 'Switch off' }))
    const dialog = screen.getByRole('dialog', { name: "Switch off Ravi's card?" })
    await user.type(screen.getByLabelText('Reason (optional)'), 'Reported lost')
    await user.click(within(dialog, 'Switch off'))
    expect(mocked.switchOffStaffCard).toHaveBeenCalledWith('sf-1', 'Reported lost')
    expect(await screen.findByText('Switched off')).toBeInTheDocument()
    expect(screen.getByText(/Switched off by Swati Office on /)).toBeInTheDocument()
    expect(screen.getByText('Reason: Reported lost')).toBeInTheDocument()
    expect(toast.success).toHaveBeenCalledWith("Ravi's card is switched off.")

    await user.click(screen.getByRole('button', { name: 'Switch on' }))
    expect(await screen.findByText('Working')).toBeInTheDocument()
    expect(toast.success).toHaveBeenCalledWith("Ravi's card works again.")
  }, 20_000)

  it('Issue new card only after confirming', async () => {
    const user = userEvent.setup()
    mocked.reissueStaffCard.mockResolvedValue(ON)
    confirm.answer = false
    renderPanel()
    await user.click(await screen.findByRole('button', { name: 'Issue new card' }))
    expect(confirm.asked).toHaveBeenCalledWith(expect.objectContaining({ title: 'Issue a new card for Ravi?', tone: 'danger' }))
    expect(mocked.reissueStaffCard).not.toHaveBeenCalled()

    confirm.answer = true
    await user.click(screen.getByRole('button', { name: 'Issue new card' }))
    await waitFor(() => expect(mocked.reissueStaffCard).toHaveBeenCalledWith('sf-1'))
    expect(toast.success).toHaveBeenCalledWith(expect.stringContaining('The old card no longer works'))
  })
})

function within(dialog: HTMLElement, name: string) {
  const button = [...dialog.querySelectorAll('button')].find((b) => b.textContent?.trim() === name)
  if (!button) throw new Error(`No ${name} button in the dialog`)
  return button
}
