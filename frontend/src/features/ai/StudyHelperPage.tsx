import { useMutation } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { ApiError } from '@/api/client'
import { askStudyHelper } from '@/api/endpoints/ai'
import type { StudyHelpKind } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAiStatus } from './useAiStatus'

/** The line the study helper always shows (owner, 2026-11-28). */
export const STUDENT_CHECK_LINE = 'AI can make mistakes. Check with your teacher.'

const KINDS: { kind: StudyHelpKind; label: string; placeholder: string }[] = [
  { kind: 'EXPLAIN', label: 'Explain a topic', placeholder: 'For example: How does photosynthesis work?' },
  { kind: 'PRACTICE', label: 'Practice questions', placeholder: 'For example: Fractions, class 6' },
  { kind: 'REVISION_PLAN', label: 'Revision plan', placeholder: 'For example: Science test on Friday, chapters 3 and 4' },
]

/**
 * The student study helper (owner, 2026-11-28): explain a topic, practice questions, or a revision plan. Only the
 * typed question is sent; no name, no records. There is no chat history: each answer replaces the last and is not
 * kept anywhere. Shown only when the school has switched it on.
 */
export function StudyHelperPage() {
  const id = useId()
  const status = useAiStatus()
  const [kind, setKind] = useState<StudyHelpKind>('EXPLAIN')
  const [question, setQuestion] = useState('')
  const ask = useMutation({ mutationFn: () => askStudyHelper(kind, question.trim()) })
  const chosen = KINDS.find((k) => k.kind === kind)!

  if (status.isPending) return <PageContainer><Skeleton className="h-64 w-full" /></PageContainer>
  if (!status.data?.studentHelperOn) {
    return (
      <PageContainer>
        <EmptyState title="The study helper is switched off" description="Your school has not switched it on." />
      </PageContainer>
    )
  }

  return (
    <PageContainer>
      <PageHeader title="Study helper" description="Help with your studies. Do not type your name, phone number or address." />
      <Card>
        <CardBody>
          <form
            className="space-y-4"
            onSubmit={(e) => {
              e.preventDefault()
              if (question.trim()) ask.mutate()
            }}
          >
            <fieldset>
              <legend className="mb-2 text-sm font-medium text-ink-700">What do you need?</legend>
              <div className="flex flex-wrap gap-2">
                {KINDS.map((k) => (
                  <label key={k.kind} className="flex items-center gap-2 rounded-lg border border-ink-200 px-3 py-2 text-sm has-checked:border-brand-500 has-checked:bg-brand-50">
                    <input type="radio" name={`${id}-kind`} className="size-4" checked={kind === k.kind} onChange={() => setKind(k.kind)} />
                    {k.label}
                  </label>
                ))}
              </div>
            </fieldset>
            <div>
              <label htmlFor={`${id}-question`} className="mb-1.5 block text-sm font-medium text-ink-700">Your question</label>
              <textarea id={`${id}-question`} rows={3} maxLength={500} className={fieldStyles} value={question}
                placeholder={chosen.placeholder} onChange={(e) => setQuestion(e.target.value)} />
            </div>
            <div className="flex justify-end">
              <Button type="submit" disabled={!question.trim()} isLoading={ask.isPending}>Ask</Button>
            </div>
          </form>
        </CardBody>
      </Card>

      {status.data.simulated && (
        <Alert tone="info" className="mt-4">Sample answers for now: your school has not finished setting this up.</Alert>
      )}
      {ask.isError && (
        <p role="alert" className="mt-4 rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
          {ask.error instanceof ApiError ? ask.error.message : 'No answer this time. Try again.'}
        </p>
      )}
      {ask.data && !ask.isPending && (
        <Card className="mt-4">
          <CardBody className="space-y-3" aria-live="polite">
            <p className="whitespace-pre-wrap text-sm text-ink-800">{ask.data.text}</p>
          </CardBody>
        </Card>
      )}
      <p className="mt-4 text-sm font-medium text-ink-700">{STUDENT_CHECK_LINE}</p>
    </PageContainer>
  )
}
