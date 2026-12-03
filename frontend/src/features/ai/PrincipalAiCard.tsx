import { useMutation, useQuery } from '@tanstack/react-query'
import { Sparkles } from 'lucide-react'
import { ApiError } from '@/api/client'
import { askPrincipalQuestion, fetchPrincipalQuestions, fetchPrincipalSummary } from '@/api/endpoints/ai'
import type { PrincipalAnswer, PrincipalQuestionId } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useAiStatus } from './useAiStatus'

/** The principal's line under every AI answer: the numbers below are the server's own. */
export const PRINCIPAL_CHECK_LINE = 'AI can make mistakes. The numbers below come straight from the school records.'

/**
 * The principal's AI card (owner, 2026-11-28): a daily summary and a fixed list of read-only questions. The server
 * works out the numbers; the AI only puts them into words; no names are sent. Only when the school has AI on.
 */
export function PrincipalAiCard() {
  const status = useAiStatus()
  const on = Boolean(status.data?.staffOn)
  const questions = useQuery({ queryKey: ['ai', 'principal', 'questions'], queryFn: fetchPrincipalQuestions, enabled: on, staleTime: Infinity })
  const ask = useMutation({
    mutationFn: (question: PrincipalQuestionId | 'SUMMARY') =>
      question === 'SUMMARY' ? fetchPrincipalSummary() : askPrincipalQuestion(question),
  })

  if (!on) return null
  return (
    <Card className="min-w-0">
      <CardHeader
        title="Ask about today"
        description={status.data?.simulated ? 'Sample answers until the school adds its AI key.' : 'Numbers from the school records, put into words by AI. No names are sent.'}
      />
      <CardBody className="space-y-4">
        <div className="flex flex-wrap gap-2">
          <Button size="sm" leftIcon={<Sparkles className="size-4" aria-hidden="true" />}
            isLoading={ask.isPending && ask.variables === 'SUMMARY'} disabled={ask.isPending}
            onClick={() => ask.mutate('SUMMARY')}>
            Today's summary
          </Button>
          {questions.data?.map((q) => (
            <Button key={q.id} size="sm" variant="secondary" disabled={ask.isPending}
              isLoading={ask.isPending && ask.variables === q.id} onClick={() => ask.mutate(q.id)}>
              {q.text}
            </Button>
          ))}
        </div>
        {ask.isError && (
          <p role="alert" className="rounded-lg border border-danger-100 bg-danger-50 px-3 py-2 text-sm text-danger-700">
            {ask.error instanceof ApiError ? ask.error.message : 'No answer this time. Try again.'}
          </p>
        )}
        {ask.data && !ask.isPending && <Answer answer={ask.data} />}
      </CardBody>
    </Card>
  )
}

function Answer({ answer }: { answer: PrincipalAnswer }) {
  return (
    <div className="space-y-3" aria-live="polite">
      <p className="text-sm font-medium text-ink-900">{answer.question}</p>
      <p className="whitespace-pre-wrap text-sm text-ink-700">{answer.text}</p>
      <p className="text-xs font-medium text-ink-600">{PRINCIPAL_CHECK_LINE}</p>
      <dl className="grid gap-x-6 gap-y-1 text-sm sm:grid-cols-2">
        {answer.facts.map((f) => (
          <div key={f.label} className="flex justify-between gap-3 border-b border-ink-100 py-1">
            <dt className="text-ink-600">{f.label}</dt>
            <dd className="text-right font-medium tabular-nums text-ink-900">{f.value}</dd>
          </div>
        ))}
      </dl>
    </div>
  )
}
