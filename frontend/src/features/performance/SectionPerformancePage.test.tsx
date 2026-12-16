import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/performance'
import { SectionPerformancePage } from './SectionPerformancePage'

vi.mock('@/api/endpoints/performance', () => ({ fetchSectionPerformance: vi.fn() }))

const view: api.SectionView = {
  sectionId: 'a', className: 'Grade 5', sectionName: 'A', yearName: '2026-2027', from: '2026-04-01', to: '2026-12-16', minimum: '75.00',
  exams: [
    { examId: 'hy', examName: 'Half-Yearly', startDate: '2026-09-01', papers: [
      { subjectId: 'm', subjectName: 'Mathematics', maxMarks: '100.00', passingMarks: '40.00' },
      { subjectId: 's', subjectName: 'Science', maxMarks: '100.00', passingMarks: '40.00' }] },
    { examId: 'fin', examName: 'Final', startDate: '2026-11-02', papers: [
      { subjectId: 'm', subjectName: 'Mathematics', maxMarks: '100.00', passingMarks: '40.00' },
      { subjectId: 's', subjectName: 'Science', maxMarks: '100.00', passingMarks: '40.00' }] },
  ],
  students: [
    { studentId: 'c', name: 'Chitra Pupil', admissionNumber: 'ADM-3', attendance: '25.00', belowMinimum: true, exams: [
      { examId: 'hy', percentage: '60.00', complete: true, marks: [{ subjectId: 'm', marks: '60.00', absent: false, passed: true }, { subjectId: 's', marks: '60.00', absent: false, passed: true }] },
      { examId: 'fin', percentage: '50.00', complete: true, marks: [{ subjectId: 'm', marks: '30.00', absent: false, passed: false }, { subjectId: 's', marks: '70.00', absent: false, passed: true }] },
    ] },
    { studentId: 'd', name: 'Deepa Pupil', admissionNumber: 'ADM-4', attendance: '100.00', belowMinimum: false, exams: [
      { examId: 'hy', percentage: '70.00', complete: true, marks: [] },
      { examId: 'fin', percentage: '70.00', complete: false, marks: [{ subjectId: 'm', absent: true, passed: null }, { subjectId: 's', marks: '70.00', absent: false, passed: true }] },
    ] },
  ],
  needsAttention: [{ studentId: 'c', name: 'Chitra Pupil', reasons: [
    'Attendance 25.00%, below the minimum of 75%', 'Below the pass mark in Mathematics in Final'] }],
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/performance/sections/a']}>
        <Routes><Route path="/performance/sections/:id" element={<SectionPerformancePage />} /></Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchSectionPerformance).mockResolvedValue(view)
})

/* Owner, 2026-12-16, step P3: one class; marks subject by subject; needs attention as facts. */
describe('One class', () => {
  it('lists who needs attention, with the reasons as facts', async () => {
    show()
    const list = await screen.findByRole('list', { name: 'Needs attention' })
    expect(within(list).getByText('Chitra Pupil')).toBeInTheDocument()
    expect(within(list).getByText('Attendance 25.00%, below the minimum of 75%')).toBeInTheDocument()
    expect(within(list).getByText('Below the pass mark in Mathematics in Final')).toBeInTheDocument()
    expect(within(list).queryByText('Deepa Pupil')).toBeNull()
    expect(screen.queryByRole('columnheader', { name: /rank/i })).toBeNull()
  })

  it('a student opens to their marks subject by subject; Absent shows as Absent, never a fail', async () => {
    const user = userEvent.setup()
    show()
    await user.click(await screen.findByRole('button', { name: 'Marks of Chitra Pupil' }))
    const chitra = screen.getByRole('region', { name: 'Marks of Chitra Pupil by subject' })
    expect(within(chitra).getByText('30.00 / 100.00 · below the pass mark')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Marks of Deepa Pupil' }))
    const deepa = screen.getByRole('region', { name: 'Marks of Deepa Pupil by subject' })
    expect(within(deepa).getByText('Absent')).toBeInTheDocument()
    expect(within(deepa).queryByText(/below the pass mark/)).toBeNull()
  })
})
