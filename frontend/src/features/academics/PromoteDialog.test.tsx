import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as examsApi from '@/api/endpoints/exams'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import type { EnrollmentResponse, SchoolClassResponse, SectionResponse } from '@/api/types'
import { PromoteDialog } from './PromoteDialog'

vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn(), promoteWithChoices: vi.fn() }))
vi.mock('@/api/endpoints/exams', () => ({ fetchExams: vi.fn(), fetchClassResults: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchSessions: vi.fn() }))

const FIVE_A = {
  id: 'c5-A', name: 'A', displayName: 'Class 5 - A', classId: 'c5', className: 'Class 5',
  occupied: 3, classTeacherId: null, classTeacherName: null,
} as SectionResponse

function klass(id: string, name: string, level: number, sections: string[]): SchoolClassResponse {
  return {
    id, name, numericLevel: level, displayOrder: level, campusId: null, campusName: null, totalStudents: 0,
    sections: sections.map((s) => ({ id: `${id}-${s}`, name: s, displayName: `${name} - ${s}` })) as SchoolClassResponse['sections'],
  }
}

function enrolment(studentId: string, name: string): EnrollmentResponse {
  return {
    id: `e-${studentId}`, studentId, admissionNumber: `ADM-${studentId}`, studentName: name,
    classId: 'c5', className: 'Class 5', sectionId: 'c5-A', sectionName: 'A', sessionName: '2026-27',
    rollNumber: null, enrolledOn: '2026-04-01', status: 'ENROLLED',
  }
}

const ROSTER = [enrolment('s1', 'Asha Rao'), enrolment('s2', 'Bala Das'), enrolment('s3', 'Chitra Iyer')]

function renderDialog() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <PromoteDialog open onClose={() => {}} section={FIVE_A} roster={ROSTER} />
    </QueryClientProvider>,
  )
}

const row = (name: string) => screen.getAllByTestId('promote-row').find((r) => r.textContent?.includes(name))!

describe('PromoteDialog', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(schoolApi.fetchSessions).mockResolvedValue([
      { id: 'y1', name: '2026-27', startDate: '2026-04-01', endDate: '2027-03-31', current: true },
      { id: 'y2', name: '2027-28', startDate: '2027-04-01', endDate: '2028-03-31', current: false },
      { id: 'y0', name: '2025-26', startDate: '2025-04-01', endDate: '2026-03-31', current: false },
    ])
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([klass('c5', 'Class 5', 5, ['A', 'B']), klass('c6', 'Class 6', 6, ['B', 'A'])])
    vi.mocked(examsApi.fetchExams).mockResolvedValue([
      { id: 'x1', name: 'Annual', startDate: '2027-02-01', published: true },
    ] as never)
    vi.mocked(examsApi.fetchClassResults).mockResolvedValue({
      results: [
        { studentId: 's1', outcome: 'PASS' },
        { studentId: 's2', outcome: 'FAIL' },
        { studentId: 's3', outcome: 'PASS' },
      ],
    } as never)
    vi.mocked(academicsApi.promoteWithChoices).mockResolvedValue({ toSessionName: '2027-28', movedUp: 1, kept: 1, passedOut: 0, skipped: [] })
  })

  it('suggests from the result: passed moves up, not passed stays; anyone can be changed; roll numbers by name', async () => {
    const user = userEvent.setup()
    renderDialog()

    // Only later sessions are offered; the latest published exam suggests.
    await waitFor(() => expect(screen.getByLabelText('Into session')).toHaveValue('y2'))
    expect(screen.queryByRole('option', { name: '2025-26' })).not.toBeInTheDocument()
    await waitFor(() => expect(within(row('Bala Das')).getByLabelText('Next year for Bala Das')).toHaveValue('KEEP'))
    expect(within(row('Asha Rao')).getByLabelText('Next year for Asha Rao')).toHaveValue('MOVE_UP')
    expect(within(row('Asha Rao')).getByLabelText('Section for Asha Rao')).toHaveValue('c6-A')
    expect(within(row('Bala Das')).getByLabelText('Section for Bala Das')).toHaveValue('c5-A')
    expect(within(row('Asha Rao')).getByLabelText('New roll number for Asha Rao')).toHaveValue('1')
    expect(within(row('Chitra Iyer')).getByLabelText('New roll number for Chitra Iyer')).toHaveValue('2')

    // By hand: Chitra is not placed yet; Asha's roll number is changed.
    await user.selectOptions(within(row('Chitra Iyer')).getByLabelText('Next year for Chitra Iyer'), 'NONE')
    await user.clear(within(row('Asha Rao')).getByLabelText('New roll number for Asha Rao'))
    await user.type(within(row('Asha Rao')).getByLabelText('New roll number for Asha Rao'), '5')
    await user.click(screen.getByRole('button', { name: 'Promote' }))

    await waitFor(() => expect(academicsApi.promoteWithChoices).toHaveBeenCalled())
    expect(vi.mocked(academicsApi.promoteWithChoices).mock.calls[0]![0]).toEqual({
      fromSectionId: 'c5-A',
      toSessionId: 'y2',
      choices: [
        { studentId: 's1', action: 'MOVE_UP', toSectionId: 'c6-A', rollNumber: '5' },
        { studentId: 's2', action: 'KEEP', toSectionId: 'c5-A', rollNumber: '1' },
      ],
    })
    expect(await screen.findByText('1 moved up, 1 kept in Class 5 for 2027-28.')).toBeInTheDocument()
  })

  it('with no published result (like LKG), everyone starts on Move up', async () => {
    vi.mocked(examsApi.fetchExams).mockResolvedValue([])
    renderDialog()
    expect(await screen.findByTestId('promote-note')).toHaveTextContent('No published result for Class 5 - A, so everyone starts on Move up')
    await waitFor(() => expect(within(row('Bala Das')).getByLabelText('Next year for Bala Das')).toHaveValue('MOVE_UP'))
  })

  it('in the top class, students who passed are marked Passed out', async () => {
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([klass('c5', 'Class 5', 5, ['A'])])
    renderDialog()
    await waitFor(() => expect(within(row('Asha Rao')).getByLabelText('Next year for Asha Rao')).toHaveValue('PASS_OUT'))
    expect(screen.getByTestId('promote-note')).toHaveTextContent('This is the top class')
    await waitFor(() => expect(within(row('Bala Das')).getByLabelText('Next year for Bala Das')).toHaveValue('KEEP'))
  })
})
