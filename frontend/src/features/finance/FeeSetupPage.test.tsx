import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as financeApi from '@/api/endpoints/finance'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as studentsApi from '@/api/endpoints/students'
import type { FeeHeadResponse, FeeSettings, FeeStructureResponse, StudentSummary } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { FeeSetupPage } from './FeeSetupPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { roles: [], permissions: auth.permissions },
    can: (permission: string) => auth.permissions.includes(permission),
    hasRole: () => false,
  }),
}))
vi.mock('@/api/endpoints/finance', () => ({
  fetchFeeHeads: vi.fn(),
  createFeeHead: vi.fn(),
  updateFeeHead: vi.fn(),
  deleteFeeHead: vi.fn(),
  fetchFeeStructures: vi.fn(),
  createFeeStructure: vi.fn(),
  updateFeeStructure: vi.fn(),
  deactivateFeeStructure: vi.fn(),
  fetchConcessions: vi.fn(),
  grantConcession: vi.fn(),
  revokeConcession: vi.fn(),
  fetchFeeSettings: vi.fn(),
  updateFeeSettings: vi.fn(),
  fetchFirstMonthCheck: vi.fn(),
  fetchLastYearFees: vi.fn(),
  copyLastYearFees: vi.fn(),
  fetchAllConcessions: vi.fn(),
  fetchOptionalCounts: vi.fn(),
  fetchOptionalTakers: vi.fn(),
  addOptionalTakers: vi.fn(),
  removeOptionalTaker: vi.fn(),
  fetchPlanSettings: vi.fn(),
  updatePlanSettings: vi.fn(),
}))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn() }))

const finance = vi.mocked(financeApi)

const TUITION: FeeHeadResponse = {
  id: 'h-1', name: 'Tuition fee', code: 'TUITION', headType: 'RECURRING',
  defaultAmount: '2500.00', refundable: false, displayOrder: 0,
}

const CLASS_5: FeeStructureResponse = {
  id: 'st-1', name: 'Class 5 fees', classId: 'c-5', className: 'Class 5', campusId: null, campusName: null,
  active: true, monthlyTotal: '2500.00',
  items: [{ id: 'i-1', feeHeadId: 'h-1', feeHeadName: 'Tuition fee', feeHeadCode: 'TUITION',
    amount: '2500.00', frequency: 'MONTHLY', dueDayOfMonth: 10 }],
}

