import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AdminAccessAdmin, AdminAccessPage } from '@/api/endpoints/adminAccess'
import * as api from '@/api/endpoints/platform'
import type { PlatformSchoolDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { PlatformSchoolPage } from './PlatformSchoolPage'

vi.mock('@/api/endpoints/platform', () => ({
  fetchPlatformSchool: vi.fn(), fetchPlatformPlans: vi.fn(), changeSchoolPlan: vi.fn(), extendTrial: vi.fn(),
  markTestSchool: vi.fn(), previewTrial: vi.fn(), reactivateSchool: vi.fn(), saveSchoolNotes: vi.fn(), suspendSchool: vi.fn(),
  fetchPrincipals: vi.fn(), addPrincipal: vi.fn(), resetPrincipalPassword: vi.fn(), setPrincipalSignIn: vi.fn(),
}))
const accessApi = vi.hoisted(() => ({
  school: { load: vi.fn(), save: vi.fn(), add: vi.fn(), signIn: vi.fn(), uploadPhoto: vi.fn(), resetPassword: vi.fn() },
  own: { load: vi.fn(), save: vi.fn(), add: vi.fn(), signIn: vi.fn(), uploadPhoto: vi.fn(), resetPassword: vi.fn() },
  forSchool: vi.fn(),
}))
vi.mock('@/api/endpoints/adminAccess', () => ({
  platformAdminAccessApi: (id: string) => { accessApi.forSchool(id); return accessApi.school },
  adminAccessApi: accessApi.own,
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
const ADMIN: AdminAccessAdmin = { id: 'adm-1', name: 'Meena Rao', email: 'meena@sunrise.in', phone: null, active: true, features: [], everything: false, photoUrl: null, campusId: null, campusName: null }
const ACCESS: AdminAccessPage = {
  admins: [ADMIN],
  campuses: [],
  wholeSchool: ['AI'],
  noCampus: { students: 0, staff: 0 },
  groups: [
    { id: 'FEES', label: 'Fees & money', choice: false, switches: [{ id: 'FEES_VIEW', label: 'View fees', description: 'See fee bills.' }] },
    { id: 'SCHOOL', label: 'School', choice: false, switches: [{ id: 'AI', label: 'AI', description: 'AI settings.' }] },
  ],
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
  accessApi.school.load.mockResolvedValue(ACCESS)
  vi.mocked(api.fetchPrincipals).mockResolvedValue([])
})

describe('Super Admin, a school: Admin access (2026-11-30)', () => {
  it('lists the school\'s admins, as the fallback for a school with no principal', async () => {
    renderPage()
    const section = (await screen.findByRole('heading', { name: 'Admin access' }, { timeout: 5000 })).closest('section') as HTMLElement
    expect(within(section).getByText(/use it when the school has no principal yet/)).toBeInTheDocument()
    expect(await within(section).findByText('Meena Rao')).toBeInTheDocument()
    expect(within(section).getByRole('button', { name: 'Add admin' })).toBeInTheDocument()
    expect(accessApi.forSchool).toHaveBeenCalledWith('sch-uuid-7')
    // The principal's own page is not what is used here.
    expect(accessApi.own.load).not.toHaveBeenCalled()
  })

  it('a change is sent for that school and that admin, with the same Save as the principal\'s page', async () => {
    const user = userEvent.setup()
    accessApi.school.save.mockResolvedValue({ ...ADMIN, features: ['AI', 'FEES_VIEW'] })
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Permissions of Meena Rao' }, { timeout: 5000 }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('switch', { name: 'AI' }))
    await user.click(within(dialog).getByRole('switch', { name: 'View fees' }))
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))

    expect(accessApi.school.save).toHaveBeenCalledWith('adm-1', ['AI', 'FEES_VIEW'], null)
    expect(accessApi.own.save).not.toHaveBeenCalled()
    expect(toast.success).toHaveBeenCalledWith("Meena Rao's access is saved. It applies from their next page load.")
  })
})

/* The provider gives the school its principal (owner, 2026-12-07). */
describe('Super Admin, a school: Principal', () => {
  const USHA = { id: 'p-1', name: 'Usha Krishnan', email: 'usha@school.in', canSignIn: true, mustChangePassword: true }

  it('a school with no principal: add one with a name, phone, sign-in email and password', async () => {
    vi.mocked(api.addPrincipal).mockResolvedValue(USHA)
    const user = userEvent.setup()
    renderPage()
    expect(await screen.findByText('This school has no principal yet.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Add principal' }))
    await user.type(screen.getByRole('textbox', { name: /Principal's first name/ }), 'Usha')
    await user.type(screen.getByRole('textbox', { name: /Last name/ }), 'Krishnan')
    await user.type(screen.getByRole('textbox', { name: /Phone/ }), '+919845000111')
    await user.type(screen.getByRole('textbox', { name: /Sign-in email/ }), 'usha@school.in')
    await user.type(screen.getByLabelText(/^Password/), 'StartPass12345')
    await user.click(screen.getAllByRole('button', { name: 'Add principal' }).at(-1)!)
    expect(api.addPrincipal).toHaveBeenCalledWith('sch-uuid-7', {
      firstName: 'Usha', lastName: 'Krishnan', gender: 'FEMALE', phone: '+919845000111', email: 'usha@school.in', password: 'StartPass12345',
    })
  })

  it('the principal listed: a new password, and sign-in off', async () => {
    vi.mocked(api.fetchPrincipals).mockResolvedValue([USHA])
    vi.mocked(api.resetPrincipalPassword).mockResolvedValue(USHA)
    vi.mocked(api.setPrincipalSignIn).mockResolvedValue({ ...USHA, canSignIn: false })
    const user = userEvent.setup()
    renderPage()
    expect(await screen.findByText('Usha Krishnan')).toBeInTheDocument()
    expect(screen.getByText('Changes password at next sign-in')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'New password' }))
    await user.type(screen.getByLabelText(/^New password/), 'AnotherPass123')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(api.resetPrincipalPassword).toHaveBeenCalledWith('sch-uuid-7', 'p-1', 'AnotherPass123')
    await user.click(screen.getByRole('button', { name: 'Switch sign-in off' }))
    expect(api.setPrincipalSignIn).toHaveBeenCalledWith('sch-uuid-7', 'p-1', false)
  })
})
