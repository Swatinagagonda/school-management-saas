import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as portalApi from '@/api/endpoints/portalAccounts'
import * as studentsApi from '@/api/endpoints/students'
import type { PageResponse, PortalAccountsResponse, StudentSummary } from '@/api/types'
import { StudentsListPage } from './StudentsListPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { id: 'u-1', permissions: auth.permissions },
    can: (p: string) => auth.permissions.includes(p),
  }),
}))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn() }))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ error: vi.fn(), success: vi.fn() }) }))
vi.mock('@/api/endpoints/portalAccounts', () => ({ fetchPortalAccounts: vi.fn(), resetPortalPassword: vi.fn() }))

const asha: StudentSummary = {
  id: 'st-1', admissionNumber: 'ADM-2026-0001', firstName: 'Asha', lastName: 'Rao', fullName: 'Asha Rao',
  gender: 'FEMALE', dateOfBirth: '2016-01-01', age: 10, status: 'ACTIVE', campusName: undefined,
  primaryGuardianName: 'Lata Rao', primaryGuardianPhone: '+919845000001', className: 'Grade 5', sectionName: 'A',
  photoUrl: undefined,
}

const page: PageResponse<StudentSummary> = {
  content: [asha], page: 0, size: 25, totalElements: 1, totalPages: 1, first: true, last: true,
}

const accounts: PortalAccountsResponse = {
  studentId: 'st-1',
  studentName: 'Asha Rao',
  studentStatus: 'ACTIVE',
  account: { email: 'asha@school.test', enabled: true, mustChangePassword: false, alsoStaff: false, lastLoginAt: null },
  guardians: [
    {
      guardianId: 'g-1', fullName: 'Lata Rao', relationship: 'MOTHER', portalAccess: true,
      account: { email: 'lata@home.test', enabled: true, mustChangePassword: false, alsoStaff: false, lastLoginAt: null },
    },
    { guardianId: 'g-2', fullName: 'Mohan Rao', relationship: 'FATHER', portalAccess: false, account: null },
  ],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <StudentsListPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const lastSort = () => vi.mocked(studentsApi.fetchStudents).mock.lastCall![0].sort

beforeEach(() => {
  vi.clearAllMocks()
  auth.permissions = ['student:read', 'student:update', 'portal:manage', 'academics:read']
  vi.mocked(studentsApi.fetchStudents).mockResolvedValue(page)
  vi.mocked(academicsApi.fetchClasses).mockResolvedValue([])
})

describe('StudentsListPage', () => {
  it('sorts by name first, and by a header once clicked, then the other way', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findAllByText('Asha Rao')

    expect(lastSort()).toBe('name,asc')
    expect(screen.getByRole('columnheader', { name: /Student/ })).toHaveAttribute('aria-sort', 'ascending')

    await user.click(screen.getByRole('button', { name: /^Class/ }))
    expect(lastSort()).toBe('class,asc')
    expect(screen.getByRole('columnheader', { name: /Class/ })).toHaveAttribute('aria-sort', 'ascending')
    expect(screen.getByRole('columnheader', { name: /Student/ })).toHaveAttribute('aria-sort', 'none')

    await user.click(screen.getByRole('button', { name: /^Class/ }))
    expect(lastSort()).toBe('class,desc')

    // Youngest first is the latest date of birth first.
    await user.click(screen.getByRole('button', { name: /^Age/ }))
    expect(lastSort()).toBe('dateOfBirth,desc')
    await user.click(screen.getByRole('button', { name: /^Admission no\./ }))
    expect(lastSort()).toBe('admissionNumber,asc')

    // Status and guardian are not sortable.
    expect(screen.queryByRole('button', { name: /^Status/ })).not.toBeInTheDocument()
  })

  it('shows the status and one Actions button side by side under the name, at every width', async () => {
    renderPage()
    const row = (await screen.findAllByRole('row')).find((r) => within(r).queryByText('Asha Rao'))!

    // No Status or Actions column; the guardian column gives way when the table is narrow...
    expect(screen.queryByRole('columnheader', { name: 'Status' })).not.toBeInTheDocument()
    expect(screen.getAllByRole('columnheader')).toHaveLength(5)
    expect(screen.getByRole('columnheader', { name: 'Primary guardian' })).toHaveClass('hidden', '@4xl:table-cell')
    // ...and the parent shows under the name only then.
    expect(within(row).getByText('Lata Rao · +919845000001')).toHaveClass('@4xl:hidden')

    // One badge and one button per row, badge first, in the same line.
    const badge = within(row).getByText('Active')
    const actions = within(row).getByRole('button', { name: 'Actions for Asha Rao' })
    expect(actions).toHaveTextContent('Actions')
    const line = badge.closest('span')!.parentElement!
    expect(line.contains(actions)).toBe(true)
    expect(badge.compareDocumentPosition(actions) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('offers view, edit and reset in the row menu to an administrator', async () => {
    const user = userEvent.setup()
    renderPage()

    const actions = await screen.findByRole('button', { name: 'Actions for Asha Rao' })
    expect(actions).toHaveTextContent('Actions')
    await user.click(actions)
    const menu = screen.getByRole('menu', { name: 'Actions for Asha Rao' })
    expect(within(menu).getByRole('menuitem', { name: /View profile/ })).toHaveAttribute('href', '/students/st-1')
    expect(within(menu).getByRole('menuitem', { name: /Edit/ })).toHaveAttribute('href', '/students/st-1/edit')
    expect(within(menu).getByRole('menuitem', { name: /Reset portal password/ })).toBeInTheDocument()
  })

  it('offers only View profile to someone who can only read students', async () => {
    auth.permissions = ['student:read']
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Actions for Asha Rao' }))
    expect(screen.getAllByRole('menuitem').map((item) => item.textContent)).toEqual(['View profile'])
  })

  it("resets a parent's portal password from the row", async () => {
    vi.mocked(portalApi.fetchPortalAccounts).mockResolvedValue(accounts)
    vi.mocked(portalApi.resetPortalPassword).mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Actions for Asha Rao' }))
    await user.click(screen.getByRole('menuitem', { name: /Reset portal password/ }))

    const dialog = await screen.findByRole('dialog', { name: 'Reset a portal password' })
    // The student's and the mother's logins; the father has none.
    expect(within(dialog).getByText('asha@school.test')).toBeInTheDocument()
    expect(within(dialog).getByText('lata@home.test')).toBeInTheDocument()
    expect(within(dialog).queryByText(/Mohan/)).not.toBeInTheDocument()

    await user.click(within(dialog).getByRole('button', { name: 'Reset password for Lata Rao' }))
    const reset = await screen.findByRole('dialog')
    await user.type(within(reset).getByLabelText(/Temporary password/), 'Temporary-Pass-2026')
    await user.click(within(reset).getByRole('button', { name: /Reset password/ }))

    expect(portalApi.resetPortalPassword).toHaveBeenCalledWith({ kind: 'guardian', id: 'g-1' }, 'Temporary-Pass-2026')
  })

  it('says so when nobody has a portal login yet', async () => {
    vi.mocked(portalApi.fetchPortalAccounts).mockResolvedValue({
      ...accounts,
      account: null,
      guardians: [{ ...accounts.guardians[1]! }],
    })
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Actions for Asha Rao' }))
    await user.click(screen.getByRole('menuitem', { name: /Reset portal password/ }))

    expect(await screen.findByText('No portal logins yet')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: "student's profile" })).toHaveAttribute('href', '/students/st-1')
  })
})