function renderPage(path = '/fees/setup') {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={[path]}>
            <FeeSetupPage />
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('FeeSetupPage', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([
      { id: 'c-5', name: 'Class 5', numericLevel: 5, displayOrder: 5, campusId: null, campusName: null, sections: [], totalStudents: 0 },
    ])
    vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([])
    finance.fetchFirstMonthCheck.mockResolvedValue({ firstMonth: '2026-04', hasYearlyItems: false, firstMonthBilled: true, firstMonthPassed: true })
    finance.fetchOptionalCounts.mockResolvedValue({})
    finance.fetchPlanSettings.mockResolvedValue({ allowed: ['MONTHLY'], defaultPlan: 'MONTHLY', billingMonths: 12 })
    finance.fetchLastYearFees.mockResolvedValue({ sessionName: null, lists: 0, copyable: 0 })
    finance.fetchAllConcessions.mockResolvedValue({ rows: [], totalGiven: '0.00', needCheck: 0 })
  })

  it('sends a new school to fee heads first, because class fees are built from them', async () => {
    auth.permissions = ['invoice:read', 'fee:manage']
    finance.fetchFeeHeads.mockResolvedValue([])
    finance.fetchFeeStructures.mockResolvedValue([])

    renderPage()

    // Since 2026-12-07 the page opens on Fee heads itself while there are none (step 1 of the guide).
    expect(await screen.findByText('No fee heads yet', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Fee heads' })).toHaveAttribute('aria-selected', 'true')

    // Class fees still points back to fee heads.
    await userEvent.click(screen.getByRole('tab', { name: 'Class fees' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Add fee heads' }, { timeout: 5000 }))
    expect(await screen.findByText('No fee heads yet', {}, { timeout: 5000 })).toBeInTheDocument()
  })

  it('shows each class fee in rupees with Indian grouping', async () => {
    auth.permissions = ['invoice:read']
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([{ ...CLASS_5, monthlyTotal: '125000.00' }])

    renderPage()

    expect(await screen.findByText(/₹1,25,000.00 a month/)).toBeInTheDocument()
    // Read-only without fee:manage.
    expect(screen.queryByRole('button', { name: /Edit Class 5 fees/ })).not.toBeInTheDocument()
  })

  // The typing tests get 20 s, not 5: user-event sends several events per key and role queries
  // are slow in jsdom (about 2.3 s for this form on a quiet machine, one render per key), so a
  // busy machine running the whole suite can pass 5 s.
  it('pre-fills the amount from the fee head and saves the structure', async () => {
    auth.permissions = ['invoice:read', 'fee:manage']
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([])
    finance.createFeeStructure.mockResolvedValue(CLASS_5)

    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Set class fees' }))
    await userEvent.selectOptions(await screen.findByRole('combobox', { name: /^Class/ }), 'c-5')
    await userEvent.type(screen.getByRole('textbox', { name: /^Name/ }), 'Class 5 fees')
    await userEvent.selectOptions(screen.getByLabelText('Fee head'), 'h-1')
    expect(screen.getByRole('textbox', { name: /^Amount/ })).toHaveValue('2500.00')

    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(finance.createFeeStructure).toHaveBeenCalled())
    expect(finance.createFeeStructure.mock.calls[0]![0]).toEqual({
      name: 'Class 5 fees',
      classId: 'c-5',
      campusId: undefined,
      // Per charge unless ticked (2026-12-07).
      amountsYearly: false,
      items: [{ feeHeadId: 'h-1', amount: '2500.00', frequency: 'MONTHLY', dueDayOfMonth: 10 }],
    })
  }, 20_000)

  it('refuses a malformed amount before sending anything', async () => {
    auth.permissions = ['invoice:read', 'fee:manage']
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([])

    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Set class fees' }))
    await userEvent.selectOptions(await screen.findByRole('combobox', { name: /^Class/ }), 'c-5')
    await userEvent.type(screen.getByRole('textbox', { name: /^Name/ }), 'Class 5 fees')
    await userEvent.selectOptions(screen.getByLabelText('Fee head'), 'h-1')
    const amount = screen.getByRole('textbox', { name: /^Amount/ })
    await userEvent.clear(amount)
    await userEvent.type(amount, '25,00')
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText(/Enter every amount as a number/, {}, { timeout: 5000 })).toBeInTheDocument()
    expect(finance.createFeeStructure).not.toHaveBeenCalled()
  }, 20_000)

  it('grants a concession that also exempts the student from the late fee', async () => {
    auth.permissions = ['invoice:read', 'fee:waive']
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([])
    finance.fetchConcessions.mockResolvedValue([])
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue({
      content: [{ id: 's-1', fullName: 'Asha Rao', admissionNumber: 'ADM-0007' } as StudentSummary],
      page: 0, size: 8, totalElements: 1, totalPages: 1, first: true, last: true,
    })
    finance.grantConcession.mockResolvedValue({
      id: 'k-1', studentId: 's-1', studentName: 'Asha Rao', feeHeadId: null, feeHeadName: null,
      concessionType: 'FIXED', value: '0.00', reason: 'Single parent', validFrom: '2026-04-01', validTo: null,
      exemptLateFee: true,
    })

    renderPage()
    await userEvent.click(await screen.findByRole('tab', { name: 'Discounts' }))
    await userEvent.type(screen.getByRole('textbox', { name: /Find a student/ }), 'Asha')
    await userEvent.click(await screen.findByRole('button', { name: /Asha Rao/ }, { timeout: 5000 }))
    await userEvent.click(screen.getByRole('button', { name: 'Add concession' }))
    await userEvent.selectOptions(screen.getByLabelText('Kind'), 'FIXED')
    await userEvent.type(screen.getByRole('textbox', { name: /^Amount/ }), '0')
    await userEvent.type(screen.getByRole('textbox', { name: /^Reason/ }), 'Single parent')
    await userEvent.click(screen.getByRole('checkbox', { name: /Also exempt from late fee/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Save concession' }))

    await waitFor(() => expect(finance.grantConcession).toHaveBeenCalled())
    expect(finance.grantConcession.mock.calls[0]![0]).toEqual(
      expect.objectContaining({ studentId: 's-1', concessionType: 'FIXED', value: '0', exemptLateFee: true }),
    )
  }, 20_000)

  it('saves a per-day late fee with a cap and shows it in words first', async () => {
    auth.permissions = ['invoice:read', 'fee:manage']
    finance.fetchFeeHeads.mockResolvedValue([])
    finance.fetchFeeStructures.mockResolvedValue([])
    const none: FeeSettings = { lateFeeMode: 'NONE', lateFeeAmount: '0.00', lateFeeGraceDays: 0 }
    finance.fetchFeeSettings.mockResolvedValue(none)
    finance.updateFeeSettings.mockResolvedValue({ ...none, lateFeeMode: 'PER_DAY', lateFeeAmount: '10.00' })

    renderPage()
    await userEvent.click(await screen.findByRole('tab', { name: 'Late fee and bank' }))
    await userEvent.selectOptions(await screen.findByLabelText('How it works'), 'PER_DAY')
    await userEvent.type(screen.getByRole('textbox', { name: /^Amount per day/ }), '10')
    const grace = screen.getByRole('textbox', { name: /^Grace days/ })
    await userEvent.clear(grace)
    await userEvent.type(grace, '5')
    await userEvent.type(screen.getByRole('textbox', { name: /^Maximum per fee bill/ }), '500')
    await userEvent.type(screen.getByRole('textbox', { name: /^IFSC/ }), 'sbin0001234')

    expect(screen.getByText(
      'A late fee of ₹10.00 a day is added for each day after the first 5 days past the due date, up to ₹500.00 in all.',
    )).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Save fee settings' }))

    await waitFor(() => expect(finance.updateFeeSettings).toHaveBeenCalled())
    expect(finance.updateFeeSettings.mock.calls[0]![0]).toEqual(expect.objectContaining({
      lateFeeMode: 'PER_DAY', lateFeeAmount: '10', lateFeeGraceDays: 5, lateFeeMax: '500', bankIfsc: 'SBIN0001234',
    }))
  }, 20_000)
})

/* The guide and the ready fee heads (owner, 2026-12-07). */
describe('Fee setup guide', () => {
  const NO_LATE_FEE = { lateFeeMode: 'NONE', lateFeeAmount: '0.00', lateFeeGraceDays: 0 } as FeeSettings

  beforeEach(() => {
    vi.resetAllMocks()
    auth.permissions = ['invoice:read', 'fee:manage', 'fee:waive', 'academics:read']
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([
      { id: 'c-5', name: 'Class 5', numericLevel: 5, displayOrder: 5, campusId: null, campusName: null, sections: [], totalStudents: 0 },
      { id: 'c-6', name: 'Class 6', numericLevel: 6, displayOrder: 6, campusId: null, campusName: null, sections: [], totalStudents: 0 },
    ])
    vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([])
    finance.fetchFeeSettings.mockResolvedValue(NO_LATE_FEE)
    finance.fetchFirstMonthCheck.mockResolvedValue({ firstMonth: '2026-04', hasYearlyItems: false, firstMonthBilled: true, firstMonthPassed: true })
    finance.fetchOptionalCounts.mockResolvedValue({})
    finance.fetchPlanSettings.mockResolvedValue({ allowed: ['MONTHLY'], defaultPlan: 'MONTHLY', billingMonths: 12 })
    finance.fetchLastYearFees.mockResolvedValue({ sessionName: null, lists: 0, copyable: 0 })
    finance.fetchAllConcessions.mockResolvedValue({ rows: [], totalGiven: '0.00', needCheck: 0 })
  })

  it('shows the four steps in order with what is done: fee heads, class fees per class, discounts, late fee', async () => {
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    renderPage()
    // Since 2026-12-07 the steps are the tabs: one row (owner: "make it one line").
    const steps = await screen.findByRole('tablist', { name: 'Fee setup sections' })
    await waitFor(() => expect(steps).toHaveTextContent('1. Fee heads1 fee heads'))
    expect(steps).toHaveTextContent('2. Class fees1 of 2 classes')
    expect(steps).toHaveTextContent('3. Payment plansOptional, for yearly fees')
    expect(steps).toHaveTextContent('4. DiscountsOptional, per student')
    expect(steps).toHaveTextContent('5. Late fee and bankNo late fee (optional)')
    expect(screen.getAllByRole('tab').map((t) => t.getAttribute('aria-label'))).toEqual(['Fee heads', 'Class fees', 'Payment plans', 'Discounts', 'Late fee and bank'])
    expect(screen.getAllByRole('tablist')).toHaveLength(1)
  })

  it('a step opens its tab', async () => {
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Late fee and bank' }))
    expect(screen.getByRole('tab', { name: 'Late fee and bank' })).toHaveAttribute('aria-selected', 'true')
  })

  it('offers the ready fee heads the school has not got, Service charge among them, one tap each', async () => {
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([])
    finance.createFeeHead.mockResolvedValue({} as never)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Fee heads' }))
    expect(await screen.findByText('Add in one tap:')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Tuition fee' })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Service charge' }))
    await waitFor(() => expect(finance.createFeeHead).toHaveBeenCalledWith(
      { name: 'Service charge', code: 'SERVICE', headType: 'RECURRING', refundable: false, displayOrder: 0 }))
  })

  it('warns when the first month was not billed, so the once-a-year fees were never charged', async () => {
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    finance.fetchFirstMonthCheck.mockResolvedValue({ firstMonth: '2026-04', hasYearlyItems: true, firstMonthBilled: false, firstMonthPassed: true })
    renderPage()
    expect(await screen.findByText('Once-a-year fees were not billed')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Fee bills' })).toHaveAttribute('href', '/fees/invoices')
  })

  it('no warning once the first month was billed', async () => {
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    finance.fetchFirstMonthCheck.mockResolvedValue({ firstMonth: '2026-04', hasYearlyItems: true, firstMonthBilled: true, firstMonthPassed: true })
    renderPage()
    await screen.findByRole('tablist', { name: 'Fee setup sections' })
    expect(screen.queryByText('Once-a-year fees were not billed')).not.toBeInTheDocument()
  })
})

/* Copy class fees (owner, 2026-12-07). */
describe('Class fees: copy', () => {
  const CLASSES = [5, 6, 7].map((n) => ({ id: `c-${n}`, name: `Class ${n}`, numericLevel: n, displayOrder: n, campusId: null, campusName: null, sections: [], totalStudents: 0 }))

  beforeEach(() => {
    vi.resetAllMocks()
    auth.permissions = ['invoice:read', 'fee:manage', 'academics:read']
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue(CLASSES)
    vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([])
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeSettings.mockResolvedValue({ lateFeeMode: 'NONE', lateFeeAmount: '0.00', lateFeeGraceDays: 0 } as FeeSettings)
    finance.fetchFirstMonthCheck.mockResolvedValue({ firstMonth: '2026-04', hasYearlyItems: false, firstMonthBilled: true, firstMonthPassed: true })
    finance.fetchOptionalCounts.mockResolvedValue({})
    finance.fetchPlanSettings.mockResolvedValue({ allowed: ['MONTHLY'], defaultPlan: 'MONTHLY', billingMonths: 12 })
    finance.fetchLastYearFees.mockResolvedValue({ sessionName: null, lists: 0, copyable: 0 })
    finance.fetchAllConcessions.mockResolvedValue({ rows: [], totalGiven: '0.00', needCheck: 0 })
  })

  it("copies one class's fees to the ticked classes, item by item; a class with fees cannot be ticked", async () => {
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5, { ...CLASS_5, id: 'st-6', classId: 'c-6', className: 'Class 6', name: 'Class 6 fees' }])
    finance.createFeeStructure.mockResolvedValue({} as never)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: "Copy Class 5's fees to other classes" }))
    expect(screen.getByRole('checkbox', { name: /Class 6/ })).toBeDisabled()
    await user.click(screen.getByRole('checkbox', { name: 'Class 7' }))
    await user.click(screen.getByRole('button', { name: 'Copy to 1 class' }))
    await waitFor(() => expect(finance.createFeeStructure).toHaveBeenCalledWith({
      // A per-charge list stays per charge when copied (2026-12-07).
      name: 'Class 7 fees', classId: 'c-7', campusId: undefined, amountsYearly: false,
      items: [{ feeHeadId: 'h-1', amount: '2500.00', frequency: 'MONTHLY', dueDayOfMonth: 10 }],
    }))
    expect(finance.createFeeStructure).toHaveBeenCalledTimes(1)
    expect(await screen.findByText("Class 5's fees copied to 1 class.")).toBeInTheDocument()
  })

  it("offers last year's fees for the classes without fees this year, in one tap", async () => {
    finance.fetchFeeStructures.mockResolvedValue([])
    finance.fetchLastYearFees.mockResolvedValue({ sessionName: '2025-26', lists: 3, copyable: 3 })
    finance.copyLastYearFees.mockResolvedValue({ copied: 3, skipped: [] })
    const user = userEvent.setup()
    renderPage()
    expect(await screen.findByText('Copy from 2025-26?')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Copy 3 from last year' }))
    await waitFor(() => expect(finance.copyLastYearFees).toHaveBeenCalled())
    expect(await screen.findByText('3 class fee lists copied from last year.')).toBeInTheDocument()
  })

  it('when every class already has fees, no copy button is shown (a copy never overwrites)', async () => {
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue(CLASSES.slice(0, 1))
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    renderPage()
    expect(await screen.findByRole('button', { name: 'Edit Class 5 fees' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /to other classes/ })).not.toBeInTheDocument()
  })

  it('without fee setup rights, no copying is offered', async () => {
    auth.permissions = ['invoice:read']
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    renderPage()
    expect(await screen.findByText('Class 5 fees · ₹2,500.00 a month', { exact: false })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /to other classes/ })).not.toBeInTheDocument()
    expect(finance.fetchLastYearFees).not.toHaveBeenCalled()
  })
})

