import { useMutation } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { addQuestion, updateQuestion, type Question } from '@/api/endpoints/hiring'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { cn } from '@/lib/cn'
import { Required } from './Required'
import { conflictOr, QUESTION_CONFLICT } from './hiringShared'

/**
 * Add a question for a post, or change one (owner, 2026-12-16, step Q1): the question, its marks and an optional
 * answer key. A change carries the version seen; if someone changed the question since, nothing is saved.
 */
export function QuestionDialog({ post, editing, onClose, onSaved }: {
  post: string
  editing?: Question
  onClose: () => void
  onSaved: () => void
}) {
  const ids = { question: useId(), marks: useId(), answer: useId() }
  const [form, setForm] = useState(() => ({
    question: editing?.question ?? '',
    marks: editing ? String(Number(editing.marks)) : '',
    answerKey: editing?.answerKey ?? '',
  }))
  const [error, setError] = useState<string | null>(null)
  const marks = Number(form.marks)
  const marksOk = form.marks.trim() !== '' && marks > 0 && marks <= 100 && /^\d+(\.\d{1,2})?$/.test(form.marks.trim())
  const save = useMutation({
    mutationFn: () => {
      const body = {
        post,
        question: form.question.trim(),
        marks,
        answerKey: form.answerKey.trim() || undefined,
      }
      return editing ? updateQuestion(editing.id, { ...body, version: editing.version }) : addQuestion(body)
    },
    onSuccess: onSaved,
    onError: (err) => setError(conflictOr(err, 'The question could not be saved.', QUESTION_CONFLICT)),
  })
  return (
    <Modal open onClose={onClose} size="md" title={editing ? 'Change question' : 'Add question'} description={`For ${post}.`}
      footer={(
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!form.question.trim() || !marksOk} isLoading={save.isPending}
            onClick={() => { setError(null); save.mutate() }}>
            {editing ? 'Save changes' : 'Add question'}
          </Button>
        </>
      )}>
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        <label htmlFor={ids.question} className="block text-sm font-medium text-ink-800">Question<Required />
          <textarea id={ids.question} aria-required="true" value={form.question} rows={3} maxLength={1000}
            onChange={(e) => setForm((f) => ({ ...f, question: e.target.value }))} className={cn(fieldStyles, 'mt-1 h-auto py-2')} />
        </label>
        <label htmlFor={ids.marks} className="block max-w-[10rem] text-sm font-medium text-ink-800">Marks<Required />
          <input id={ids.marks} aria-required="true" inputMode="decimal" value={form.marks} placeholder="5"
            onChange={(e) => setForm((f) => ({ ...f, marks: e.target.value }))} className={cn(fieldStyles, 'mt-1')} />
        </label>
        {form.marks.trim() !== '' && !marksOk && (
          <p className="text-xs text-danger-600">Marks must be more than 0 and at most 100, with at most two decimal places.</p>
        )}
        <label htmlFor={ids.answer} className="block text-sm font-medium text-ink-800">Answer key (optional)
          <textarea id={ids.answer} value={form.answerKey} rows={3} maxLength={2000}
            onChange={(e) => setForm((f) => ({ ...f, answerKey: e.target.value }))} className={cn(fieldStyles, 'mt-1 h-auto py-2')} />
        </label>
        <p className="text-xs text-ink-500">The answer key is only for interviewers; it never goes on the candidate's paper.</p>
      </div>
    </Modal>
  )
}
