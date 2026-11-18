import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/platform'
import type { PlatformSchoolRow } from '@/api/types'
import { RecordPaymentPage } from './RecordPaymentPage'

vi.mock('@/api/endpoints/platform', () => ({
  fetchPlatformSchools: vi.fn(),
  fetchPlatformSchool: vi.fn(),
  fetchPlatformPlans: vi.fn(),
  previewPayment: vi.fn(),
  recordPayment: vi.fn(),
}))

const mocked = vi.mocked(api)

const SCHOOL: PlatformSchoolRow = {
  id: 'u1', schoolId: 'SCH007', name: 'Sunrise School', adminEmail: 'head@sunrise.in', planCode: 'FREE', planName: 'Free Forever',
  phase: 'TRIAL', trialEndsOn: '2026-11-20', paidUntil: null, daysLeft: 13, students: 120, lastLogin: null, test: false,
}

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes><Route path="/platform/payments/record" element={<RecordPaymentPage />} /></Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  mocked.fetchPlatformSchools.mockResolvedValue({ content: [SCHOOL], page: 0, size: 8, totalElements: 1, totalPages: 1, first: true, last: true })
  mocked.fetchPlatformPlans.mockResolvedValue([
    { code: 'FREE', name: 'Free Forever', priceMinor: 0, currency: 'INR', maxStudents: 100, maxStaff: 25, maxCampuses: 1, features: [], active: true },
    { code: 'STARTER', name: 'Starter', priceMinor: 300000, currency: 'INR', maxStudents: 300, maxStaff: 50, maxCampuses: 1, features: [], active: true },
  ])
  mocked.previewPayment.mockImplementation(async (_s, planCode, months) => ({
    schoolUuid: 'u1', schoolId: 'SCH007', schoolName: 'Sunrise School', planCode, planName: planCode === 'STARTER' ? 'Starter' : 'Free Forever',
    currentEnd: null, newPaidUntil: months === 12 ? '2027-11-06' : '2026-12-06', suggestedAmount: planCode === 'STARTER' ? String(3000 * months) + '.00' : '0.00',
  }))
})

describe('Record payment and activate, one flow', () => {
  it('finds the school, takes plan, period, amount and reference, shows the new paid-until date, and saves once', async () => {
    const user = userEvent.setup()
    mocked.recordPayment.mockResolvedValue({
      id: 'p1', paidOn: '2026-11-07', schoolUuid: 'u1', schoolId: 'SCH007', schoolName: 'Sunrise School', planName: 'Starter',
      periodMonths: 12, amount: '36000.00', currency: 'INR', method: 'UPI', reference: 'UPI123', paidUntil: '2027-11-06', recordedBy: 'Super Admin',
    })
    renderAt('/platform/payments/record')

    await user.type(screen.getByLabelText('Which school paid?'), 'SCH007')
    await user.click(await screen.findByRole('button', { name: /Sunrise School/ }))

    await user.selectOptions(await screen.findByLabelText('Plan'), 'STARTER')
    expect(await screen.findByText('6 Nov 2027')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /Next: Amount and reference/ }))

    expect(screen.getByLabelText('Amount received (₹)')).toHaveValue('36000.00')
    await user.type(screen.getByLabelText('Payment reference'), 'UPI123')
    await user.click(screen.getByRole('button', { name: /Next: Check and confirm/ }))

    expect(screen.getByText(/The school becomes Active on Starter/)).toBeInTheDocument()
    expect(mocked.recordPayment).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Save payment and activate' }))

    await waitFor(() => expect(mocked.recordPayment).toHaveBeenCalledTimes(1))
    expect(mocked.recordPayment).toHaveBeenCalledWith(expect.objectContaining({
      schoolUuid: 'u1', planCode: 'STARTER', periodMonths: 12, amount: '36000.00', method: 'UPI', reference: 'UPI123',
    }))
    expect(await screen.findByText(/Payment saved. Sunrise School is Active until 6 Nov 2027/)).toBeInTheDocument()
  })

  it('from a school page, starts at the plan with that school chosen', async () => {
    mocked.fetchPlatformSchool.mockResolvedValue({
      school: SCHOOL, phone: null, city: null, registeredAt: '2026-10-01T00:00:00Z', notes: null, readOnlyFrom: null, history: [], payments: [],
    })
    renderAt('/platform/payments/record?school=u1')
    expect(await screen.findByLabelText('Plan')).toBeInTheDocument()
    expect(screen.getByText('Sunrise School')).toBeInTheDocument()
  })
})