/* Discounts (owner, 2026-12-07): the list, ready reasons, (a) a fixed amount names one fee, a reason to remove. */
describe('Discounts', () => {
  const ASHA = { id: 's-1', fullName: 'Asha Rao', admissionNumber: 'ADM-0007' } as StudentSummary
  const TEN_PERCENT = {
    id: 'k-1', studentId: 's-1', studentName: 'Asha Rao', feeHeadId: 'h-1', feeHeadName: 'Tuition fee',
    concessionType: 'PERCENTAGE' as const, value: '10.00', reason: 'Sibling discount', validFrom: '2026-04-01', validTo: null,
    exemptLateFee: false,
  }

  beforeEach(() => {
    vi.resetAllMocks()
    auth.permissions = ['invoice:read', 'fee:waive']
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([])
    vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([])
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    finance.fetchFeeSettings.mockResolvedValue({ lateFeeMode: 'NONE', lateFeeAmount: '0.00', lateFeeGraceDays: 0 } as FeeSettings)
    finance.fetchFirstMonthCheck.mockResolvedValue({ firstMonth: '2026-04', hasYearlyItems: false, firstMonthBilled: true, firstMonthPassed: true })
    finance.fetchOptionalCounts.mockResolvedValue({})
    finance.fetchPlanSettings.mockResolvedValue({ allowed: ['MONTHLY'], defaultPlan: 'MONTHLY', billingMonths: 12 })
    finance.fetchLastYearFees.mockResolvedValue({ sessionName: null, lists: 0, copyable: 0 })
    finance.fetchConcessions.mockResolvedValue([TEN_PERCENT])
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue({
      content: [ASHA], page: 0, size: 8, totalElements: 1, totalPages: 1, first: true, last: true,
    })
  })

  it('lists every discount with the total taken off, marks the old fixed-on-all-fees ones, and opens a student', async () => {
    finance.fetchAllConcessions.mockResolvedValue({
      totalGiven: '12400.00', needCheck: 1,
      rows: [
        { concession: TEN_PERCENT, admissionNumber: 'ADM-0007', needsCheck: false },
        { concession: { ...TEN_PERCENT, id: 'k-2', studentId: 's-2', studentName: 'Ravi Kumar', feeHeadId: null, feeHeadName: null,
          concessionType: 'FIXED', value: '500.00', reason: 'Staff child' }, admissionNumber: 'ADM-0009', needsCheck: true },
      ],
    })
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Discounts' }))
    const list = await screen.findByRole('region', { name: 'All discounts this year' })
    expect(list).toHaveTextContent('All discounts this year (2)')
    expect(list).toHaveTextContent('₹12,400.00')
    expect(screen.getByText('1 discount needs a look')).toBeInTheDocument()
    expect(within(list).getAllByText('Check')).toHaveLength(1)
    await user.click(within(list).getByRole('button', { name: /Asha Rao/ }))
    expect(await screen.findByText('10% off Tuition fee')).toBeInTheDocument()
  })

  it('a ready reason fills the reason; a fixed amount on all fees is refused before sending (a)', async () => {
    finance.fetchAllConcessions.mockResolvedValue({ rows: [], totalGiven: '0.00', needCheck: 0 })
    finance.fetchConcessions.mockResolvedValue([])
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Discounts' }))
    await user.type(screen.getByRole('textbox', { name: /Find a student/ }), 'Asha')
    await user.click(await screen.findByRole('button', { name: /Asha Rao/ }))
    await user.click(screen.getByRole('button', { name: 'Add concession' }))
    await user.click(screen.getByRole('button', { name: 'Staff child' }))
    expect(screen.getByRole('textbox', { name: /^Reason/ })).toHaveValue('Staff child')
    await user.selectOptions(screen.getByLabelText('Kind'), 'FIXED')
    await user.type(screen.getByRole('textbox', { name: /^Amount/ }), '500')
    await user.click(screen.getByRole('button', { name: 'Save concession' }))
    expect(await screen.findByText(/A fixed amount must be on one fee/)).toBeInTheDocument()
    expect(finance.grantConcession).not.toHaveBeenCalled()
  })

  it('removing a discount asks why, and sends the reason', async () => {
    finance.fetchAllConcessions.mockResolvedValue({ rows: [], totalGiven: '0.00', needCheck: 0 })
    finance.revokeConcession.mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Discounts' }))
    await user.type(screen.getByRole('textbox', { name: /Find a student/ }), 'Asha')
    await user.click(await screen.findByRole('button', { name: /Asha Rao/ }))
    await user.click(await screen.findByRole('button', { name: 'Remove' }))
    const remove = screen.getByRole('button', { name: 'Remove discount' })
    expect(remove).toBeDisabled()
    await user.type(screen.getByRole('textbox', { name: /Why is it removed/ }), 'Sibling left the school')
    await user.click(remove)
    await waitFor(() => expect(finance.revokeConcession).toHaveBeenCalledWith('k-1', 'Sibling left the school'))
  })
})

