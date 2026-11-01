import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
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

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter>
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
  })

  it('sends a new school to fee heads first, because class fees are built from them', async () => {
    auth.permissions = ['invoice:read', 'fee:manage']
    finance.fetchFeeHeads.mockResolvedValue([])
    finance.fetchFeeStructures.mockResolvedValue([])

    renderPage()

    // Generous waits: this is two renders deep, and a busy machine is slow.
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
    await userEvent.selectOptions(await screen.findByLabelText(/^Class/), 'c-5')
    await userEvent.type(screen.getByRole('textbox', { name: /^Name/ }), 'Class 5 fees')
    await userEvent.selectOptions(screen.getByLabelText('Fee head'), 'h-1')
    expect(screen.getByRole('textbox', { name: /^Amount/ })).toHaveValue('2500.00')

    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(finance.createFeeStructure).toHaveBeenCalled())
    expect(finance.createFeeStructure.mock.calls[0]![0]).toEqual({
      name: 'Class 5 fees',
      classId: 'c-5',
      campusId: undefined,
      items: [{ feeHeadId: 'h-1', amount: '2500.00', frequency: 'MONTHLY', dueDayOfMonth: 10 }],
    })
  }, 20_000)

  it('refuses a malformed amount before sending anything', async () => {
    auth.permissions = ['invoice:read', 'fee:manage']
    finance.fetchFeeHeads.mockResolvedValue([TUITION])
    finance.fetchFeeStructures.mockResolvedValue([])

    renderPage()

    await userEvent.click(await screen.findByRole('button', { name: 'Set class fees' }))
    await userEvent.selectOptions(await screen.findByLabelText(/^Class/), 'c-5')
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
    await userEvent.click(await screen.findByRole('tab', { name: 'Concessions' }))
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
