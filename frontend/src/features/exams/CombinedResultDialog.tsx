import { useId, useState } from 'react'
import type { ExamResponse } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { PrintLink } from '@/features/finance/print/PrintLink'

/** An exam can be combined once its results are published and it counts for something. */
function combinable(exam: ExamResponse): boolean {
  return exam.published && Number(exam.weightage) > 0
}

/**
 * Choose the exams for a combined result card, then print it for the section
 * or one student. Every published exam with a weightage above 0 is ticked to
 * begin with (owner decision); the server checks the choice again.
 */
export function CombinedResultDialog({
  exams,
  sectionId,
  sectionLabel,
  students,
  onClose,
}: {
  exams: ExamResponse[]
  sectionId: string
  /** "Grade 5 A", for the title. */
  sectionLabel: string
  students: { id: string; name: string }[]
  onClose: () => void
}) {
  const formId = useId()
  const offered = exams.filter(combinable)
  const [chosen, setChosen] = useState<Set<string>>(() => new Set(offered.map((e) => e.id)))
  const [studentId, setStudentId] = useState('')

  const picked = offered.filter((e) => chosen.has(e.id))
  const total = picked.reduce((sum, e) => sum + Number(e.weightage), 0)
  const query = new URLSearchParams({ sectionId, examIds: picked.map((e) => e.id).join(',') })
  if (studentId) query.set('studentId', studentId)

  const toggle = (id: string) =>
    setChosen((prev) => {
      const next = new Set(prev)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })

  return (
    <Modal
      open
      onClose={onClose}
      title={`Combined result · ${sectionLabel}`}
      description="Several exams on one card per student. Each exam counts by its weightage."
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Close
          </Button>
          {picked.length > 0 ? (
            <PrintLink
              to={`/print/combined-result?${query.toString()}`}
              label={studentId ? 'Print result card' : 'Print result cards'}
              className="bg-brand-600 text-white hover:bg-brand-700"
            />
          ) : (
            <Button disabled>Print result cards</Button>
          )}
        </>
      }
    >
      {offered.length === 0 ? (
        <p className="text-sm text-ink-600">
          No exam can be combined yet. An exam is offered once its results are published, if its weightage is above 0.
        </p>
      ) : (
        <div className="space-y-4">
          <fieldset>
            <legend className="mb-1.5 text-sm font-medium text-ink-700">Exams</legend>
            <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200">
              {offered.map((e) => (
                <li key={e.id}>
                  <label className="flex items-center gap-3 px-3 py-2.5 text-sm">
                    <input
                      type="checkbox"
                      className="size-4 rounded border-ink-300 text-brand-600"
                      checked={chosen.has(e.id)}
                      onChange={() => toggle(e.id)}
                    />
                    <span className="flex-1 font-medium text-ink-900">{e.name}</span>
                    <span className="tabular-nums text-ink-500">counts {Number(e.weightage)}%</span>
                  </label>
                </li>
              ))}
            </ul>
            <p className="mt-1.5 text-xs text-ink-500" role="status">
              {picked.length === 0
                ? 'Choose at least one exam.'
                : total === 100
                  ? 'The weightages add up to 100.'
                  : `The weightages add up to ${total}, not 100, so each subject will be a weighted average. The card says so.`}
            </p>
            <p className="mt-1 text-xs text-ink-500">Only published exams with a weightage above 0 are offered.</p>
          </fieldset>

          <div>
            <label htmlFor={`${formId}-student`} className="mb-1.5 block text-sm font-medium text-ink-700">
              For
            </label>
            <select
              id={`${formId}-student`}
              className={fieldStyles}
              value={studentId}
              onChange={(e) => setStudentId(e.target.value)}
            >
              <option value="">The whole section</option>
              {students.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name}
                </option>
              ))}
            </select>
          </div>
        </div>
      )}
    </Modal>
  )
}
