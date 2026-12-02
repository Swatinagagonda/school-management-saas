import { useMutation, useQuery } from '@tanstack/react-query'
import { useId, useMemo, useState } from 'react'
import { ApiError } from '@/api/client'
import { draftForTeacher } from '@/api/endpoints/ai'
import { fetchHomeworkOptions } from '@/api/endpoints/homework'
import type { TeacherDraft, TeacherDraftKind } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { saveQuestionPaper } from './questionPaper'

const KIND_LABELS: Record<TeacherDraftKind, string> = {
  QUESTIONS: 'Questions',
  MCQ: 'MCQs with answer key',
  HOMEWORK: 'Homework',
  LESSON_PLAN: 'Lesson plan',
}

/** The line every AI answer carries (owner, 2026-11-28). */
export const AI_CHECK_LINE = 'AI can make mistakes. Check before you use it.'

/** What "Use as homework" hands to the Post homework form. */
export interface HomeworkPrefill {
  classId: string
  subjectId: string
  body: string
}

function unique<T>(items: T[], key: (item: T) => string): T[] {
  const seen = new Set<string>()
  return items.filter((item) => (seen.has(key(item)) ? false : (seen.add(key(item)), true)))
}

/**
 * Teacher drafts with AI (owner, 2026-11-28): questions, MCQs with an answer key, homework or a lesson plan.
 * Only the class, the subject and the topic are sent. The teacher edits the draft, then posts it as homework
 * (the usual form, filled in) or prints it as a question paper on the school's letterhead. Nothing is saved here.
 */
