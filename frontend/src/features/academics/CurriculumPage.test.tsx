import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as staffApi from '@/api/endpoints/staff'
import type { SchoolClassResponse, TeacherAssignmentResponse } from '@/api/types'
import { CurriculumPage } from './CurriculumPage'

vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => true }) }))
vi.mock('@/api/endpoints/academics', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/academics')>()),
  fetchClasses: vi.fn(),
  fetchCurriculum: vi.fn(),
  fetchSubjects: vi.fn(),
  fetchSectionAssignments: vi.fn(),
  assignTeacher: vi.fn(),
}))
vi.mock('@/api/endpoints/staff', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/staff')>()),
  fetchTeachers: vi.fn(),
}))

const section = (id: string, name: string) => ({ id, name, displayName: `Grade 5 - ${name}`, classId: 'c5', className: 'Grade 5', occupied: 0, classTeacherId: null, classTeacherName: null })
const gradeFive = (sections: ReturnType<typeof section>[]) =>
  ({ id: 'c5', name: 'Grade 5', numericLevel: 5, displayOrder: 5, totalStudents: 0, sections }) as unknown as SchoolClassResponse
const assignment = (id: string, sectionId: string, subject: string, teacher: string): TeacherAssignmentResponse => ({
  id, staffId: `t-${teacher}`, teacherName: teacher, employeeNumber: `EMP-${id}`, sectionId, sectionName: sectionId,
  subjectId: subject, subjectName: subject, subjectCode: subject, sessionName: '2026-2027',
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/academics/classes/c5/curriculum']}>
        <Routes>
          <Route path="/academics/classes/:id/curriculum" element={<CurriculumPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(academicsApi.fetchCurriculum).mockResolvedValue([{ subjectId: 'Maths', subjectName: 'Maths' }] as never)
  vi.mocked(academicsApi.fetchSubjects).mockResolvedValue([])
  vi.mocked(staffApi.fetchTeachers).mockResolvedValue([{ id: 't1', fullName: 'Kavitha Rao' }] as never)
  vi.mocked(academicsApi.assignTeacher).mockResolvedValue({} as never)
})

describe('The Teachers box on a class\'s subjects page', () => {
  it('chooses the only section for you, says so, and assigns to it', async () => {
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([gradeFive([section('s-a', 'A')])])
    vi.mocked(academicsApi.fetchSectionAssignments).mockResolvedValue([])
    const user = userEvent.setup()
    renderPage()

    expect(await screen.findByTestId('section-chosen')).toHaveTextContent('Grade 5 has one section, so it is chosen for you.')
    expect(screen.getByLabelText('Section')).toHaveValue('s-a')
    const subject = document.getElementById('assignSubject') as HTMLSelectElement
    await within(subject).findByRole('option', { name: 'Maths' })
    await user.selectOptions(subject, 'Maths')
    await user.selectOptions(screen.getByLabelText('Teacher'), await screen.findByRole('option', { name: 'Kavitha Rao' }))
    await user.click(screen.getByRole('button', { name: 'Assign' }))
    expect(academicsApi.assignTeacher).toHaveBeenCalledWith({ staffId: 't1', sectionId: 's-a', subjectId: 'Maths' })
  }, 20_000)

  it('shows every section\'s teachers without choosing a section, and chooses none when there are several', async () => {
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([gradeFive([section('s-a', 'A'), section('s-b', 'B')])])
    vi.mocked(academicsApi.fetchSectionAssignments).mockImplementation(async (id: string) =>
      id === 's-a' ? [assignment('1', 's-a', 'Maths', 'Kavitha Rao')] : [])
    renderPage()

    const groups = await screen.findAllByTestId('section-assignments')
    expect(groups).toHaveLength(2)
    expect(await within(groups[0]!).findByText('Maths — Kavitha Rao')).toBeInTheDocument()
    expect(await within(groups[1]!).findByText('Nobody is assigned to this section yet.')).toBeInTheDocument()
    expect(screen.getByLabelText('Section')).toHaveValue('')
    expect(screen.queryByTestId('section-chosen')).not.toBeInTheDocument()
  })
})
