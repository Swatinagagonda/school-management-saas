import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as staffApi from '@/api/endpoints/staff'
import { StaffFormPage } from './StaffFormPage'

vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))
vi.mock('@/api/endpoints/staff', () => ({
  fetchGrantableRoles: vi.fn(),
  fetchStaffMember: vi.fn(),
  hireStaff: vi.fn(),
  updateStaff: vi.fn(),
}))

function renderAt(path: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/staff/new" element={<StaffFormPage />} />
        </Routes>
      </MemoryRouter>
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
