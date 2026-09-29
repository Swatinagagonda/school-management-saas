import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as schoolApi from '@/api/endpoints/schoolAdmin'
import type { EnrollmentResponse, SchoolClassResponse, SectionResponse } from '@/api/types'
import { PromoteDialog } from './PromoteDialog'

vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn(), promoteStudents: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchSessions: vi.fn() }))

const FIVE_A = {
  id: '5a', name: 'A', displayName: 'Class 5 - A', classId: 'c5', className: 'Class 5',
  occupied: 2, classTeacherId: null, classTeacherName: null,
} as SectionResponse

function klass(id: string, name: string, level: number, sections: string[]): SchoolClassResponse {
  return {
    id, name, numericLevel: level, displayOrder: level, campusId: null, campusName: null, totalStudents: 0,
    sections: sections.map((s) => ({ id: `${id}-${s}`, name: s })) as SchoolClassResponse['sections'],
  }
}

function enrolment(studentId: string, name: string): EnrollmentResponse {
  return {
    id: `e-${studentId}`, studentId, admissionNumber: `ADM-${studentId}`, studentName: name,
    classId: 'c5', className: 'Class 5', sectionId: '5a', sectionName: 'A', sessionName: '2026-27',
    rollNumber: null, enrolledOn: '2026-04-01', status: 'ENROLLED',
  }
}

describe('PromoteDialog', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(schoolApi.fetchSessions).mockResolvedValue([
      { id: 'y1', name: '2026-27', startDate: '2026-04-01', endDate: '2027-03-31', current: true },
      { id: 'y2', name: '2027-28', startDate: '2027-04-01', endDate: '2028-03-31', current: false },
      { id: 'y0', name: '2025-26', startDate: '2025-04-01', endDate: '2026-03-31', current: false },
    ])
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([
      klass('c5', 'Class 5', 5, ['A']),
      klass('c6', 'Class 6', 6, ['B', 'A']),
    ])
  })

  it('defaults to next year, the next class and the same section, and leaves out anyone unticked', async () => {
    vi.mocked(academicsApi.promoteStudents).mockResolvedValue({
      toSessionName: '2027-28', toSectionName: 'Class 6 - A', promoted: 1, skipped: [],
    })
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <PromoteDialog open onClose={() => {}} section={FIVE_A}
          roster={[enrolment('s1', 'Asha Rao'), enrolment('s2', 'Held Back')]} />
      </QueryClientProvider>,
    )

    // Only later sessions are offered.
    await waitFor(() => expect(screen.getByLabelText('Into session')).toHaveValue('y2'))
    expect(screen.queryByRole('option', { name: '2025-26' })).not.toBeInTheDocument()
    expect(screen.getByLabelText('Class')).toHaveValue('c6')
    expect(screen.getByLabelText('Section')).toHaveValue('c6-A')

    await userEvent.click(screen.getByRole('checkbox', { name: /Held Back/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Promote 1 student' }))

    await waitFor(() => expect(academicsApi.promoteStudents).toHaveBeenCalled())
    expect(vi.mocked(academicsApi.promoteStudents).mock.calls[0]![0]).toEqual({
      fromSectionId: '5a', toSessionId: 'y2', toSectionId: 'c6-A', studentIds: ['s1'],
    })
    expect(await screen.findByText('1 promoted to Class 6 - A, 2027-28')).toBeInTheDocument()
  })
})
