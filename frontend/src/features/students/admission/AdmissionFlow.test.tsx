import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as documentsApi from '@/api/endpoints/documents'
import * as financeApi from '@/api/endpoints/finance'
import * as pdfApi from '@/api/endpoints/studentPdfs'
import * as studentsApi from '@/api/endpoints/students'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { AdmissionDocumentsStep } from './AdmissionDocumentsStep'
import { AdmissionDonePage } from './AdmissionDonePage'
import { AdmissionFeesStep } from './AdmissionFeesStep'
import { afterProfile, canBillAtAdmission } from './admissionPaths'

/* The admission steps 2 and 3 (owner, 2026-11-06). Written, not run. */

// Who is signed in: the office clerk admits only; the accountant also bills and collects (2026-12-07).
const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/finance', () => ({
  fetchFirstBill: vi.fn(),
  makeFirstBill: vi.fn(),
  recordPayment: vi.fn(),
  grantConcession: vi.fn(),
  fetchStudentPlan: vi.fn(),
  chooseStudentPlan: vi.fn(),
  fetchStudentPayments: vi.fn(),
}))
vi.mock('@/api/endpoints/students', () => ({ fetchStudent: vi.fn() }))
vi.mock('@/api/endpoints/documents', () => ({
  fetchDocumentTypes: vi.fn(),
  fetchStudentDocuments: vi.fn(),
  receiveDocument: vi.fn(),
}))
vi.mock('@/api/endpoints/studentPdfs', () => ({
  downloadAdmissionFormPdf: vi.fn(() => Promise.resolve()),
  downloadDocumentsProof: vi.fn(() => Promise.resolve()),
  downloadAdmissionReceipt: vi.fn(() => Promise.resolve()),
  downloadStudentIdCard: vi.fn(() => Promise.resolve()),
}))

const STUDENT = { id: 'st-21', fullName: 'Nikhil Iyer', admissionNumber: 'ADM-2026-000021', status: 'ACTIVE' }

function Where() {
  return <p data-testid="where">{useLocation().pathname}</p>
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={[path]}>
            <Routes>
              <Route path="/students/admit/:id/documents" element={<AdmissionDocumentsStep />} />
              <Route path="/students/admit/:id/fees" element={<><AdmissionFeesStep /><Where /></>} />
              <Route path="/students/admit/:id/done" element={<><AdmissionDonePage /><Where /></>} />
            </Routes>
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.permissions = ['student:create']
  // Per-charge class fees: no plan to choose, unless a test says so (2026-12-07).
  vi.mocked(financeApi.fetchStudentPlan).mockResolvedValue({ plan: 'MONTHLY', chosen: false, allowed: ['MONTHLY'], yearToPay: null, parts: [], settled: false })
  vi.mocked(studentsApi.fetchStudent).mockResolvedValue(STUDENT as never)
  vi.mocked(documentsApi.fetchDocumentTypes).mockResolvedValue([{ id: 'tc', name: 'Previous school TC', displayOrder: 1 }] as never)
  vi.mocked(documentsApi.fetchStudentDocuments).mockResolvedValue([])
})

