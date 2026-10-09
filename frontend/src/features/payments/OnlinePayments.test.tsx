import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/onlinePayments'
import type { OnlinePaymentEntry, OnlinePaymentSettings, PageResponse, PayPage as PayPageData } from '@/api/types'
import { OnlinePaymentsPage } from './OnlinePaymentsPage'
import { PayPage, SimulatedCheckoutPage } from './PayPage'

vi.mock('@/api/endpoints/onlinePayments', () => ({
  fetchPayPage: vi.fn(),
  startPayment: vi.fn(),
  fetchSimulatedAmount: vi.fn(),
  paySimulated: vi.fn(),
  fetchOnlinePaymentSettings: vi.fn(),
  updateOnlinePaymentSettings: vi.fn(),
  checkOnlinePaymentKeys: vi.fn(),
  fetchOnlinePayments: vi.fn(),
  markRefunded: vi.fn(),
}))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }))

const PAGE: PayPageData = {
  state: 'PAYABLE', schoolName: 'Green Valley School', studentName: 'Asha R.', billingPeriod: '2026-10',
  invoiceNumber: 'INV-2026-000001', amountDue: '5000.00', receiptNumber: null, paidAmount: null, testMode: true,
}

function renderAt(path: string, node: ReactNode, route = '/pay/:token') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path={route} element={node} />
          <Route path="/pay/:token" element={<p>Back on the pay page</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const assign = vi.fn()
beforeEach(() => {
  vi.resetAllMocks()
  vi.stubGlobal('location', { ...window.location, assign })
})
afterEach(() => vi.unstubAllGlobals())

describe('The pay page', () => {
  it('shows the balance now and sends the parent to the gateway to pay it by UPI', async () => {
    vi.mocked(api.fetchPayPage).mockResolvedValue(PAGE)
    vi.mocked(api.startPayment).mockResolvedValue({ redirectUrl: 'https://rzp.io/i/abc' })
    const user = userEvent.setup()
    renderAt('/pay/tok123tok123tok123', <PayPage />)

    expect(await screen.findByText('Green Valley School')).toBeInTheDocument()
    expect(screen.getByText('Asha R.')).toBeInTheDocument()
    expect(screen.getByText('Test mode — no real money')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Pay ₹5,000.00 by UPI/ }))
    expect(api.startPayment).toHaveBeenCalledWith('tok123tok123tok123')
    expect(assign).toHaveBeenCalledWith('https://rzp.io/i/abc')
  })

  it('back from the gateway, asks the server rather than trusting the address, and offers no second payment', async () => {
    vi.mocked(api.fetchPayPage).mockResolvedValue(PAGE)
    renderAt('/pay/tok123tok123tok123?razorpay_payment_id=pay_x&razorpay_payment_link_status=paid', <PayPage />)

    expect(await screen.findByText('Confirming your payment…')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Pay/ })).not.toBeInTheDocument()
  })

  it('says paid, with the receipt number, once the server has recorded it', async () => {
    vi.mocked(api.fetchPayPage).mockResolvedValue({ ...PAGE, state: 'PAID', receiptNumber: 'RCP-2026-000042', paidAmount: '5000.00' })
    renderAt('/pay/tok123tok123tok123?returned=1', <PayPage />)
    expect(await screen.findByRole('status')).toHaveTextContent('₹5,000.00 received. Receipt RCP-2026-000042.')
  })

  it('says a payment that could not be matched will be refunded', async () => {
    vi.mocked(api.fetchPayPage).mockResolvedValue({ ...PAGE, state: 'REFUND_DUE' })
    renderAt('/pay/tok123tok123tok123', <PayPage />)
    expect(await screen.findByRole('status')).toHaveTextContent('the school will refund it')
    expect(screen.queryByRole('button', { name: /Pay/ })).not.toBeInTheDocument()
  })

  it('says a link that does not work is not valid', async () => {
    vi.mocked(api.fetchPayPage).mockRejectedValue(new Error('404'))
    renderAt('/pay/nope', <PayPage />)
    expect(await screen.findByText('This payment link is not valid')).toBeInTheDocument()
  })
})

