import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as financeApi from '@/api/endpoints/finance'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import type { FeeHeadResponse, FeeStructureResponse } from '@/api/types'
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
          <FeeSetupPage />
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
  })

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

    expect(await screen.findByText(/Enter every amount as a number/)).toBeInTheDocument()
    expect(finance.createFeeStructure).not.toHaveBeenCalled()
  })
})
