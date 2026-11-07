import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Search, Sparkles } from 'lucide-react'
import { useId, useMemo, useState } from 'react'
import { ApiError } from '@/api/client'
import { askHelp } from '@/api/endpoints/ai'
import { fetchGuide } from '@/api/endpoints/help'
import type { GuideEntry } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAiStatus } from '@/features/ai/useAiStatus'
import { matchGuide } from './matchGuide'

/**
 * Help (owner, 2026-11-07): the app's own guide, searchable by anyone. With
 * the AI assistant on, a question can be asked too; the AI answers only from
 * the guide, and says so when the guide does not cover it.
 */
export function HelpPage() {
  const guide = useQuery({ queryKey: ['help', 'guide'], queryFn: fetchGuide, staleTime: Infinity })
  const ai = useAiStatus()
  const [search, setSearch] = useState('')
  const [open, setOpen] = useState<string | null>(null)
  const shown = useMemo(() => matchGuide(guide.data ?? [], search), [guide.data, search])

  return (
    <PageContainer>
      <PageHeader title="Help" description="How to do things in the app, step by step." />
      <div className="space-y-6">
        {ai.data?.enabled && <AskCard onOpen={(id) => { setSearch(''); setOpen(id) }} />}
        <div className="relative">
          <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
          <input type="search" aria-label="Search the guide" placeholder="Search the guide, e.g. attendance"
            className={`${fieldStyles} pl-9`} value={search} onChange={(e) => setSearch(e.target.value)} />
        </div>
        {guide.isPending ? (
          <Skeleton className="h-64 w-full" />
        ) : guide.isError ? (
          <ErrorState message="The guide could not be loaded." onRetry={() => void guide.refetch()} />
        ) : shown.length === 0 ? (
          <EmptyState title="Nothing in the guide for that" description="Try another word, such as fees, marks or attendance." />
        ) : (
          <Card>
            <ul className="divide-y divide-ink-200">
              {shown.map((entry) => (
                <GuideItem key={entry.id} entry={entry} open={open === entry.id || search.trim().length > 0}
                  onToggle={() => setOpen(open === entry.id ? null : entry.id)} />
              ))}
            </ul>
          </Card>
        )}
      </div>
    </PageContainer>
  )
}

function GuideItem({ entry, open, onToggle }: { entry: GuideEntry; open: boolean; onToggle: () => void }) {
  return (
    <li id={`help-${entry.id}`}>
      <button type="button" aria-expanded={open} onClick={onToggle}
        className="flex w-full flex-col items-start px-4 py-3 text-left sm:px-6">
        <span className="font-medium text-ink-900">{entry.title}</span>
        <span className="text-xs text-ink-500">{entry.area}</span>
      </button>
      {open && <p className="px-4 pb-4 text-sm text-ink-700 sm:px-6">{entry.text}</p>}
    </li>
  )
}

function AskCard({ onOpen }: { onOpen: (id: string) => void }) {
  const id = useId()
  const queryClient = useQueryClient()
  const [question, setQuestion] = useState('')
  const ask = useMutation({
    mutationFn: () => askHelp(question.trim()),
    onSettled: () => void queryClient.invalidateQueries({ queryKey: ['ai', 'status'] }),
  })
  const answer = ask.data

  return (
    <Card>
      <CardBody className="space-y-3">
        <form className="space-y-2" onSubmit={(e) => { e.preventDefault(); if (question.trim()) ask.mutate() }}>
          <label htmlFor={`${id}-q`} className="block text-sm font-medium text-ink-700">Ask a question</label>
          <div className="flex flex-col gap-2 sm:flex-row">
            <input id={`${id}-q`} className={fieldStyles} maxLength={300} value={question}
              placeholder="How do I print ID cards?" onChange={(e) => setQuestion(e.target.value)} />
            <Button type="submit" isLoading={ask.isPending} disabled={!question.trim()}
              leftIcon={<Sparkles className="size-4" aria-hidden="true" />}>
              Ask
            </Button>
          </div>
          <p className="text-xs text-ink-500">Answered by the AI from this guide only. Please don&rsquo;t type names.</p>
        </form>
        {answer && (
          <div role="status" className="rounded-lg border border-ink-100 bg-ink-50 px-3 py-2.5 text-sm">
            {answer.found ? (
              <p className="whitespace-pre-line text-ink-800">{answer.answer}</p>
            ) : (
              <p className="text-ink-700">That is not in the guide yet. Try searching below, or ask the school office.</p>
            )}
            {answer.sources.length > 0 && (
              <p className="mt-2 text-xs text-ink-500">
                From the guide:{' '}
                {answer.sources.map((s, i) => (
                  <span key={s.id}>
                    {i > 0 && ', '}
                    <a href={`#help-${s.id}`} className="font-medium text-brand-700 underline" onClick={() => onOpen(s.id)}>
                      {s.title}
                    </a>
                  </span>
                ))}
              </p>
            )}
          </div>
        )}
        {ask.isError && (
          <p role="alert" className="text-sm text-danger-700">
            {ask.error instanceof ApiError ? ask.error.message : 'The AI did not answer. Try again in a minute.'}
          </p>
        )}
      </CardBody>
    </Card>
  )
}