/* Optional fees: who takes them (owner, 2026-12-07). */
describe('Optional fees', () => {
  const TRANSPORT: FeeHeadResponse = { id: 'h-9', name: 'Transport fee', code: 'TRANSPORT', headType: 'OPTIONAL', defaultAmount: null, refundable: false, displayOrder: 0 }

  beforeEach(() => {
    vi.resetAllMocks()
    auth.permissions = ['invoice:read', 'fee:manage']
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([])
    vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([])
    finance.fetchFeeHeads.mockResolvedValue([TUITION, TRANSPORT])
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    finance.fetchFeeSettings.mockResolvedValue({ lateFeeMode: 'NONE', lateFeeAmount: '0.00', lateFeeGraceDays: 0 } as FeeSettings)
    finance.fetchFirstMonthCheck.mockResolvedValue({ firstMonth: '2026-04', hasYearlyItems: false, firstMonthBilled: true, firstMonthPassed: true })
    finance.fetchLastYearFees.mockResolvedValue({ sessionName: null, lists: 0, copyable: 0 })
    finance.fetchAllConcessions.mockResolvedValue({ rows: [], totalGiven: '0.00', needCheck: 0 })
    finance.fetchOptionalCounts.mockResolvedValue({ 'h-9': 1 })
    finance.fetchPlanSettings.mockResolvedValue({ allowed: ['MONTHLY'], defaultPlan: 'MONTHLY', billingMonths: 12 })
    finance.fetchOptionalTakers.mockResolvedValue({ feeHeadName: 'Transport fee', onClassFeeLists: 0,
      takers: [{ studentId: 's-1', name: 'Asha Rao', admissionNumber: 'ADM-0007' }] })
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue({
      content: [{ id: 's-2', fullName: 'Ravi Kumar', admissionNumber: 'ADM-0009' } as StudentSummary],
      page: 0, size: 8, totalElements: 1, totalPages: 1, first: true, last: true,
    })
  })

  it('an optional fee shows how many take it; the list warns when no class fee list carries it, and adds or takes off a student', async () => {
    finance.addOptionalTakers.mockResolvedValue({ added: 1 })
    finance.removeOptionalTaker.mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Fee heads' }))
    const button = (await screen.findAllByRole('button', { name: 'Who takes Transport fee' }))[0]!
    expect(button).toHaveTextContent('1 students')
    await user.click(button)
    expect(await screen.findByText(/is on no class fee list yet/)).toBeInTheDocument()
    expect(screen.getByText('Taking it this year (1)')).toBeInTheDocument()
    await user.type(screen.getByRole('textbox', { name: 'Add a student' }), 'Ravi')
    await user.click(await screen.findByRole('button', { name: /Ravi Kumar/ }))
    await waitFor(() => expect(finance.addOptionalTakers).toHaveBeenCalledWith('h-9', ['s-2']))
    await user.click(screen.getByRole('button', { name: 'Take Asha Rao off Transport fee' }))
    await waitFor(() => expect(finance.removeOptionalTaker).toHaveBeenCalledWith('h-9', 's-1'))
  })

  it('a fee everyone in the class pays has no list of who takes it', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Fee heads' }))
    await screen.findAllByRole('button', { name: 'Who takes Transport fee' })
    expect(screen.queryByRole('button', { name: 'Who takes Tuition fee' })).not.toBeInTheDocument()
  })
})

