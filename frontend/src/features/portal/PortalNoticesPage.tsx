import { useQuery } from '@tanstack/react-query'
import { Megaphone, Pin } from 'lucide-react'
import { fetchPortalNotices } from '@/api/endpoints/portal'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState } from '@/components/ui/States'
import { formatDate } from './format'
import { PortalQuery } from './PortalQuery'

/**
 * The portal board: current notices addressed to this reader.
 *
 * The server does all the choosing -- published and current only, never
 * staff notices, only the classes and sections of this reader's children --
 * so the screen renders what arrives and filters nothing.
 */
export function PortalNoticesPage() {
  const query = useQuery({ queryKey: ['portal', 'notices'], queryFn: fetchPortalNotices })

  return (
    <PageContainer>
      <PageHeader title="Notices" description="News from the school." />

      <PortalQuery
        query={query}
        subject="the notices"
        isEmpty={(notices) => notices.length === 0}
        empty={
          <EmptyState
            title="No notices right now"
            description="Notices the school publishes for you appear here."
            icon={<Megaphone className="size-6" aria-hidden="true" />}
          />
        }
      >
        {(notices) => (
          <ul className="space-y-4">
            {notices.map((notice) => (
              <li key={notice.id}>
                <Card>
                  <CardBody>
                    <div className="flex items-center gap-2">
                      {notice.pinned && <Pin className="size-4 shrink-0 text-brand-600" aria-label="Pinned" />}
                      <h2 className="text-base font-semibold text-ink-900">{notice.title}</h2>
                    </div>
                    {/* Plain text with line breaks; the author's input is never rendered as HTML. */}
                    <p className="mt-2 whitespace-pre-line text-sm text-ink-700">{notice.content}</p>
                    <p className="mt-3 text-xs text-ink-500">
                      Published {formatDate(notice.publishFrom ?? notice.publishedAt)}
                    </p>
                  </CardBody>
                </Card>
              </li>
            ))}
          </ul>
        )}
      </PortalQuery>
    </PageContainer>
  )
}
