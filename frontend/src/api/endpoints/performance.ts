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

/** A class section someone may open: their own as class teacher, or any for the principal. */
export interface SectionRef { sectionId: string; className: string; sectionName: string }

export interface PaperHead { subjectId: string; subjectName: string; maxMarks?: string | null; passingMarks?: string | null }
export interface ExamHead { examId: string; examName: string; startDate: string; papers: PaperHead[] }
/** One student's mark in one paper; passed is null when there is no mark (absent or not entered). */
export interface Mark { subjectId: string; marks?: string | null; absent: boolean; passed?: boolean | null }
export interface StudentExam { examId: string; percentage?: string | null; complete: boolean; marks: Mark[] }
export interface StudentRow {
  studentId: string
  name: string
  admissionNumber: string
  attendance?: string | null
  belowMinimum: boolean
  exams: StudentExam[]
}
export interface Attention { studentId: string; name: string; reasons: string[] }
export interface SectionView {
  sectionId: string
  className: string
  sectionName: string
  yearName: string
  from: string
  to: string
  minimum: string
  exams: ExamHead[]
  students: StudentRow[]
  needsAttention: Attention[]
}

export async function fetchMySections(): Promise<SectionRef[]> {
  const { data } = await apiClient.get<SectionRef[]>('/performance/sections')
  return data
}

/** One class: each student's attendance and marks subject by subject, and who needs attention (P3). */
export async function fetchSectionPerformance(sectionId: string): Promise<SectionView> {
  const { data } = await apiClient.get<SectionView>(`/performance/sections/${encodeURIComponent(sectionId)}`)
  return data
}

/** A subject someone teaches in a class this year (P4). */
export interface SubjectRef { sectionId: string; className: string; sectionName: string; subjectId: string; subjectName: string }
export interface SubjectExam {
  examId: string
  examName: string
  maxMarks?: string | null
  passingMarks?: string | null
  average?: string | null
  marked: number
  absent: number
}
export interface SubjectStudent { studentId: string; name: string; admissionNumber: string; marks: Mark[] }
export interface SubjectView {
  sectionId: string
  className: string
  sectionName: string
  subjectId: string
  subjectName: string
  yearName: string
  exams: SubjectExam[]
  students: SubjectStudent[]
}

export async function fetchMySubjects(): Promise<SubjectRef[]> {
  const { data } = await apiClient.get<SubjectRef[]>('/performance/subjects')
  return data
}

/** One subject in one class: nothing about other subjects, and no overall figures (P4). */
export async function fetchSubjectPerformance(sectionId: string, subjectId: string): Promise<SubjectView> {
  const { data } = await apiClient.get<SubjectView>(
    `/performance/sections/${encodeURIComponent(sectionId)}/subjects/${encodeURIComponent(subjectId)}`)
  return data
}

/** One place on a class's leaderboard (L1), exactly as ranked on the results page. */
export interface LeaderEntry { rank: number; studentId: string; name: string; admissionNumber?: string | null; percentage: string }

/** A class's top 10 in its latest published exam this year (staff only); notPlaced: a paper marked Absent, no position. */
export interface ClassBoard {
  sectionId: string
  className: string
  sectionName: string
  examId?: string | null
  examName?: string | null
  top: LeaderEntry[]
  notPlaced: number
}

/** Staff only: every class for the principal, a class teacher's own class, nothing for anyone else. */
export async function fetchLeaderboard(): Promise<ClassBoard[]> {
  const { data } = await apiClient.get<ClassBoard[]>('/performance/leaderboard')
  return data
}
