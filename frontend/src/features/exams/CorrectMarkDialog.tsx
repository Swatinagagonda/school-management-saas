import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { correctMark, fetchExamSchedules } from '@/api/endpoints/exams'
import type { MarkCorrectionEntry, StudentResultResponse } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { useSaved } from '@/lib/useSaved'

/** What a paper holds now, as the form lists it. */
function current(s: StudentResultResponse['subjects'][number]): string {
  if (s.absent) return 'Absent'
  return s.marksObtained ?? 'not entered'
}

/**
 * Correct one mark on a published exam: complete an Absent or unentered paper,
 * or change an entered mark. Needs a reason; the change is recorded and the
 * family told. Only offered to someone with marks:correct; the server checks.
 */
export function CorrectMarkDialog({
  examId,
  row,
  onClose,
}: {
  examId: string
  row: StudentResultResponse
  onClose: () => void
}) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const button = useSaved()
  const formId = useId()
  const [subjectId, setSubjectId] = useState(row.subjects.find((s) => s.absent)?.subjectId ?? row.subjects[0]?.subjectId ?? '')
  const [marks, setMarks] = useState('')
  const [reason, setReason] = useState('')

  const papers = useQuery({ queryKey: ['exams', examId, 'schedules'], queryFn: () => fetchExamSchedules(examId) })
  const subject = row.subjects.find((s) => s.subjectId === subjectId)
  const paper = papers.data?.find((p) => p.subjectId === subjectId && p.className === row.className)

  const save = useMutation({
    mutationFn: () => correctMark({ scheduleId: paper!.id, studentId: row.studentId, marks: marks.trim(), reason: reason.trim() }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['exams', 'results', examId] })
      void queryClient.invalidateQueries({ queryKey: ['exams', 'corrections', examId] })
      toast.success(`${subject?.subjectName ?? 'Mark'} corrected for ${row.studentName}. The family has been told.`)
      button.markSavedThen(onClose)
    },
  })

  const tooShort = reason.trim().length < 10

  return (
    <Modal
      open
      onClose={onClose}
      title={`Correct a mark · ${row.studentName}`}
      description="The results are published. A correction needs a reason, is recorded, and the family is told the result changed."
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" form={formId} isLoading={save.isPending} saved={button.saved} disabled={!paper || !marks.trim() || tooShort}>
            Save correction
          </Button>
        </>
      }
    >
      <form
        id={formId}
        className="space-y-4"
        onSubmit={(e) => {
          e.preventDefault()
          save.mutate()
        }}
      >
        <div>
          <label htmlFor={`${formId}-paper`} className="mb-1.5 block text-sm font-medium text-ink-700">
            Paper
          </label>
          <select
            id={`${formId}-paper`}
            className={fieldStyles}
            value={subjectId}
            onChange={(e) => setSubjectId(e.target.value)}
          >
            {row.subjects.map((s) => (
              <option key={s.subjectId} value={s.subjectId}>
                {s.subjectName} — now {current(s)}
              </option>
            ))}
          </select>
        </div>
        <div>
          <label htmlFor={`${formId}-marks`} className="mb-1.5 block text-sm font-medium text-ink-700">
            New mark{subject ? ` (out of ${subject.maxMarks})` : ''}
          </label>
          <input
            id={`${formId}-marks`}
            className={fieldStyles}
            inputMode="decimal"
            value={marks}
            onChange={(e) => setMarks(e.target.value)}
          />
        </div>
        <div>
          <label htmlFor={`${formId}-reason`} className="mb-1.5 block text-sm font-medium text-ink-700">
            Reason
          </label>
          <textarea
            id={`${formId}-reason`}
            className={fieldStyles}
            rows={3}
            maxLength={500}
            value={reason}
            placeholder="For example: answer script found after re-check"
            onChange={(e) => setReason(e.target.value)}
          />
          <p className="mt-1 text-xs text-ink-500">At least 10 characters. Kept with the correction.</p>
        </div>
        {save.isError && (
          <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
            {save.error instanceof ApiError ? save.error.message : 'The correction could not be saved.'}
          </p>
        )}
      </form>
    </Modal>
  )
}

/** One student's corrections, newest last: who, when, from what, to what, and why. */
export function CorrectionHistoryDialog({
  studentName,
  entries,
  onClose,
}: {
  studentName: string
  entries: MarkCorrectionEntry[]
  onClose: () => void
}) {
  return (
    <Modal open onClose={onClose} title={`Corrections · ${studentName}`} footer={<Button onClick={onClose}>Done</Button>}>
      <ol className="space-y-3">
        {entries.map((e) => (
          <li key={e.id} className="rounded-lg border border-ink-200 px-3 py-2.5 text-sm">
            <p className="font-medium text-ink-900">
              {e.subjectName}: {e.oldValue} → {e.newMarks}
            </p>
            <p className="mt-0.5 text-ink-700">{e.reason}</p>
            <p className="mt-1 text-xs text-ink-500">
              {e.correctedBy ?? 'Unknown'} ·{' '}
              {new Date(e.correctedAt).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' })}
            </p>
          </li>
        ))}
      </ol>
    </Modal>
  )
}
