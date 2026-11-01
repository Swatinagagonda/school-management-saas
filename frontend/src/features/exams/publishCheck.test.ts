import { describe, expect, it } from 'vitest'
import type { ExamScheduleResponse } from '@/api/types'
import { publishCheck } from './publishCheck'

const paper = (subjectName: string, studentsMissing: number): ExamScheduleResponse => ({
  id: subjectName, classId: 'c5', className: 'Grade 5', subjectId: subjectName, subjectName, subjectCode: subjectName,
  examDate: '2026-12-07', startTime: null, endTime: null, maxMarks: '100.00', passingMarks: '33.00', room: null,
  marksEntered: 40 - studentsMissing, studentsMissing,
})

describe('The check before publishing', () => {
  it('says all papers have marks when none is missing a student (absent students are not missing)', () => {
    expect(publishCheck([paper('Maths', 0), paper('English', 0)])).toBe('All papers have marks.')
  })

  it('names each paper still missing students', () => {
    expect(publishCheck([paper('Maths', 3), paper('English', 0), paper('Science', 1)])).toBe(
      'Maths (Grade 5): 3 students missing. Science (Grade 5): 1 student missing.',
    )
  })
})
