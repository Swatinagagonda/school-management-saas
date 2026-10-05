import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { fetchExamPrintSettings, updateExamPrintSettings } from '@/api/endpoints/examPrints'
import type { ExamPrintSettings } from '@/api/types'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useToast } from '@/components/ui/ToastProvider'

/**
 * Whether printed marksheets carry each student's position. Off by default
 * (owner decision): some schools, following CBSE guidance, do not rank on
 * report cards. The tabulation sheet always shows positions; it is for staff.
 */
export function MarksheetSettingsCard() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const query = useQuery({ queryKey: ['exam-prints', 'settings'], queryFn: fetchExamPrintSettings })
  const key = ['exam-prints', 'settings']
  // The box ticks at once; if saving fails it goes back, and says so.
  const save = useMutation({
    mutationFn: updateExamPrintSettings,
    onMutate: async (next: ExamPrintSettings) => {
      // A re-fetch already on its way (the window regaining focus) would
      // otherwise land after the tick and put the old value back.
      await queryClient.cancelQueries({ queryKey: key })
      const before = queryClient.getQueryData<ExamPrintSettings>(key)
      queryClient.setQueryData(key, next)
      return { before }
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(key, saved)
      toast.success(saved.showPositionOnMarksheet ? 'Marksheets will show the position.' : 'Marksheets will not show the position.')
    },
    onError: (_error, _next, context) => {
      queryClient.setQueryData(key, context?.before)
      toast.error('The setting could not be saved. Try again.')
    },
  })

  return (
    <Card className="mt-6">
      <CardHeader title="Marksheets" description="How printed report cards look." />
      <CardBody>
        <label className="flex items-start gap-3 text-sm">
          <input
            type="checkbox"
            className="mt-0.5 size-4 rounded border-ink-300"
            checked={query.data?.showPositionOnMarksheet ?? false}
            disabled={!query.data}
            onChange={(e) => save.mutate({ showPositionOnMarksheet: e.target.checked })}
          />
          <span>
            <span className="font-medium text-ink-900">Show each student's position on marksheets</span>
            <span className="block text-xs text-ink-500">
              Off by default. The tabulation sheet always lists positions and the top three, for staff.
            </span>
          </span>
        </label>
      </CardBody>
    </Card>
  )
}
