import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchRemarks, saveRemark } from '@/api/endpoints/exams'
import type { RemarkRow, RemarksSheet } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useSaved } from '@/lib/useSaved'

const MAX = 600

/**
 * The class teacher's remark for each student in this exam (owner,
 * 2026-11-07), printed on the marksheet. The class teacher (or whoever
 * manages exams) writes them and presses Save.
 */
export function ClassTeacherRemarksCard({ examId, sectionId }: { examId: string; sectionId: string }) {
  const query = useQuery({
    queryKey: ['exams', 'remarks', examId, sectionId],
    queryFn: () => fetchRemarks(examId, sectionId),
  })

  if (query.isPending) return <Skeleton className="mt-6 h-40 w-full" />
  if (query.isError) {
    return (
      <div className="mt-6">
        <ErrorState message="The remarks could not be loaded." onRetry={() => void query.refetch()} />
      </div>
    )
  }
  const sheet = query.data
  const written = sheet.rows.filter((r) => r.remark).length
  if (!sheet.canEdit && written === 0) return null

  return (
    <Card className="mt-6">
      <CardHeader
        title="Class teacher's remarks"
        description={sheet.canEdit
          ? `Printed on each marksheet. ${written} of ${sheet.rows.length} written.`
          : `Printed on each marksheet${sheet.classTeacher ? `, written by ${sheet.classTeacher}` : ''}.`}
      />
      <CardBody className="p-0">
        <ul className="divide-y divide-ink-200">
          {sheet.rows.map((row) => (
            <li key={row.studentId} className="px-4 py-3 sm:px-6">
              {sheet.canEdit ? (
                <RemarkEditor examId={examId} sectionId={sectionId} row={row} />
              ) : (
                <>
                  <p className="text-sm font-medium text-ink-900">{row.studentName}</p>
                  <p className="mt-0.5 whitespace-pre-line text-sm text-ink-700">{row.remark ?? '—'}</p>
                </>
              )}
            </li>
          ))}
        </ul>
      </CardBody>
    </Card>
  )
}

function RemarkEditor({ examId, sectionId, row }: {
  examId: string
  sectionId: string
  row: RemarkRow
}) {
  const queryClient = useQueryClient()
  const [text, setText] = useState<string | null>(null)
  const value = text ?? row.remark ?? ''
  const changed = text != null && text.trim() !== (row.remark ?? '')
  const button = useSaved()
  const save = useMutation({
    mutationFn: () => saveRemark(examId, row.studentId, value.trim()),
    onSuccess: (saved) => {
      queryClient.setQueryData<RemarksSheet>(['exams', 'remarks', examId, sectionId], (sheet) => sheet && {
        ...sheet,
        rows: sheet.rows.map((r) => (r.studentId === saved.studentId ? saved : r)),
      })
      setText(null)
      button.markSaved()
    },
  })
  const id = `remark-${row.studentId}`
  const error = save.error

  return (
    <div>
      <label htmlFor={id} className="text-sm font-medium text-ink-900">
        {row.rollNumber && <span className="mr-1.5 text-ink-500">{row.rollNumber}.</span>}
        {row.studentName}
      </label>
      <textarea id={id} rows={3} maxLength={MAX} className={`${fieldStyles} mt-1.5`} value={value}
        placeholder="Write a short remark for the marksheet" onChange={(e) => setText(e.target.value)} />
      {error && (
        <p role="alert" className="mt-1 text-sm text-danger-700">
          {error instanceof ApiError ? error.message : 'That did not work. Try again.'}
        </p>
      )}
      <div className="mt-1.5 flex justify-end">
        <Button type="button" size="sm" isLoading={save.isPending} saved={button.saved} disabled={!changed}
          aria-label={`Save remark for ${row.studentName}`} onClick={() => save.mutate()}>
          Save
        </Button>
      </div>
    </div>
  )
}
