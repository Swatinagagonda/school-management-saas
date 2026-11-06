import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as staffApi from '@/api/endpoints/staff'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { StaffFormPage } from './StaffFormPage'

// Adding staff is step 1 of 4 since 2026-11-07: the form asks who may take the next steps, and holds a photo.
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => false, refreshUser: () => Promise.resolve() }) }))

vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))
vi.mock('@/api/endpoints/staff', () => ({
  fetchGrantableRoles: vi.fn(),
  fetchStaffMember: vi.fn(),
  hireStaff: vi.fn(),
  updateStaff: vi.fn(),
  uploadStaffPhoto: vi.fn(),
}))

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={[path]}>
            <Routes>
              <Route path="/staff/new" element={<StaffFormPage />} />
              <Route path="/staff/:id" element={<p>Staff page</p>} />
              <Route path="/staff/join/:id/done" element={<p>Done page</p>} />
            </Routes>
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(schoolApi.fetchCampuses).mockResolvedValue([])
  // The server's allow-list, as GET /staff/grantable-roles returns it.
  vi.mocked(staffApi.fetchGrantableRoles).mockResolvedValue([
    { code: 'TEACHER', name: 'Teacher', description: null },
    { code: 'ACCOUNTANT', name: 'Accountant', description: null },
    { code: 'OFFICE_CLERK', name: 'Office clerk', description: null },
    { code: 'PRINCIPAL', name: 'Principal', description: null },
    { code: 'SCHOOL_ADMIN', name: 'School admin', description: null },
    { code: 'STAFF', name: 'Staff', description: null },
  ])
})

describe('StaffFormPage, hiring with a sign-in account', () => {
  it('offers every role the server may grant, Principal and Office clerk included', async () => {
    renderAt('/staff/new')
    await userEvent.click(await screen.findByRole('checkbox', { name: 'Create a sign-in account for this person' }))

    const role = await screen.findByRole('combobox', { name: /^Role/ })
    expect(within(role).getAllByRole('option').map((o) => (o as HTMLOptionElement).value).sort())
      .toEqual(['ACCOUNTANT', 'OFFICE_CLERK', 'PRINCIPAL', 'SCHOOL_ADMIN', 'STAFF', 'TEACHER'])
    expect(within(role).getByRole('option', { name: 'Office clerk' })).toBeInTheDocument()
    expect(within(role).getByRole('option', { name: 'Principal' })).toBeInTheDocument()
  })
})

describe('StaffFormPage, blood group', () => {
  it('the blood group, for the staff ID card, is sent with the rest, without spaces', async () => {
    const user = userEvent.setup()
    vi.mocked(staffApi.hireStaff).mockResolvedValue({ id: 'sf-1' } as never)
    renderAt('/staff/new')
    await user.type(await screen.findByLabelText(/^First name/), 'Lakshmi')
    await user.type(screen.getByLabelText(/^Last name/), 'Narayanan')
    await user.selectOptions(screen.getByLabelText(/^Gender/), 'FEMALE')
    await user.type(screen.getByLabelText(/^Phone/), '98450 12345')
    await user.type(screen.getByLabelText(/^Designation/), 'Senior Teacher')
    await user.type(screen.getByLabelText(/^Joining date/), '2019-06-01')
    const blood = screen.getByLabelText('Blood group')
    expect(blood).toHaveAccessibleDescription('Printed on the staff ID card.')
    await user.type(blood, ' B+ ')
    await user.click(screen.getByRole('button', { name: 'Save and continue' }))

    expect(staffApi.hireStaff).toHaveBeenCalledWith(expect.objectContaining({ designation: 'Senior Teacher', bloodGroup: 'B+' }))
    // With neither documents nor classes to set for this reader, it goes straight to Done.
    expect(await screen.findByText('Done page', {}, { timeout: 5_000 })).toBeInTheDocument()
  }, 20_000)
})