export function TeacherDraftDialog({
  open,
  simulated,
  onClose,
  onUseAsHomework,
}: {
  open: boolean
  /** Sample answers: the school has not saved a key yet. */
  simulated: boolean
  onClose: () => void
  onUseAsHomework: (prefill: HomeworkPrefill) => void
}) {
  const id = useId()
  const optionsQuery = useQuery({ queryKey: ['homework', 'options'], queryFn: fetchHomeworkOptions, enabled: open })
  const options = useMemo(() => optionsQuery.data ?? [], [optionsQuery.data])
  const classes = useMemo(() => unique(options, (o) => o.classId), [options])

  const [kind, setKind] = useState<TeacherDraftKind>('QUESTIONS')
  const [pickedClass, setPickedClass] = useState('')
  const [pickedSubject, setPickedSubject] = useState('')
  const [topic, setTopic] = useState('')
  const [count, setCount] = useState('10')
  const [draft, setDraft] = useState<TeacherDraft | null>(null)
  const [text, setText] = useState('')

  // One class, or one subject in it: chosen for you, and changeable.
  const classId = pickedClass || (classes.length === 1 ? classes[0]!.classId : '')
  const subjects = useMemo(() => unique(options.filter((o) => o.classId === classId), (o) => o.subjectId), [options, classId])
  const subjectId = pickedSubject || (classId && subjects.length === 1 ? subjects[0]!.subjectId : '')

  // Each time the dialog opens, the last draft is cleared (adjusted while rendering, not in an effect).
  const [wasOpen, setWasOpen] = useState(open)
  if (open !== wasOpen) {
    setWasOpen(open)
    if (open) {
      setDraft(null)
      setText('')
    }
  }

  const counted = kind === 'QUESTIONS' || kind === 'MCQ'
  const countValid = !counted || (/^\d+$/.test(count) && Number(count) >= 1 && Number(count) <= 30)
  const ready = classId && subjectId && topic.trim() && countValid

  const ask = useMutation({
    mutationFn: () => draftForTeacher({ kind, classId, subjectId, topic: topic.trim(), count: counted ? Number(count) : undefined }),
    onSuccess: (d) => {
      setDraft(d)
      setText(d.text)
    },
  })

  return (
    <Modal
      open={open}
      onClose={onClose}
      size="md"
      title="Draft with AI"
      description="Only the class, the subject and the topic are sent. No student names or records."
      footer={draft ? (
        <>
          <Button variant="secondary" onClick={() => setDraft(null)}>Start again</Button>
          <Button variant="secondary" disabled={!text.trim()} onClick={() => saveQuestionPaper({
            title: KIND_LABELS[draft.kind], className: draft.className, subjectName: draft.subjectName, topic: draft.topic, text,
          })}>
            Print as question paper
          </Button>
          <Button disabled={!text.trim() || text.length > 4000} onClick={() => onUseAsHomework({ classId, subjectId, body: text })}>
            Use as homework
          </Button>
        </>
      ) : (
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button disabled={!ready} isLoading={ask.isPending} onClick={() => ask.mutate()}>Draft</Button>
        </>
      )}
    >
      {draft ? (
        <div className="space-y-3">
          <p className="text-sm text-ink-700">
            {KIND_LABELS[draft.kind]} · {draft.className} · {draft.subjectName} · {draft.topic}
          </p>
          <label htmlFor={`${id}-text`} className="sr-only">The draft</label>
          <textarea id={`${id}-text`} rows={14} className={`${fieldStyles} font-mono text-sm`} value={text}
            onChange={(e) => setText(e.target.value)} />
          {text.length > 4000 && (
            <p className="text-xs text-danger-700">Homework holds up to 4000 characters. Shorten it, or print it instead.</p>
          )}
          <p className="text-xs font-medium text-ink-600">{AI_CHECK_LINE}</p>
        </div>
      ) : (
        <div className="space-y-4">
          {simulated && (
            <Alert tone="info">Sample answers for now: the school admin can add the school's AI key under AI in the menu.</Alert>
          )}
          {optionsQuery.isSuccess && options.length === 0 && (
            <Alert tone="warning">You have no class and subject this year, so there is nothing to draft for.</Alert>
          )}
          <div>
            <label htmlFor={`${id}-kind`} className="mb-1.5 block text-sm font-medium text-ink-700">What to draft</label>
            <select id={`${id}-kind`} className={fieldStyles} value={kind} onChange={(e) => setKind(e.target.value as TeacherDraftKind)}>
              {(Object.keys(KIND_LABELS) as TeacherDraftKind[]).map((k) => <option key={k} value={k}>{KIND_LABELS[k]}</option>)}
            </select>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor={`${id}-class`} className="mb-1.5 block text-sm font-medium text-ink-700">Class</label>
              <select id={`${id}-class`} className={fieldStyles} value={classId}
                onChange={(e) => { setPickedClass(e.target.value); setPickedSubject('') }}>
                <option value="">Choose</option>
                {classes.map((c) => <option key={c.classId} value={c.classId}>{c.className}</option>)}
              </select>
            </div>
            <div>
              <label htmlFor={`${id}-subject`} className="mb-1.5 block text-sm font-medium text-ink-700">Subject</label>
              <select id={`${id}-subject`} className={fieldStyles} value={subjectId} disabled={!classId}
                onChange={(e) => setPickedSubject(e.target.value)}>
                <option value="">Choose</option>
                {subjects.map((s) => <option key={s.subjectId} value={s.subjectId}>{s.subjectName}</option>)}
              </select>
            </div>
          </div>
          <div>
            <label htmlFor={`${id}-topic`} className="mb-1.5 block text-sm font-medium text-ink-700">Topic</label>
            <input id={`${id}-topic`} className={fieldStyles} value={topic} maxLength={200} placeholder="For example: Photosynthesis"
              onChange={(e) => setTopic(e.target.value)} />
          </div>
          {counted && (
            <div className="max-w-40">
              <label htmlFor={`${id}-count`} className="mb-1.5 block text-sm font-medium text-ink-700">How many</label>
              <input id={`${id}-count`} inputMode="numeric" className={fieldStyles} value={count} aria-invalid={!countValid}
                onChange={(e) => setCount(e.target.value.trim())} />
              {!countValid && <p className="mt-1 text-xs text-danger-700">From 1 to 30.</p>}
            </div>
          )}
          {ask.isError && (
            <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
              {ask.error instanceof ApiError ? ask.error.message : 'The draft could not be made. Try again.'}
            </p>
          )}
        </div>
      )}
    </Modal>
  )
}
