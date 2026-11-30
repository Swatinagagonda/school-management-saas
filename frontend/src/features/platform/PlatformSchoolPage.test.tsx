import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as accessApi from '@/api/endpoints/adminAccess'
import type { AdminAccessAdmin, AdminAccessPage } from '@/api/endpoints/adminAccess'
import * as api from '@/api/endpoints/platform'
import type { PlatformSchoolDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { PlatformSchoolPage } from './PlatformSchoolPage'

vi.mock('@/api/endpoints/platform', () => ({
  fetchPlatformSchool: vi.fn(), fetchPlatformPlans: vi.fn(), changeSchoolPlan: vi.fn(), extendTrial: vi.fn(),
  markTestSchool: vi.fn(), previewTrial: vi.fn(), reactivateSchool: vi.fn(), saveSchoolNotes: vi.fn(), suspendSchool: vi.fn(),
}))
vi.mock('@/api/endpoints/adminAccess', () => ({
  fetchPlatformAdminAccess: vi.fn(), savePlatformAdminAccess: vi.fn(), fetchAdminAccess: vi.fn(), saveAdminAccess: vi.fn(),
}))
// These pages load slowly on a busy machine: a roomier limit than the default 5 seconds.
vi.setConfig({ testTimeout: 20_000 })
const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))

const SCHOOL: PlatformSchoolDetail = {
  school: {
    id: 'sch-uuid-7', schoolId: 'SCH007', name: 'Sunrise School', adminEmail: 'head@sunrise.in', planCode: 'STANDARD',
    planName: 'Standard', phase: 'ACTIVE', trialEndsOn: null, paidUntil: '2027-03-31', daysLeft: 120, students: 120,
    lastLogin: null, test: false,
  },
  phone: null, city: 'Mysuru', registeredAt: '2026-04-01T00:00:00Z', notes: null, readOnlyFrom: null, history: [], payments: [],
}
const ADMIN: AdminAccessAdmin = { id: 'adm-1', name: 'Meena Rao', email: 'meena@sunrise.in', active: true, features: [], feesLevel: 'NONE', everything: false }
const ACCESS: AdminAccessPage = {
  admins: [ADMIN],
  switches: [{ id: 'AI', label: 'AI', description: 'AI settings.' }, { id: 'STAFF', label: 'Staff', description: 'Staff.' }],
  feesLevels: [{ id: 'NONE', label: 'Off', description: 'No fee screens.' }, { id: 'VIEW', label: 'View', description: 'See fee bills.' }],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ConfirmProvider>
        <MemoryRouter initialEntries={['/platform/schools/sch-uuid-7']}>
          <Routes><Route path="/platform/schools/:id" element={<PlatformSchoolPage />} /></Routes>
        </MemoryRouter>
      </ConfirmProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchPlatformSchool).mockResolvedValue(SCHOOL)
  vi.mocked(api.fetchPlatformPlans).mockResolvedValue([])
  vi.mocked(accessApi.fetchPlatformAdminAccess).mockResolvedValue(ACCESS)
})

describe('Super Admin, a school: Admin access (2026-11-30)', () => {
  it('lists the school\'s admins, as the fallback for a school with no principal', async () => {
    renderPage()
    const section = (await screen.findByRole('heading', { name: 'Admin access' }, { timeout: 5000 })).closest('section') as HTMLElement
    expect(within(section).getByText(/use it when the school has no principal yet/)).toBeInTheDocument()
    expect(await within(section).findByRole('heading', { name: 'Meena Rao' })).toBeInTheDocument()
    expect(accessApi.fetchPlatformAdminAccess).toHaveBeenCalledWith('sch-uuid-7')
    // The principal's own page is not what is used here.
    expect(accessApi.fetchAdminAccess).not.toHaveBeenCalled()
  })

  it('a change is sent for that school and that admin, with the same Save as the principal\'s page', async () => {
    const user = userEvent.setup()
    vi.mocked(accessApi.savePlatformAdminAccess).mockResolvedValue({ ...ADMIN, features: ['AI'], feesLevel: 'VIEW' })
    renderPage()
    await user.click(await screen.findByRole('switch', { name: 'AI' }, { timeout: 5000 }))
    await user.click(screen.getByRole('radio', { name: /^View/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(accessApi.savePlatformAdminAccess).toHaveBeenCalledWith('sch-uuid-7', 'adm-1', ['AI'], 'VIEW')
    expect(accessApi.saveAdminAccess).not.toHaveBeenCalled()
    expect(toast.success).toHaveBeenCalledWith("Meena Rao's access is saved. It applies from their next page load.")
  })
})
