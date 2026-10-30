import { useQuery } from '@tanstack/react-query'
import { Inbox, Plus } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { fetchEnquiries, fetchEnquiryCounts } from '@/api/endpoints/enquiries'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardHeader } from '@/components/ui/Card'
import { ErrorState } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'
import { localToday } from '@/lib/dates'
import { showPhone } from '@/lib/phone'
import { EnquiryDialog } from './EnquiryDialog'
import { EnquiryFormDialog } from './EnquiryFormDialog'
import { childName, ENQUIRY_STATUS_LABELS, ENQUIRY_STATUS_TONES, parentName, visitLine } from './labels'

/** Rows on the card before "See all" takes over. */
const CARD_ROWS = 5

/**
 * The dashboard's enquiries card, for whoever reads enquiries: how many are
 * open, and the first few -- booked visits first, soonest first, then the
 * newest. A row opens the same enquiry window as the Enquiries page; only
 * those who manage enquiries can change one or record a new one.
 */
export function EnquiriesCard() {
  const { can } = useAuth()
  const canManage = can('enquiry:manage')
  const canAdmit = canManage && can('student:create')
  const [openId, setOpenId] = useState<string | null>(null)
  const [recording, setRecording] = useState(false)

  const list = useQuery({
    queryKey: ['enquiries', 'open', CARD_ROWS],
    queryFn: () => fetchEnquiries({ open: true, size: CARD_ROWS }),
  })
  const counts = useQuery({ queryKey: ['enquiries', 'counts'], queryFn: fetchEnquiryCounts })
  const rows = list.data?.content ?? []
  const open = counts.data?.open ?? list.data?.totalElements ?? 0
  const today = localToday()

  return (
    <Card className="min-w-0" data-testid="enquiries-card">
      <CardHeader
        icon={<Inbox className="size-[18px]" aria-hidden="true" />}
        title={
          <span className="flex items-center gap-2">
            Enquiries
            {open > 0 && ' '}
            {open > 0 && <Badge tone="info">{open}{' '}<span className="sr-only">open</span></Badge>}
          </span>
        }
        action={
          <span className="flex items-center gap-3">
            {canManage && (
              // Only the + on a phone, so the title keeps its room; its name stays the same.
              <Button size="sm" variant="secondary" aria-label="Record enquiry" onClick={() => setRecording(true)}
                leftIcon={<Plus className="size-4" aria-hidden="true" />}>
                <span className="hidden sm:inline">Record enquiry</span>
              </Button>
            )}
            <Link to="/enquiries" aria-label="See all enquiries" className="text-sm font-medium text-brand-700 hover:text-brand-800">
              See all
            </Link>
          </span>
        }
      />
      {counts.data && open > 0 && (
        <p className="px-5 pt-3 pb-1 text-xs text-ink-600">
          New {counts.data.byStatus.NEW} · Contacted {counts.data.byStatus.CONTACTED} · Visit booked {counts.data.byStatus.VISIT_BOOKED}
        </p>
      )}
      {list.isPending ? (
        <p className="px-5 py-4 text-sm text-ink-600">Loading…</p>
      ) : list.isError ? (
        <ErrorState message="Enquiries could not be loaded." onRetry={() => void list.refetch()} />
      ) : rows.length === 0 ? (
        <p className="px-5 py-4 text-sm text-ink-600">No open enquiries.</p>
      ) : (
        <>
          <ul className="divide-y divide-ink-100" aria-label="Open enquiries">
            {rows.map((e) => {
              const visit = visitLine(e, today)
              return (
                <li key={e.id}>
                  <button
                    type="button"
                    onClick={() => setOpenId(e.id)}
                    aria-label={`${childName(e)}, ${ENQUIRY_STATUS_LABELS[e.status]}${visit ? `, ${visit}` : ''}`}
                    className="flex w-full items-center gap-3 px-5 py-3 text-left hover:bg-ink-50"
                  >
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-medium text-ink-900">
                        {childName(e)}
                        {e.className && <span className="font-normal text-ink-600"> · {e.className}</span>}
                      </p>
                      <p className="truncate text-xs text-ink-600">
                        {parentName(e)} · {showPhone(e.phone)}
                      </p>
                    </div>
                    <div className="flex shrink-0 flex-col items-end gap-1">
                      <Badge tone={ENQUIRY_STATUS_TONES[e.status]}>{ENQUIRY_STATUS_LABELS[e.status]}</Badge>
                      {visit && (
                        // A visit day gone by and still booked: the office has not followed it up.
                        <span className={cn('text-xs font-medium', e.visitOn! < today ? 'text-warning-700' : 'text-ink-700')}>{visit}</span>
                      )}
                    </div>
                  </button>
                </li>
              )
            })}
          </ul>
          {open > rows.length && (
            <Link to="/enquiries" className="block border-t border-ink-100 px-5 py-2.5 text-center text-sm font-medium text-brand-700 hover:bg-ink-50">
              {open - rows.length} more open
            </Link>
          )}
        </>
      )}
      {openId && (
        <EnquiryDialog key={openId} enquiryId={openId} canManage={canManage} canAdmit={canAdmit} onClose={() => setOpenId(null)} />
      )}
      {canManage && (
        <EnquiryFormDialog key={recording ? 'open' : 'closed'} open={recording} onClose={() => setRecording(false)} />
      )}
    </Card>
  )
}
