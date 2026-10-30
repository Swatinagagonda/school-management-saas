import { useQueries, useQuery } from '@tanstack/react-query'
import { CalendarOff } from 'lucide-react'
import { useState } from 'react'
import { fetchChildLeave } from '@/api/endpoints/leave'
import { fetchChildren } from '@/api/endpoints/portal'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card, CardHeader } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { cn } from '@/lib/cn'
import { ChildLeaveForm, ChildLeaveRow } from './ChildLeavePage'
import { childLeaveKey } from './childLeave'

/**
 * Leave from the portal's top menu: the same form as a child's Leave tab,
 * for whichever child is chosen ("For", when there is more than one), and
 * every child's requests in one list, newest first.
 *
 * Only children who are at school now can be asked for; a child who has
 * left or graduated has nothing to ask leave from.
 */
export function PortalLeavePage() {
  const children = useQuery({ queryKey: ['portal', 'children'], queryFn: fetchChildren })
  const atSchool = (children.data ?? []).filter((c) => c.status === 'ACTIVE')
  const [chosen, setChosen] = useState<string | null>(null)
  const current = atSchool.find((c) => c.id === chosen) ?? atSchool[0]

  const lists = useQueries({
    queries: atSchool.map((child) => ({ queryKey: childLeaveKey(child.id), queryFn: () => fetchChildLeave(child.id) })),
  })
  const loading = lists.some((q) => q.isPending)
  const failed = lists.find((q) => q.isError)
  const rows = atSchool
    .flatMap((child, i) => (lists[i]?.data ?? []).map((request) => ({ child, request })))
    .sort((a, b) => b.request.summary.fromDate.localeCompare(a.request.summary.fromDate))

  return (
    <PageContainer>
      <PageHeader title="Leave" description="Ask for a child's leave. The class teacher decides, and you are told in your inbox." />

      {children.isPending && <TableSkeleton rows={3} columns={2} />}
      {children.isError && <ErrorState message="Your children could not be loaded." onRetry={() => void children.refetch()} />}
      {children.data && atSchool.length === 0 && (
        <Card>
          <EmptyState title="No child at school to ask for" description="Leave can be asked for a child who is at school this session." />
        </Card>
      )}

      {current && (
        <div className="space-y-4">
          {atSchool.length > 1 && (
            <div role="group" aria-label="For" className="flex flex-wrap items-center gap-2">
              <span className="text-sm font-medium text-ink-700" aria-hidden="true">For</span>
              {atSchool.map((child) => (
                <button
                  key={child.id}
                  type="button"
                  aria-pressed={child.id === current.id}
                  onClick={() => setChosen(child.id)}
                  className={cn(
                    'min-h-10 rounded-full border px-4 py-1.5 text-sm font-medium',
                    child.id === current.id
                      ? 'border-brand-600 bg-brand-600 text-white'
                      : 'border-ink-200 bg-white text-ink-700 hover:bg-ink-50',
                  )}
                >
                  {child.fullName}
                </button>
              ))}
            </div>
          )}

          {/* A fresh form per child, so dates and reason never carry over to the wrong one. */}
          <ChildLeaveForm key={current.id} childId={current.id} childName={atSchool.length > 1 ? current.fullName : undefined} />

          <Card>
            <CardHeader title="Requests" icon={<CalendarOff className="size-[18px]" aria-hidden="true" />} />
            {loading && <TableSkeleton rows={2} columns={3} />}
            {failed && <ErrorState message="Leave could not be loaded." onRetry={() => void failed.refetch()} />}
            {!loading && !failed && rows.length === 0 && <EmptyState title="No leave asked for yet" />}
            {!loading && rows.length > 0 && (
              <ul className="divide-y divide-ink-100">
                {rows.map(({ child, request }) => (
                  <ChildLeaveRow
                    key={request.summary.id}
                    childId={child.id}
                    request={request}
                    childName={atSchool.length > 1 ? child.fullName : undefined}
                  />
                ))}
              </ul>
            )}
          </Card>
        </div>
      )}
    </PageContainer>
  )
}