describe('The simulated checkout', () => {
  it('pays the amount the link asks, then goes back to the pay page', async () => {
    vi.mocked(api.fetchSimulatedAmount).mockResolvedValue({ amount: '1234.56' })
    vi.mocked(api.paySimulated).mockResolvedValue({ outcome: 'RECORDED' })
    const user = userEvent.setup()
    renderAt('/pay/tok/simulated/plink_sim_1', <SimulatedCheckoutPage />, '/pay/:token/simulated/:linkId')

    expect(await screen.findByText('₹1,234.56')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Approve in UPI app (simulated)' }))
    expect(api.paySimulated).toHaveBeenCalledWith('tok', 'plink_sim_1')
    expect(await screen.findByText('Back on the pay page')).toBeInTheDocument()
  })
})

describe("The school's online payments", () => {
  const SETTINGS: OnlinePaymentSettings = {
    available: true, gateway: 'simulated', enabled: true, liveAllowed: false, keyId: 'rzp_test_Abc123',
    keySecretSet: true, keySecretEnding: '9999', webhookSecretSet: true,
    webhookUrl: 'http://localhost:8080/api/v1/public/payments/razorpay/webhook/s1', ready: true, liveKey: false,
  }
  const entry = (over: Partial<OnlinePaymentEntry>): OnlinePaymentEntry => ({
    id: 'o1', paidAt: '2026-10-07T05:00:00Z', studentName: 'Asha Rao', invoiceNumber: 'INV-2026-000001',
    amount: '5000.00', gatewayPaymentId: 'pay_1', status: 'RECORDED', reason: null, receiptNumber: 'RCP-2026-000042',
    confirmedBy: 'WEBHOOK', refundNote: null, refundedAt: null, ...over,
  })
  const page = (rows: OnlinePaymentEntry[]): PageResponse<OnlinePaymentEntry> =>
    ({ content: rows, page: 0, size: 25, totalElements: rows.length, totalPages: 1, first: true, last: true })

  function renderPage() {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(<QueryClientProvider client={client}><MemoryRouter><OnlinePaymentsPage /></MemoryRouter></QueryClientProvider>)
  }

  it('never shows a stored secret, and saves only what was typed', async () => {
    vi.mocked(api.fetchOnlinePaymentSettings).mockResolvedValue(SETTINGS)
    vi.mocked(api.fetchOnlinePayments).mockResolvedValue(page([]))
    vi.mocked(api.updateOnlinePaymentSettings).mockResolvedValue(SETTINGS)
    const user = userEvent.setup()
    renderPage()

    const secret = await screen.findByLabelText('Key secret')
    expect(secret).toHaveValue('')
    expect(secret).toHaveAttribute('placeholder', 'Set, ending 9999')
    expect(screen.getByText(SETTINGS.webhookUrl)).toBeInTheDocument()
    await user.type(screen.getByLabelText('Webhook secret'), 'new-webhook-secret')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(api.updateOnlinePaymentSettings).toHaveBeenCalledWith({
      enabled: true, liveAllowed: false, keyId: 'rzp_test_Abc123', keySecret: null, webhookSecret: 'new-webhook-secret',
    })
  })

  it('lists payments with their receipt, and marks a Refund due refunded with how', async () => {
    vi.mocked(api.fetchOnlinePaymentSettings).mockResolvedValue(SETTINGS)
    vi.mocked(api.fetchOnlinePayments).mockResolvedValue(page([
      entry({}),
      entry({ id: 'o2', gatewayPaymentId: 'pay_2', status: 'REFUND_DUE', receiptNumber: null,
        reason: 'The invoice was already paid, or closed, when this payment arrived' }),
    ]))
    vi.mocked(api.markRefunded).mockResolvedValue(entry({ id: 'o2', status: 'REFUNDED' }))
    const user = userEvent.setup()
    renderPage()

    const recorded = (await screen.findAllByRole('row')).find((r) => r.textContent?.includes('pay_1'))!
    expect(recorded).toHaveTextContent('RCP-2026-000042')
    expect(within(recorded).queryByRole('button', { name: /Mark refunded/ })).not.toBeInTheDocument()
    const due = screen.getAllByRole('row').find((r) => r.textContent?.includes('pay_2'))!
    expect(due).toHaveTextContent('Refund due')
    expect(due).toHaveTextContent('already paid')

    await user.click(within(due).getByRole('button', { name: 'Mark refunded: pay_2' }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText('How it was refunded'), 'Refunded in Razorpay, rfnd_1')
    await user.click(within(dialog).getByRole('button', { name: 'Mark refunded' }))
    expect(api.markRefunded).toHaveBeenCalledWith('o2', 'Refunded in Razorpay, rfnd_1')
  })
})
