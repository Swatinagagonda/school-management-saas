import { apiClient } from '@/api/client'

/** One subject of a published exam in one class; Absent or no mark yet is left out, never a zero. */
export interface SubjectAverage { subjectId: string; subjectName: string; average?: string | null; marked: number; absent: number }

/** One published exam's class average, as on the results page, and each subject's. */
export interface ExamAverage { examId: string; examName: string; average: string; subjects: SubjectAverage[] }

/** One class section this school year: facts only, never a ranking. */
export interface SectionRow {
  sectionId: string
  className: string
  sectionName: string
  students: number
  /** Weighted attendance percentage; null when no days are marked yet. */
  attendance?: string | null
  belowMinimum: number
  exams: ExamAverage[]
}

export interface SchoolView { yearName: string; from: string; to: string; minimum: string; sections: SectionRow[] }

/** The whole school by class (principal, or an admin the principal allows). */
export async function fetchSchoolPerformance(): Promise<SchoolView> {
  const { data } = await apiClient.get<SchoolView>('/performance/school')
  return data
}