describe('Admission steps', () => {
  it('step 2 saves the ticked documents and goes on to Done', async () => {
    vi.mocked(documentsApi.receiveDocument).mockResolvedValue([] as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/documents')

    await user.click(await screen.findByRole('checkbox', { name: 'Previous school TC' }))
    await user.click(screen.getByRole('button', { name: 'Save 1 and continue' }))
    await waitFor(() => expect(documentsApi.receiveDocument).toHaveBeenCalledWith('st-21', 'tc', { original: true }))
    expect(await screen.findByTestId('where')).toHaveTextContent('/students/admit/st-21/done')
  })

  it('step 2 can be skipped', async () => {
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/documents')
    await user.click(await screen.findByRole('button', { name: 'Skip for now' }))
    expect(await screen.findByTestId('where')).toHaveTextContent('/students/admit/st-21/done')
    expect(documentsApi.receiveDocument).not.toHaveBeenCalled()
  })

  it('Done offers the admission form, the ID card, and the document receipt only when one was received', async () => {
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/done')

    expect(await screen.findByRole('heading', { name: 'Nikhil Iyer is admitted' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Download admission form' }))
    expect(pdfApi.downloadAdmissionFormPdf).toHaveBeenCalledWith('st-21')
    expect(screen.getByRole('button', { name: 'Download ID card' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Download document receipt' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Admit another student/ })).toHaveAttribute('href', '/students/new')
  })

  it('Done shows the document receipt once a document was received', async () => {
    vi.mocked(documentsApi.fetchStudentDocuments).mockResolvedValue([{ documentTypeId: 'tc', status: 'RECEIVED' }] as never)
    renderAt('/students/admit/st-21/done')
    expect(await screen.findByRole('button', { name: 'Download document receipt' })).toBeInTheDocument()
  })
})

/* Admission step Fees (owner, 2026-12-07). */
const LINES = [
  { feeHeadId: 'tu', name: 'Tuition', amount: '2500.00', discount: '0.00', net: '2500.00', oneTime: false },
  { feeHeadId: 'ad', name: 'Admission fee', amount: '10000.00', discount: '0.00', net: '10000.00', oneTime: true },
]
const PREVIEW = { billingPeriod: '2026-12', className: 'Grade 3', lines: LINES, totalAmount: '12500.00', discountAmount: '0.00', netAmount: '12500.00', existing: null }
const BILL = { id: 'inv-1', invoiceNumber: 'INV-2026-000041', netAmount: '12500.00', balanceAmount: '12500.00', billingPeriod: '2026-12' }

describe('Admission step Fees', () => {
  it('the office clerk, who cannot bill, goes from Documents straight to Done and sees no Fees step', async () => {
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/documents')
    expect(await screen.findByText('Documents', { selector: 'h1' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Fees/ })).not.toBeInTheDocument()
    await user.click(await screen.findByRole('button', { name: 'Skip for now' }))
    expect(await screen.findByTestId('where')).toHaveTextContent('/students/admit/st-21/done')
  })

  it('the order is profile, Fees, Documents, Done for whoever only collects fees (one admin does both)', async () => {
    auth.permissions = ['student:create', 'fee:collect', 'invoice:read']
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue(PREVIEW as never)
    renderAt('/students/admit/st-21/fees')
    const steps = await screen.findByRole('navigation', { name: 'Admission steps' })
    expect(steps).toHaveTextContent(/Student profile.*Fees.*Documents.*Done/)
    expect(afterProfile('st-21', canBillAtAdmission((p) => auth.permissions.includes(p)))).toBe('/students/admit/st-21/fees')
    expect(afterProfile('st-21', canBillAtAdmission((p) => p === 'student:create'))).toBe('/students/admit/st-21/documents')
  })

  it('shows the class fees with the admission fee once, makes the bill in one click, then collects and gives a receipt', async () => {
    auth.permissions = ['student:create', 'fee:generate', 'fee:collect']
    vi.mocked(financeApi.fetchFirstBill)
      .mockResolvedValueOnce(PREVIEW as never)
      .mockResolvedValue({ ...PREVIEW, existing: BILL } as never)
    vi.mocked(financeApi.makeFirstBill).mockResolvedValue(BILL as never)
    vi.mocked(financeApi.recordPayment).mockResolvedValue({ id: 'pay-1', receiptNumber: 'RCT-2026-000007' } as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/fees')

    expect(await screen.findByText('Admission fee')).toBeInTheDocument()
    expect(screen.getByText('(once)')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Collect admission fee now' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Make the fee bill' }))
    expect(financeApi.makeFirstBill).toHaveBeenCalledWith('st-21')

    expect(await screen.findByText('Collect admission fee now')).toBeInTheDocument()
    expect(screen.getByRole('textbox', { name: 'Amount' })).toHaveValue('12500.00')
    await user.click(screen.getByRole('button', { name: /^Collect / }))
    await waitFor(() => expect(financeApi.recordPayment).toHaveBeenCalledWith(
      { studentId: 'st-21', amount: '12500.00', method: 'CASH', allocations: [] }))
    expect(await screen.findByText(/Receipt RCT-2026-000007/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Print receipt' })).toHaveAttribute('href', '/print/receipt/pay-1')

    await user.click(screen.getByRole('button', { name: 'Continue' }))
    expect(await screen.findByRole('heading', { name: 'Documents' })).toBeInTheDocument()
  })

  // Owner, 2026-12-11: "make it easy input". The method is one tap; a cheque asks for its number; the receipt opens.
  it('a cheque in one tap asks for its number, and the receipt opens straight after', async () => {
    auth.permissions = ['student:create', 'fee:collect']
    const tab = { opener: {}, closed: false, location: { href: '' }, close: vi.fn() }
    const open = vi.spyOn(window, 'open').mockReturnValue(tab as never)
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue({ ...PREVIEW, existing: BILL } as never)
    vi.mocked(financeApi.recordPayment).mockResolvedValue({ id: 'pay-2', receiptNumber: 'RCT-2026-000008' } as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText('Collect admission fee now')).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: 'Cheque' }))
    expect(screen.getByRole('button', { name: /^Collect / })).toBeDisabled()
    await user.type(screen.getByRole('textbox', { name: 'Reference' }), 'CHQ 004512')
    await user.click(screen.getByRole('button', { name: /^Collect / }))
    await waitFor(() => expect(vi.mocked(financeApi.recordPayment).mock.calls[0]![0]).toMatchObject(
      { studentId: 'st-21', method: 'CHEQUE', referenceNumber: 'CHQ 004512' }))
    await waitFor(() => expect(tab.location.href).toBe('/print/receipt/pay-2'))
    open.mockRestore()
  })

  it('with Collect fees alone the bill can be made and collected (owner, 2026-12-07)', async () => {
    auth.permissions = ['student:create', 'fee:collect']
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue(PREVIEW as never)
    vi.mocked(financeApi.makeFirstBill).mockResolvedValue(BILL as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/fees')
    await user.click(await screen.findByRole('button', { name: 'Make the fee bill' }))
    expect(financeApi.makeFirstBill).toHaveBeenCalledWith('st-21')
  })

  it('a mid-year joiner on yearly class fees sees which months are billed (2026-12-07)', async () => {
    auth.permissions = ['student:create', 'fee:generate']
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue({ ...PREVIEW, planNote: 'Billed from December: 2 of 10 months' } as never)
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText('Billed from December: 2 of 10 months')).toBeInTheDocument()
  })

  it('without fee:collect the bill is made but nothing is collected here', async () => {
    auth.permissions = ['student:create', 'fee:generate']
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue({ ...PREVIEW, existing: BILL } as never)
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText(/The fee bill is made/)).toBeInTheDocument()
    expect(screen.queryByText('Collect admission fee now')).not.toBeInTheDocument()
  })

  it('Skip for now leaves the bill to the monthly run', async () => {
    auth.permissions = ['student:create', 'fee:generate']
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue(PREVIEW as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/fees')
    await user.click(await screen.findByRole('button', { name: 'Skip for now' }))
    expect(await screen.findByRole('heading', { name: 'Documents' })).toBeInTheDocument()
    expect(financeApi.makeFirstBill).not.toHaveBeenCalled()
  })

  it('a discount can be added before the bill by whoever may give one', async () => {
    auth.permissions = ['student:create', 'fee:generate', 'fee:waive']
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue(PREVIEW as never)
    vi.mocked(financeApi.grantConcession).mockResolvedValue({} as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/fees')
    await user.click(await screen.findByRole('button', { name: 'Add a discount first' }))
    await user.selectOptions(screen.getByRole('combobox', { name: 'On' }), 'ad')
    await user.type(screen.getByRole('textbox', { name: 'Percentage' }), '10')
    await user.type(screen.getByRole('textbox', { name: 'Reason' }), 'Sibling')
    await user.click(screen.getByRole('button', { name: 'Add discount' }))
    await waitFor(() => expect(financeApi.grantConcession).toHaveBeenCalledWith(expect.objectContaining(
      { studentId: 'st-21', feeHeadId: 'ad', concessionType: 'PERCENTAGE', value: '10', reason: 'Sibling' })))
  })
})

describe('Admission: Student profile step link (owner, 2026-12-11)', () => {
  it('from Fees, Student profile opens the admission form for whoever may change the student', async () => {
    auth.permissions = ['student:create', 'student:update', 'fee:collect']
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue(PREVIEW as never)
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByRole('link', { name: /Student profile/ })).toHaveAttribute('href', '/students/admit/st-21/profile')
  })

  it('without student:update it still goes to the student page', async () => {
    auth.permissions = ['student:create', 'fee:collect']
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue(PREVIEW as never)
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByRole('link', { name: /Student profile/ })).toHaveAttribute('href', '/students/st-21')
  })
})

// Owner, 2026-12-11: "in documents should include fee receipt".
describe('Admission: fee receipts with the other papers', () => {
  it('the Documents step lists the fee receipts; Done has a Print fee receipt button beside the other papers', async () => {
    auth.permissions = ['student:create', 'invoice:read']
    vi.mocked(financeApi.fetchStudentPayments).mockResolvedValue([
      { id: 'pay-5', receiptNumber: 'RCT-2026-000005', amount: '5000.00', paymentDate: '2026-12-11' },
    ] as never)
    const first = renderAt('/students/admit/st-21/documents')
    expect(await screen.findByRole('link', { name: 'Print receipt RCT-2026-000005' })).toHaveAttribute('href', '/print/receipt/pay-5')
    first.unmount()
    // Done: the fee receipt is one more paper button, not a box of its own (owner, 2026-12-11).
    renderAt('/students/admit/st-21/done')
    expect(await screen.findByRole('link', { name: 'Print fee receipt' })).toHaveAttribute('href', '/print/receipt/pay-5')
    expect(screen.queryByRole('heading', { name: 'Receipts' })).not.toBeInTheDocument()
  })

  it('without invoice:read no receipts are shown', async () => {
    auth.permissions = ['student:create']
    renderAt('/students/admit/st-21/documents')
    expect(await screen.findByRole('heading', { name: 'Documents' })).toBeInTheDocument()
    expect(financeApi.fetchStudentPayments).not.toHaveBeenCalled()
  })
})

describe('Done: every paper for the family (owner, 2026-12-07)', () => {
  // Owner, 2026-12-11: no admission receipt; the admission form (parent and school copy) and the fee receipt cover it.
  it('no admission receipt; "Download all papers" saves the admission form, the document receipt and the ID card', async () => {
    vi.mocked(documentsApi.fetchStudentDocuments).mockResolvedValue([{ documentTypeId: 'tc', status: 'RECEIVED' }] as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/done')
    expect(await screen.findByRole('button', { name: 'Download admission form' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Download admission receipt' })).not.toBeInTheDocument()

    await waitFor(() => expect(screen.getByRole('button', { name: 'Download document receipt' })).toBeInTheDocument())
    await user.click(screen.getByRole('button', { name: 'Download all papers' }))
    await waitFor(() => expect(pdfApi.downloadStudentIdCard).toHaveBeenCalledWith('st-21'))
    expect(pdfApi.downloadAdmissionFormPdf).toHaveBeenCalledWith('st-21')
    expect(pdfApi.downloadAdmissionReceipt).not.toHaveBeenCalled()
    expect(pdfApi.downloadDocumentsProof).toHaveBeenCalledWith('st-21')
    expect(await screen.findByText('3 papers are in your downloads.')).toBeInTheDocument()
  })

  it('without a document received, "Download all papers" saves the admission form and the ID card only', async () => {
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/done')
    await user.click(await screen.findByRole('button', { name: 'Download all papers' }))
    await waitFor(() => expect(pdfApi.downloadStudentIdCard).toHaveBeenCalled())
    expect(pdfApi.downloadDocumentsProof).not.toHaveBeenCalled()
  })
})

/* How the family pays (owner, 2026-12-07, steps 6 and 7). */
describe('Admission: the payment plan', () => {
  const YEARLY_VIEW = { plan: 'MONTHLY' as const, chosen: false, allowed: ['MONTHLY', 'TWO_TERMS', 'YEARLY'] as ('MONTHLY' | 'TWO_TERMS' | 'YEARLY')[],
    yearToPay: '41500.07', parts: [], settled: false }

  beforeEach(() => {
    auth.permissions = ['student:create', 'fee:collect']
    vi.mocked(financeApi.fetchFirstBill).mockResolvedValue(PREVIEW as never)
  })

  it('per-charge class fees: no plan to choose', async () => {
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText('Admission fee')).toBeInTheDocument()
    expect(screen.queryByRole('radiogroup', { name: 'Payment plan' })).not.toBeInTheDocument()
  })

  // The real server leaves the empty field out (non_null): the Fees step broke with "reading 'split'" (owner, 2026-12-11).
  it('per-charge class fees, with "year to pay" left out as the server sends it: the step opens, no plan to choose', async () => {
    vi.mocked(financeApi.fetchStudentPlan).mockResolvedValue({ plan: 'MONTHLY', chosen: false, allowed: ['MONTHLY'], parts: [], settled: false } as never)
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText('Admission fee')).toBeInTheDocument()
    await waitFor(() => expect(financeApi.fetchStudentPlan).toHaveBeenCalled())
    expect(screen.queryByText('This screen ran into a problem')).not.toBeInTheDocument()
    expect(screen.queryByRole('radiogroup', { name: 'Payment plan' })).not.toBeInTheDocument()
  })

  it('yearly class fees: the school default is marked, and another school plan is saved in one tap', async () => {
    vi.mocked(financeApi.fetchStudentPlan).mockResolvedValue(YEARLY_VIEW as never)
    vi.mocked(financeApi.chooseStudentPlan).mockResolvedValue({ ...YEARLY_VIEW, plan: 'TWO_TERMS', chosen: true } as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText('The year to pay is ₹41,500.07.')).toBeInTheDocument()
    expect(screen.getByText('(school default)')).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: 'Two terms' }))
    await user.click(screen.getByRole('button', { name: 'Use Two terms' }))
    await waitFor(() => expect(financeApi.chooseStudentPlan).toHaveBeenCalledWith('st-21', 'TWO_TERMS', undefined))
  })

  it('an own plan: split equally puts the leftover paise in the last part, and saving sends the parts', async () => {
    vi.mocked(financeApi.fetchStudentPlan).mockResolvedValue(YEARLY_VIEW as never)
    vi.mocked(financeApi.chooseStudentPlan).mockResolvedValue({ ...YEARLY_VIEW, plan: 'OWN', chosen: true } as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/fees')
    await user.click(await screen.findByRole('radio', { name: /Own plan/ }))
    const save = screen.getByRole('button', { name: 'Use Own plan' })
    expect(save).toBeDisabled()
    expect(screen.getByText(/₹41,500.07 still to add/)).toBeInTheDocument()
    expect(screen.getByText(/The parts must add up to/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Split equally' }))
    expect(screen.getByRole('textbox', { name: 'Part 1 amount' })).toHaveValue('20750.03')
    expect(screen.getByRole('textbox', { name: 'Part 2 amount' })).toHaveValue('20750.04')
    expect(screen.getByText(/✓ Adds up/)).toBeInTheDocument()
    await user.type(screen.getByLabelText('Part 1 due on'), '2026-12-10')
    await user.type(screen.getByLabelText('Part 2 due on'), '2027-01-10')
    await user.click(save)
    await waitFor(() => expect(financeApi.chooseStudentPlan).toHaveBeenCalledWith('st-21', 'OWN', [
      { amount: '20750.03', dueDate: '2026-12-10' }, { amount: '20750.04', dueDate: '2027-01-10' },
    ]))
  })

  // Owner, 2026-12-11: "I set ₹25,000, why ₹8,333?" The screen says how the year to pay is made up.
  it('a December joiner sees the whole year, the months left and what is left to pay', async () => {
    vi.mocked(financeApi.fetchStudentPlan).mockResolvedValue({ ...YEARLY_VIEW, yearToPay: '8333.36',
      year: { yearFees: '25000.00', monthsAmount: '8333.36', discount: '0.00', from: '2026-12', to: '2027-03', monthsLeft: 4, monthsInYear: 12 } } as never)
    renderAt('/students/admit/st-21/fees')
    const box = await screen.findByLabelText('How the year to pay is made up')
    expect(box).toHaveTextContent('Fees for the whole year₹25,000.00')
    expect(box).toHaveTextContent(/Joined in .*2026: 4 of 12 months left/)
    expect(box).toHaveTextContent('To pay this year₹8,333.36')
    expect(box).not.toHaveTextContent('Discount')
  })

  // Owner, 2026-12-11: back from Documents, the own plan typed before is shown again.
  it('back on Fees, the saved own plan shows its parts again', async () => {
    vi.mocked(financeApi.fetchStudentPlan).mockResolvedValue({ ...YEARLY_VIEW, plan: 'OWN', chosen: true,
      parts: [{ amount: '5000.00', dueDate: '2026-12-15' }, { amount: '36500.07', dueDate: '2027-01-15' }] } as never)
    renderAt('/students/admit/st-21/fees')
    await waitFor(() => expect(screen.getByDisplayValue('5000.00')).toBeInTheDocument())
    expect(screen.getByDisplayValue('36500.07')).toBeInTheDocument()
    expect(screen.getByDisplayValue('2027-01-15')).toBeInTheDocument()
    expect(screen.getByText(/✓ Adds up/)).toBeInTheDocument()
  })

  // Owner, 2026-12-11: "where is the fee receipt?" The step lists the student's receipts and links to all of them.
  it("lists the student's receipts with Print, and links to all fee receipts", async () => {
    auth.permissions = ['student:create', 'fee:collect', 'invoice:read']
    vi.mocked(financeApi.fetchStudentPayments).mockResolvedValue([
      { id: 'pay-5', receiptNumber: 'RCT-2026-000005', amount: '5000.00', paymentDate: '2026-12-11' },
    ] as never)
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText('RCT-2026-000005')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Print receipt RCT-2026-000005' })).toHaveAttribute('href', '/print/receipt/pay-5')
    expect(screen.getByRole('link', { name: 'All fee receipts' })).toHaveAttribute('href', '/fees/receipts')
  })

  // Owner, 2026-12-11: "I did not choose Monthly but the bill is monthly". A plan ticked but not saved holds the bill.
  it('a plan chosen but not saved holds the bill until it is saved, or the saved one is chosen again', async () => {
    auth.permissions = ['student:create', 'fee:generate']
    vi.mocked(financeApi.fetchStudentPlan).mockResolvedValue(YEARLY_VIEW as never)
    const user = userEvent.setup()
    renderAt('/students/admit/st-21/fees')
    const make = await screen.findByRole('button', { name: 'Make the fee bill' })
    expect(make).toBeEnabled()
    await user.click(screen.getByRole('radio', { name: /Own plan/ }))
    expect(screen.getByRole('button', { name: 'Make the fee bill' })).toBeDisabled()
    expect(screen.getByText(/Save the payment plan first/)).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: /^Monthly/ }))
    expect(screen.getByRole('button', { name: 'Make the fee bill' })).toBeEnabled()
    expect(financeApi.makeFirstBill).not.toHaveBeenCalled()
  })

  // Owner, 2026-12-11: one feature in two places. The step says the plans come from Fee setup and links there.
  it('says the plans come from Fee setup, with a link for whoever may change them', async () => {
    vi.mocked(financeApi.fetchStudentPlan).mockResolvedValue(YEARLY_VIEW as never)
    auth.permissions = ['student:create', 'fee:collect', 'fee:manage']
    const first = renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText(/The plans your school offers, set in Fee setup/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Change in Fee setup' })).toHaveAttribute('href', '/fees/setup?tab=plans')
    first.unmount()
    auth.permissions = ['student:create', 'fee:collect']
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText(/The plans your school offers/)).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Change in Fee setup' })).not.toBeInTheDocument()
  })

  it('once a bill is made the plan is settled and no longer shown', async () => {
    vi.mocked(financeApi.fetchStudentPlan).mockResolvedValue({ ...YEARLY_VIEW, settled: true } as never)
    renderAt('/students/admit/st-21/fees')
    expect(await screen.findByText('Admission fee')).toBeInTheDocument()
    expect(screen.queryByRole('radiogroup', { name: 'Payment plan' })).not.toBeInTheDocument()
  })
})
