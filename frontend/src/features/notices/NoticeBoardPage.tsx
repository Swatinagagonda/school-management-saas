import { useQuery } from '@tanstack/react-query'
import { Megaphone, Pin } from 'lucide-react'
import { fetchNoticeBoard } from '@/api/endpoints/notices'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'

function formatDate(value: string | null): string {
  if (!value) return ''
  return new Date(value).toLocaleDateString(undefined, {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

/**
 * The notice board: what is live right now (NOT-2).
 *
 * Everything shown here has already passed the server's window check, so this
 * screen does no date filtering of its own. Doing it twice is how the two
 * eventually disagree, and the client is the copy that would be wrong.
 */
export function NoticeBoardPage() {
  const boardQuery = useQuery({ queryKey: ['notices', 'board'], queryFn: fetchNoticeBoard })

  const notices = boardQuery.data ?? []

  return (
    <PageContainer width="narrow">
      <PageHeader
        title="Notice board"
        description="Notices currently published by the school."
      />

      {boardQuery.isPending && (
        <Card>
          <CardBody>
            <TableSkeleton rows={3} columns={2} />
          </CardBody>
        </Card>
      )}

      {boardQuery.isError && (
        <Card>
          <CardBody>
            <ErrorState
              message="The notice board could not be loaded."
              onRetry={() => void boardQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}

      {boardQuery.isSuccess && notices.length === 0 && (
        <Card>
          <CardBody>
            <EmptyState
              title="Nothing on the board"
              description="Published notices appear here while they are current."
              icon={<Megaphone className="size-6" aria-hidden="true" />}
            />
          </CardBody>
        </Card>
      )}

      {boardQuery.isSuccess && notices.length > 0 && (
        <ul className="space-y-4">
          {notices.map((notice) => (
            <li key={notice.id}>
              <Card>
                <CardBody>
                  <div className="flex flex-wrap items-center gap-2">
                    {notice.pinned && (
                      <Pin className="size-4 text-brand-600" aria-label="Pinned" />
                    )}
                    <h2 className="text-base font-semibold text-ink-900">{notice.title}</h2>
                    <Badge tone="brand">{notice.audienceLabel}</Badge>
                  </div>

                  {/* whitespace-pre-line keeps the author's paragraphs without
                      rendering their input as HTML. */}
                  <p className="mt-2 whitespace-pre-line text-sm text-ink-700">
                    {notice.content}
                  </p>

                  <p className="mt-3 text-xs text-ink-400">
                    Published {formatDate(notice.publishedAt)}
                    {notice.publishUntil && ` -- until ${formatDate(notice.publishUntil)}`}
                  </p>
                </CardBody>
              </Card>
            </li>
          ))}
        </ul>
      )}
    </PageContainer>
  )
}