/* Payment plans (owner, 2026-12-07). */
describe('Payment plans', () => {
  const SETTINGS = { allowed: ['MONTHLY', 'TWO_TERMS', 'YEARLY'] as const, defaultPlan: 'MONTHLY' as const, billingMonths: 10,
    term1Due: '2026-06-15', term2Due: '2026-11-15' }
  const YEARLY_LIST: FeeStructureResponse = { ...CLASS_5, amountsYearly: true, yearlyTotal: '41500.07', monthlyTotal: '0.00',
    items: [{ ...CLASS_5.items[0]!, amount: '41500.07' }] }

  beforeEach(() => {
    vi.resetAllMocks()
    auth.permissions = ['invoice:read', 'fee:manage', 'academics:read']
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([])
    vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([])
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeSettings.mockResolvedValue({ lateFeeMode: 'NONE', lateFeeAmount: '0.00', lateFeeGraceDays: 0 } as FeeSettings)
    finance.fetchFirstMonthCheck.mockResolvedValue({ firstMonth: '2026-04', hasYearlyItems: false, firstMonthBilled: true, firstMonthPassed: true })
    finance.fetchLastYearFees.mockResolvedValue({ sessionName: null, lists: 0, copyable: 0 })
    finance.fetchAllConcessions.mockResolvedValue({ rows: [], totalGiven: '0.00', needCheck: 0 })
    finance.fetchOptionalCounts.mockResolvedValue({})
    finance.fetchPlanSettings.mockResolvedValue({ allowed: ['MONTHLY'], defaultPlan: 'MONTHLY', billingMonths: 12 })
    finance.fetchPlanSettings.mockResolvedValue({ ...SETTINGS, allowed: [...SETTINGS.allowed] })
  })

  // Owner, 2026-12-11: one feature in two places. The admission Fees step links here with ?tab=plans.
  it('"?tab=plans" opens Payment plans straight away, and says families pick one at admission', async () => {
    finance.fetchFeeStructures.mockResolvedValue([YEARLY_LIST])
    renderPage('/fees/setup?tab=plans')
    expect(await screen.findByRole('tab', { name: 'Payment plans' })).toHaveAttribute('aria-selected', 'true')
    expect(await screen.findByText(/Each family picks one of these when the student is admitted/)).toBeInTheDocument()
  })

  it('a yearly list shows its year and what each allowed plan costs, the parts adding up exactly', async () => {
    finance.fetchFeeStructures.mockResolvedValue([YEARLY_LIST])
    renderPage()
    expect(await screen.findByText(/₹41,500.07 a year/)).toBeInTheDocument()
    const plans = await screen.findByLabelText('Plans')
    expect(plans).toHaveTextContent('Monthly: 10 × ₹4,150.00, last ₹4,150.07')
    expect(plans).toHaveTextContent('Two terms: ₹20,750.03 + ₹20,750.04')
    expect(plans).toHaveTextContent('Yearly: ₹41,500.07')
    expect(screen.getByText(/For the year, split by plan/)).toBeInTheDocument()
  })

  it('the class fees form sends "amounts are yearly" when ticked', async () => {
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    finance.updateFeeStructure.mockResolvedValue(CLASS_5)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Edit Class 5 fees' }))
    await user.click(screen.getByRole('checkbox', { name: /Amounts are for the whole year/ }))
    expect(screen.getByRole('textbox', { name: 'Yearly amount' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(finance.updateFeeStructure).toHaveBeenCalledWith('st-1', expect.objectContaining({ amountsYearly: true })))
  })

  it('the Payment plans tab saves the allowed plans, the default, billing months and term dates', async () => {
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    finance.updatePlanSettings.mockImplementation(async (p) => p)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Payment plans' }))
    // Plain words beside Save (2026-12-07): a faded button only means nothing changed yet.
    expect(await screen.findByText(/Nothing changed yet/)).toBeInTheDocument()
    await user.click(await screen.findByRole('checkbox', { name: /Yearly/ }))
    expect(screen.getByText('Not saved yet')).toBeInTheDocument()
    const months = screen.getByRole('textbox', { name: /Billing months/ })
    await user.clear(months)
    await user.type(months, '11')
    await user.click(screen.getByRole('button', { name: 'Save plans' }))
    await waitFor(() => expect(finance.updatePlanSettings).toHaveBeenCalled())
    expect(finance.updatePlanSettings.mock.calls[0]![0]).toEqual({
      allowed: ['MONTHLY', 'TWO_TERMS'], defaultPlan: 'MONTHLY', billingMonths: 11, term1Due: '2026-06-15', term2Due: '2026-11-15',
    })
    expect(await screen.findByText('Payment plans saved.')).toBeInTheDocument()
    expect(screen.getByText('Saved')).toBeInTheDocument()
  })

  it('Two terms without dates: the date boxes say so, Save waits, and the words say what is missing', async () => {
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    finance.fetchPlanSettings.mockResolvedValue({ allowed: ['MONTHLY'], defaultPlan: 'MONTHLY', billingMonths: 12, term1Due: null, term2Due: null })
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Payment plans' }))
    await user.click(await screen.findByRole('checkbox', { name: /Two terms/ }))
    expect(screen.getByText('Choose the Term 1 due date')).toBeInTheDocument()
    expect(screen.getByText('Choose the Term 2 due date')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save plans' })).toBeDisabled()
    expect(screen.getByText('Not saved yet: choose both term due dates first')).toBeInTheDocument()
    await user.type(screen.getByLabelText(/Term 1 due on/), '2026-06-15')
    await user.type(screen.getByLabelText(/Term 2 due on/), '2026-11-15')
    expect(screen.getByRole('button', { name: 'Save plans' })).toBeEnabled()
  })

  it('without fee setup rights the plans are read only', async () => {
    auth.permissions = ['invoice:read']
    finance.fetchFeeStructures.mockResolvedValue([CLASS_5])
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('tab', { name: 'Payment plans' }))
    expect(await screen.findByRole('checkbox', { name: /Monthly/ })).toBeDisabled()
    expect(screen.queryByRole('button', { name: 'Save plans' })).not.toBeInTheDocument()
  })
})
