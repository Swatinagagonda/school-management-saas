import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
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
  // The box shows the choice at once, in the same click, while it saves; if
  // saving fails it goes back to what is stored, and says so.
  const [choosing, setChoosing] = useState<boolean | null>(null)
  const save = useMutation({
    mutationFn: updateExamPrintSettings,
    onSuccess: (saved) => {
      queryClient.setQueryData<ExamPrintSettings>(key, saved)
      toast.success(saved.showPositionOnMarksheet ? 'Marksheets will show the position.' : 'Marksheets will not show the position.')
    },
    onError: () => toast.error('The setting could not be saved. Try again.'),
    onSettled: () => setChoosing(null),
  })
  const checked = choosing ?? query.data?.showPositionOnMarksheet ?? false

  return (
    <Card className="mt-6">
      <CardHeader title="Marksheets" description="How printed report cards look." />
      <CardBody>
        <label className="flex items-start gap-3 text-sm">
          <input
            type="checkbox"
            className="mt-0.5 size-4 rounded border-ink-300"
            checked={checked}
            disabled={!query.data}
            onChange={(e) => {
              setChoosing(e.target.checked)
              save.mutate({ showPositionOnMarksheet: e.target.checked })
            }}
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
