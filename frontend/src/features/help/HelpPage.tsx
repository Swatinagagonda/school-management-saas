import { useQuery } from '@tanstack/react-query'
import { Search } from 'lucide-react'
import { useMemo, useState } from 'react'
import { fetchGuide } from '@/api/endpoints/help'
import type { GuideEntry } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card } from '@/components/ui/Card'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { matchGuide } from './matchGuide'

/**
 * Help (owner, 2026-11-07): the app's own guide, searchable by anyone.
 */
export function HelpPage() {
  const guide = useQuery({ queryKey: ['help', 'guide'], queryFn: fetchGuide, staleTime: Infinity })
  const [search, setSearch] = useState('')
  const [open, setOpen] = useState<string | null>(null)
  const shown = useMemo(() => matchGuide(guide.data ?? [], search), [guide.data, search])

  return (
    <PageContainer>
      <PageHeader title="Help" description="How to do things in the app, step by step." />
      <div className="space-y-6">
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
