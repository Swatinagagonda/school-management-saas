import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as staffApi from '@/api/endpoints/staff'
import type { GrantableRoleOption, StaffDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { LoginRoleCard } from './LoginRoleCard'

const auth = vi.hoisted(() => ({ permissions: [] as string[], email: 'head@school.test' }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p), user: { email: auth.email } }),
}))
vi.mock('@/api/endpoints/staff', () => ({
  fetchGrantableRoles: vi.fn(),
  changeStaffLoginRole: vi.fn(),
}))

const ROLES: GrantableRoleOption[] = [
  { code: 'TEACHER', name: 'Teacher', description: 'Attendance and marks for their own classes' },
  { code: 'OFFICE_CLERK', name: 'Office Clerk', description: 'Admissions, student records and notices' },
  { code: 'SCHOOL_ADMIN', name: 'School Admin', description: 'Full access to this school' },
]

const PRIYA = {
  id: 's1', fullName: 'Priya Nair', loginEmail: 'priya@school.test', roles: ['TEACHER', 'PARENT'],
} as StaffDetail

function renderCard(staff: StaffDetail) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <LoginRoleCard staff={staff} />
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.permissions = ['user:manage']
  auth.email = 'head@school.test'
  vi.mocked(staffApi.fetchGrantableRoles).mockResolvedValue(ROLES)
})

describe('LoginRoleCard', () => {
  it("offers the server's roles, the current one marked, and changes the role after a confirmation", async () => {
    vi.mocked(staffApi.changeStaffLoginRole).mockResolvedValue({ ...PRIYA, roles: ['OFFICE_CLERK', 'PARENT'] })
    renderCard(PRIYA)

    const role = await screen.findByRole('combobox', { name: 'Role' })
    await waitFor(() => expect(within(role).getAllByRole('option')).toHaveLength(3))
    // The portal role is not the staff role: Teacher is current.
    expect(role).toHaveValue('TEACHER')
    expect(within(role).getByRole('option', { name: 'Teacher (current)' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Change role' })).toBeDisabled()

    await userEvent.selectOptions(role, 'OFFICE_CLERK')
    expect(screen.getByText('Admissions, student records and notices')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Change role' }))

    const dialog = await screen.findByRole('dialog', { name: "Change Priya Nair's role?" })
    expect(dialog).toHaveTextContent('From Teacher to Office Clerk')
    expect(dialog).toHaveTextContent('signed out everywhere')
    expect(staffApi.changeStaffLoginRole).not.toHaveBeenCalled()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Change role' }))

    await waitFor(() => expect(staffApi.changeStaffLoginRole).toHaveBeenCalledWith('s1', 'OFFICE_CLERK'))
    expect(await screen.findByText(/Priya Nair is now Office Clerk/)).toBeInTheDocument()
  })

  it("shows the server's refusal, such as the last school admin", async () => {
    vi.mocked(staffApi.changeStaffLoginRole).mockRejectedValue(new ApiError(422, 'BUSINESS_RULE_VIOLATION',
      'Priya Nair is the only school admin who can sign in. Make someone else a school admin first'))
    renderCard({ ...PRIYA, roles: ['SCHOOL_ADMIN'] })

    const role = await screen.findByRole('combobox', { name: 'Role' })
    await within(role).findByRole('option', { name: 'Teacher' })
    await userEvent.selectOptions(role, 'TEACHER')
    await userEvent.click(screen.getByRole('button', { name: 'Change role' }))
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Change role' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('the only school admin who can sign in')
  })

  it('on your own profile, says so and offers nothing to change', async () => {
    auth.email = 'PRIYA@school.test'
    renderCard(PRIYA)

    expect(screen.getByText('You cannot change your own role. Another school admin can.')).toBeInTheDocument()
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument()
    expect(staffApi.fetchGrantableRoles).not.toHaveBeenCalled()
  })

  it('is not there at all for someone who is not a school admin, or a staff member with no sign-in', () => {
    auth.permissions = ['staff:update']
    renderCard(PRIYA)
    expect(screen.queryByText('Sign-in role')).not.toBeInTheDocument()

    auth.permissions = ['user:manage']
    renderCard({ ...PRIYA, loginEmail: undefined })
    expect(screen.queryByText('Sign-in role')).not.toBeInTheDocument()
  })
})
