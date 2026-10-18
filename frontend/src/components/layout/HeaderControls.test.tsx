import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import * as staffApi from '@/api/endpoints/staff'
import * as studentsApi from '@/api/endpoints/students'
import type { AcademicSession, PageResponse, StaffSummary, StudentSummary } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { GlobalSearch } from './GlobalSearch'
import { HeaderSessionPicker } from './HeaderScopePickers'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { id: 'u-1', permissions: auth.permissions },
    can: (p: string) => auth.permissions.includes(p),
  }),
}))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn() }))
vi.mock('@/api/endpoints/staff', () => ({ fetchStaff: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchSessions: vi.fn(), setCurrentSession: vi.fn() }))

function page<T>(content: T[]): PageResponse<T> {
  return { content, page: 0, size: 8, totalElements: content.length, totalPages: 1, first: true, last: true }
}

const ASHA = {
  id: 's-1', admissionNumber: 'ADM-0007', firstName: 'Asha', lastName: 'Rao', fullName: 'Asha Rao',
  gender: 'FEMALE', dateOfBirth: '2016-06-15', age: 10, status: 'ACTIVE',
  primaryGuardianName: 'Ravi Rao', primaryGuardianPhone: '+91 98450 12345',
} as StudentSummary

const PRIYA = {
  id: 't-1', employeeNumber: 'EMP-0003', firstName: 'Priya', lastName: 'Nair', fullName: 'Priya Nair',
  designation: 'Class teacher', staffType: 'TEACHING', status: 'ACTIVE',
  phone: '+91 98450 12399', hasLogin: true,
} as StaffSummary

function renderAt(ui: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(
    [
      { path: '/', element: ui },
      { path: '/students/:id', element: <p>Profile page</p> },
      { path: '/staff/:id', element: <p>Staff profile page</p> },
    ],
    { initialEntries: ['/'] },
  )
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <RouterProvider router={router} />
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

describe('GlobalSearch', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    auth.permissions = ['student:read', 'staff:read']
  })

  it('finds a student by a parent phone and opens the profile with Enter', async () => {
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue(page([ASHA]))
    vi.mocked(staffApi.fetchStaff).mockResolvedValue(page<StaffSummary>([]))
    renderAt(<GlobalSearch />)

    await userEvent.type(screen.getByRole('combobox'), '98450')
    expect(await screen.findByRole('option', { name: /Asha Rao/ }, { timeout: 3000 })).toBeInTheDocument()
    expect(studentsApi.fetchStudents).toHaveBeenCalledWith(expect.objectContaining({ search: '98450' }))

    await userEvent.keyboard('{Enter}')
    expect(await screen.findByText('Profile page')).toBeInTheDocument()
  })

  it('finds a member of staff and opens the staff profile', async () => {
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue(page<StudentSummary>([]))
    vi.mocked(staffApi.fetchStaff).mockResolvedValue(page([PRIYA]))
    renderAt(<GlobalSearch />)

    await userEvent.type(screen.getByRole('combobox'), 'Priya')
    const match = await screen.findByRole('option', { name: /Priya Nair/ }, { timeout: 3000 })
    expect(match).toBeInTheDocument()
    expect(staffApi.fetchStaff).toHaveBeenCalledWith(expect.objectContaining({ search: 'Priya' }))

    await userEvent.click(match)
    expect(await screen.findByText('Staff profile page')).toBeInTheDocument()
  })

  it('shows both kinds under their own headings', async () => {
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue(page([ASHA]))
    vi.mocked(staffApi.fetchStaff).mockResolvedValue(page([PRIYA]))
    renderAt(<GlobalSearch />)

    await userEvent.type(screen.getByRole('combobox'), 'Ra')
    expect(await screen.findByRole('option', { name: /Asha Rao/ }, { timeout: 3000 })).toBeInTheDocument()
    expect(screen.getByText('Students')).toBeInTheDocument()
    expect(screen.getByText('Teachers & staff')).toBeInTheDocument()
  })

  it('never searches staff for someone who may not read them', async () => {
    auth.permissions = ['student:read']
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue(page([ASHA]))
    renderAt(<GlobalSearch />)

    await userEvent.type(screen.getByRole('combobox'), 'Priya')
    expect(await screen.findByRole('option', { name: /Asha Rao/ }, { timeout: 3000 })).toBeInTheDocument()
    expect(staffApi.fetchStaff).not.toHaveBeenCalled()
    // The box must not offer what this person cannot be shown.
    expect(screen.getByRole('combobox')).toHaveAttribute('placeholder', 'Search students')
  })

  it('does not search on a single character', async () => {
    renderAt(<GlobalSearch />)
    await userEvent.type(screen.getByRole('combobox'), 'A')
    await new Promise((r) => setTimeout(r, 400))
    expect(studentsApi.fetchStudents).not.toHaveBeenCalled()
    expect(staffApi.fetchStaff).not.toHaveBeenCalled()
  })
})

const SESSIONS: AcademicSession[] = [
  { id: 'y1', name: '2025-26', startDate: '2025-04-01', endDate: '2026-03-31', current: false },
  { id: 'y2', name: '2026-27', startDate: '2026-04-01', endDate: '2027-03-31', current: true },
]

describe('HeaderSessionPicker', () => {
  beforeEach(() => vi.resetAllMocks())

  it('shows the current session to anyone who can read academics, with no way to change it', async () => {
    auth.permissions = ['academics:read']
    vi.mocked(schoolApi.fetchSessions).mockResolvedValue(SESSIONS)
    renderAt(<HeaderSessionPicker />)

    expect(await screen.findByText('2026-27')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /academic session/i })).not.toBeInTheDocument()
  })

  it('lets an academics manager switch, only after confirming', async () => {
    auth.permissions = ['academics:read', 'academics:manage']
    vi.mocked(schoolApi.fetchSessions).mockResolvedValue(SESSIONS)
    vi.mocked(schoolApi.setCurrentSession).mockResolvedValue({ ...SESSIONS[0]!, current: true })
    renderAt(<HeaderSessionPicker />)

    await userEvent.click(await screen.findByRole('button', { name: /academic session/i }))
    await userEvent.click(screen.getByRole('menuitem', { name: '2025-26' }))
    expect(await screen.findByText('Make 2025-26 the current session?')).toBeInTheDocument()
    expect(schoolApi.setCurrentSession).not.toHaveBeenCalled()

    await userEvent.click(screen.getByRole('button', { name: 'Switch to 2025-26' }))
    await waitFor(() => expect(schoolApi.setCurrentSession).toHaveBeenCalledWith('y1', expect.anything()))
  })
})
