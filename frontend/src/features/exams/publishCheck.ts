import { useQueryClient } from '@tanstack/react-query'
import { fetchExamSchedules } from '@/api/endpoints/exams'
import type { ExamScheduleResponse } from '@/api/types'
import { useConfirm } from '@/components/ui/ConfirmProvider'

/**
 * The short check shown before publishing (owner, 2026-11-01): which papers still have students with neither a
 * mark nor an absent entry, or that every paper has its marks. Absent students are not missing.
 */
export function publishCheck(papers: ExamScheduleResponse[]): string {
  const missing = papers.filter((p) => p.studentsMissing > 0)
  if (papers.length === 0) return 'This exam has no papers yet.'
  if (missing.length === 0) return 'All papers have marks.'
  return missing
    .map((p) => `${p.subjectName} (${p.className}): ${p.studentsMissing} ${p.studentsMissing === 1 ? 'student' : 'students'} missing.`)
    .join(' ')
}

/**
 * One confirm before publishing, on the Exams and Results pages alike: the check, then what publishing does.
 * Publishing is still allowed with marks missing, once confirmed. Resolves true to go ahead.
 */
export function useConfirmPublish() {
  const confirm = useConfirm()
  const queryClient = useQueryClient()
  return async (exam: { id: string; name: string }) => {
    let check: string
    try {
      const papers = await queryClient.fetchQuery({
        queryKey: ['exams', exam.id, 'schedules'],
        queryFn: () => fetchExamSchedules(exam.id),
        staleTime: 0,
      })
      check = publishCheck(papers)
    } catch {
      check = 'Could not check the papers for missing marks.'
    }
    return confirm({
      title: `Publish ${exam.name}?`,
      description:
        `${check} Once published, parents and students will see the results, and marks become read-only. ` +
        'This cannot be undone.',
      confirmLabel: 'Publish results',
    })
  }
}
