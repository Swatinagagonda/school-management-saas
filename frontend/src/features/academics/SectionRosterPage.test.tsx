import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as studentsApi from '@/api/endpoints/students'
import type { EnrollmentResponse, SectionResponse } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { SectionRosterPage } from './SectionRosterPage'

vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => true }) }))
vi.mock('@/api/endpoints/academics', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/academics')>()),
  fetchRoster: vi.fn(),
  fetchClasses: vi.fn(),
  fetchSections: vi.fn(),
  enrolStudent: vi.fn(),
}))
vi.mock('@/api/endpoints/students', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/students')>()),
  fetchStudents: vi.fn(),
}))

const SECTION = {
  id: 's-a', name: 'A', displayName: 'Grade 5 - A', classId: 'c5', className: 'Grade 5', capacity: 40, occupied: 2,
  classTeacherId: null, classTeacherName: null,
} as SectionResponse
const placed = (id: string, name: string, roll: string | null): EnrollmentResponse => ({
  id: `e-${id}`, studentId: id, admissionNumber: `ADM-${id}`, studentName: name, classId: 'c5', className: 'Grade 5',
  sectionId: 's-a', sectionName: 'A', sessionName: '2026-2027', rollNumber: roll, enrolledOn: '2026-06-01', status: 'ENROLLED',
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={['/academics/sections/s-a']}>
            <Routes>
              <Route path="/academics/sections/:id" element={<SectionRosterPage />} />
            </Routes>
          </MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(academicsApi.fetchRoster).mockResolvedValue([placed('a', 'Asha Rao', '1'), placed('b', 'Bilal Khan', '7')])
  vi.mocked(academicsApi.fetchClasses).mockResolvedValue([])
  vi.mocked(academicsApi.fetchSections).mockResolvedValue([SECTION])
  vi.mocked(studentsApi.fetchStudents).mockResolvedValue({
    content: [{ id: 'd', fullName: 'Diya Rao', admissionNumber: 'ADM-d' }], totalElements: 1,
  } as never)
  vi.mocked(academicsApi.enrolStudent).mockResolvedValue({} as never)
})

describe('The class list\'s quick links', () => {
  it('opens this section\'s attendance, timetable and fee bills in one click', async () => {
    renderPage()
    const links = within(await screen.findByRole('navigation', { name: 'Grade 5 - A pages' }))
    expect(links.getByRole('link', { name: 'Attendance' })).toHaveAttribute('href', '/attendance/mark?sectionId=s-a')
    expect(links.getByRole('link', { name: 'Timetable' })).toHaveAttribute('href', '/timetable?sectionId=s-a')
    expect(links.getByRole('link', { name: 'Fees' })).toHaveAttribute('href', '/fees/invoices?classId=c5&sectionId=s-a')
  })
})

describe('The class list: roll numbers first, and a search box', () => {
  it('lists by roll number as numbers (2 before 10), students without one last, each row starting with the roll', async () => {
    vi.mocked(academicsApi.fetchRoster).mockResolvedValue([
      placed('x', 'Zara Ali', null), placed('t', 'Tara Das', '10'), placed('a', 'Asha Rao', '2'), placed('m', 'Meena Iyer', null),
    ])
    renderPage()
    const rows = await screen.findAllByRole('listitem')
    expect(rows.map((row) => row.textContent?.slice(0, 12))).toEqual([
      expect.stringMatching(/^2Asha Rao/), expect.stringMatching(/^10Tara Das/), expect.stringMatching(/^–Meena Iyer/), expect.stringMatching(/^–Zara Ali/),
    ])
    expect(within(rows[0]!).getByLabelText('Roll 2')).toBeInTheDocument()
  })

  it('finds by name, or by a roll number exactly', async () => {
    vi.mocked(academicsApi.fetchRoster).mockResolvedValue([placed('a', 'Asha Rao', '1'), placed('b', 'Bilal Khan', '7'), placed('c', 'Kavya Singh', '17')])
    const user = userEvent.setup()
    renderPage()
    const box = await screen.findByRole('searchbox', { name: 'Find a student by name or roll number' })
    await user.type(box, '7')
    expect(screen.getAllByRole('listitem').map((row) => row.textContent)).toEqual([expect.stringContaining('Bilal Khan')])
    expect(screen.getByText('1 of 3 students')).toBeInTheDocument()
    await user.clear(box)
    await user.type(box, 'kav')
    expect(screen.getAllByRole('listitem').map((row) => row.textContent)).toEqual([expect.stringContaining('Kavya Singh')])
    await user.clear(box)
    await user.type(box, 'nobody')
    expect(screen.getByText('No student matches “nobody”.')).toBeInTheDocument()
  })
})

describe('Adding a student who is in no class (a section\'s class list)', () => {
  it('starts folded under a small link, and asks for nothing until opened', async () => {
    renderPage()
    expect(await screen.findByRole('button', { name: "Add a student who isn't in any class" })).toBeInTheDocument()
    expect(screen.queryByLabelText('Student')).not.toBeInTheDocument()
    expect(studentsApi.fetchStudents).not.toHaveBeenCalled()
  })

  it('lists only students in no class this session, and fills in the next free roll number, still editable', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: "Add a student who isn't in any class" }))

    expect(studentsApi.fetchStudents).toHaveBeenCalledWith(expect.objectContaining({ unplaced: true, status: 'ACTIVE' }))
    const student = screen.getByLabelText('Student')
    expect(await within(student).findByRole('option', { name: 'Diya Rao (ADM-d)' })).toBeInTheDocument()
    expect(screen.getByLabelText('Roll number')).toHaveValue('8')
    expect(screen.getByTestId('roll-note')).toHaveTextContent('The next free number in this section')

    await user.clear(screen.getByLabelText('Roll number'))
    await user.type(screen.getByLabelText('Roll number'), '12')
    expect(screen.queryByTestId('roll-note')).not.toBeInTheDocument()
    await user.selectOptions(student, 'd')
    await user.click(screen.getByRole('button', { name: 'Enrol' }))
    expect(academicsApi.enrolStudent).toHaveBeenCalledWith({ studentId: 'd', sectionId: 's-a', rollNumber: '12' })
  })
})
