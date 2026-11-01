import { useQuery } from '@tanstack/react-query'
import { fetchMyPapers } from '@/api/endpoints/exams'
import type { PaperToMark } from '@/api/types'

/**
 * The signed-in teacher's own papers still taking marks. Under the 'exams' key, so saving marks (which
 * refreshes 'exams') updates the counts here and on the dashboard at once.
 */
export function usePapersToMark(enabled: boolean) {
  return useQuery({ queryKey: ['exams', 'my-papers'], queryFn: fetchMyPapers, enabled, staleTime: 0 })
}

/** Opens a paper on the marks page with its exam, paper and section already chosen. */
export function marksLink(paper: PaperToMark) {
  const params = new URLSearchParams({ examId: paper.examId, scheduleId: paper.scheduleId, sectionId: paper.sectionId })
  return `/exams/marks?${params.toString()}`
}
