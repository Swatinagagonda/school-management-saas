import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/performance'
import { SubjectPerformancePage } from './SubjectPerformancePage'

vi.mock('@/api/endpoints/performance', () => ({ fetchSubjectPerformance: vi.fn() }))

const view: api.SubjectView = {
  sectionId: 'a', className: 'Grade 5', sectionName: 'A', subjectId: 'm', subjectName: 'Mathematics', yearName: '2026-2027',
  exams: [{ examId: 'hy', examName: 'Half-Yearly', maxMarks: '100.00', passingMarks: '40.00', average: '60.00', marked: 2, absent: 1 }],
  students: [
    { studentId: '1', name: 'Asha Pupil', admissionNumber: 'ADM-1', marks: [{ subjectId: 'm', marks: '90.00', absent: false, passed: true }] },
    { studentId: '2', name: 'Bala Pupil', admissionNumber: 'ADM-2', marks: [{ subjectId: 'm', marks: '30.00', absent: false, passed: false }] },
    { studentId: '3', name: 'Chitra Pupil', admissionNumber: 'ADM-3', marks: [{ subjectId: 'm', absent: true, passed: null }] },
  ],
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchSubjectPerformance).mockResolvedValue(view)
})

/* Owner, 2026-12-16, step P4: a subject teacher's own subject only; no overall figures; Absent is not a fail. */
describe('One subject in one class', () => {
  it("each student's mark and the class average in that subject; Absent shown as Absent", async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/performance/sections/a/subjects/m']}>
          <Routes><Route path="/performance/sections/:sectionId/subjects/:subjectId" element={<SubjectPerformancePage />} /></Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )
    expect(await screen.findByText('Mathematics, Grade 5 – A')).toBeInTheDocument()
    expect(api.fetchSubjectPerformance).toHaveBeenCalledWith('a', 'm')
    expect(screen.getByText('out of 100.00; class average 60.00%')).toBeInTheDocument()
    expect(within(screen.getByText('Bala Pupil').closest('tr')!).getByText('30.00 (below the pass mark)')).toBeInTheDocument()
    expect(within(screen.getByText('Chitra Pupil').closest('tr')!).getByText('Absent')).toBeInTheDocument()
    expect(screen.queryByRole('columnheader', { name: /rank/i })).toBeNull()
  })
})
