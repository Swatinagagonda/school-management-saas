import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Bell,
  BookOpenCheck,
  CalendarOff,
  CalendarX,
  CheckCheck,
  FileCheck2,
  Megaphone,
  Receipt,
  Settings,
} from 'lucide-react'
import type { ReactNode } from 'react'
import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  fetchChannelStatus,
  fetchNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from '@/api/endpoints/notifications'
import type { NotificationResponse, NotificationType } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'

const ICONS: Record<NotificationType, ReactNode> = {
  NOTICE: <Megaphone className="size-4" aria-hidden="true" />,
  ATTENDANCE_ABSENCE: <CalendarX className="size-4" aria-hidden="true" />,
  INVOICE_GENERATED: <Receipt className="size-4" aria-hidden="true" />,
  RESULT_PUBLISHED: <FileCheck2 className="size-4" aria-hidden="true" />,
  RESULT_CORRECTED: <FileCheck2 className="size-4" aria-hidden="true" />,
  LEAVE: <CalendarOff className="size-4" aria-hidden="true" />,
  HOMEWORK: <BookOpenCheck className="size-4" aria-hidden="true" />,
  ANNOUNCEMENT: <Megaphone className="size-4" aria-hidden="true" />,
  SYSTEM: <Settings className="size-4" aria-hidden="true" />,
}

function formatWhen(value: string): string {
  return new Date(value).toLocaleString('en-IN', {
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  })
}

/**
 * The caller's inbox (NOT-3).
 *
 * Opening an item marks it read and then follows its link, which is what
 * people expect and what keeps the badge honest. Read state is per person --
 * there is no shared "the office has seen this".
 */
export function InboxPage() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  // In the portal these are "My alerts" (owner, 2026-11-06), apart from the school's Notices.
  const inPortal = useLocation().pathname.startsWith('/portal')

  const [unreadOnly, setUnreadOnly] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const inboxQuery = useQuery({
    queryKey: ['notifications', 'inbox', unreadOnly],
    queryFn: () => fetchNotifications(unreadOnly),
  })

  const channelsQuery = useQuery({
    queryKey: ['notifications', 'channels'],
    queryFn: fetchChannelStatus,
  })

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: ['notifications'] })

  const markRead = useMutation({ mutationFn: markNotificationRead, onSuccess: invalidate })
  const markAll = useMutation({ mutationFn: markAllNotificationsRead, onSuccess: invalidate })

  async function open(notification: NotificationResponse) {
    setError(null)
    try {
      if (!notification.read) {
        await markRead.mutateAsync(notification.id)
      }
      if (notification.link) {
        navigate(notification.link)
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not open that notification')
    }
  }

  const items = inboxQuery.data?.content ?? []
  const hasUnread = items.some((item) => !item.read)

  return (
    <PageContainer width="narrow">
      <PageHeader
        title={inPortal ? 'My alerts' : 'Notifications'}
        description={inPortal ? 'Messages just for you: absences, results, homework and fees. School announcements are under Notices.' : 'Everything the school has sent you.'}
        action={
          <Button
            variant="secondary"
            disabled={!hasUnread}
            isLoading={markAll.isPending}
            onClick={() => void markAll.mutateAsync()}
            leftIcon={<CheckCheck className="size-4" aria-hidden="true" />}
          >
            Mark all read
          </Button>
        }
      />

      {channelsQuery.data?.inAppOnly && (
        <p className="mb-4 rounded-lg border border-ink-200 bg-white px-4 py-3 text-sm text-ink-500">
          Notifications are delivered in-app only. Email, SMS and WhatsApp are not
          configured, so nothing is sent on those channels.
        </p>
      )}

      {error && (
        <div
          className="mb-4 rounded-lg border border-danger-100 bg-danger-50 px-4 py-3 text-sm text-danger-600"
          role="alert"
        >
          {error}
        </div>
      )}

      <div className="mb-4 flex gap-2">
        <Button
          size="sm"
          variant={unreadOnly ? 'secondary' : 'primary'}
          onClick={() => setUnreadOnly(false)}
        >
          All
        </Button>
        <Button
          size="sm"
          variant={unreadOnly ? 'primary' : 'secondary'}
          onClick={() => setUnreadOnly(true)}
        >
          Unread
        </Button>
      </div>

      <Card>
        <CardBody className="p-0">
          {inboxQuery.isPending && <TableSkeleton rows={4} columns={2} />}

          {inboxQuery.isError && (
            <ErrorState
              message="Your notifications could not be loaded."
              onRetry={() => void inboxQuery.refetch()}
            />
          )}

          {inboxQuery.isSuccess && items.length === 0 && (
            <EmptyState
              title={unreadOnly ? 'Nothing unread' : 'No notifications yet'}
              description={
                unreadOnly
                  ? 'You are up to date.'
                  : 'Notices and school events you are told about will appear here.'
              }
              icon={<Bell className="size-6" aria-hidden="true" />}
            />
          )}

          {inboxQuery.isSuccess && items.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {items.map((item) => (
                <li key={item.id}>
                  <button
                    type="button"
                    onClick={() => void open(item)}
                    className="flex w-full items-start gap-3 px-5 py-4 text-left transition-colors hover:bg-ink-50"
                  >
                    <span
                      className={
                        item.read
                          ? 'mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full bg-ink-100 text-ink-400'
                          : 'mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full bg-brand-50 text-brand-600'
                      }
                    >
                      {ICONS[item.type]}
                    </span>

                    <span className="min-w-0 flex-1">
                      <span className="flex items-center gap-2">
                        <span
                          className={
                            item.read
                              ? 'truncate text-sm text-ink-700'
                              : 'truncate text-sm font-semibold text-ink-900'
                          }
                        >
                          {item.title}
                        </span>
                        {/* Unread is carried in text as well as colour. */}
                        {!item.read && (
                          <span className="shrink-0 rounded-full bg-brand-600 px-1.5 py-0.5 text-[10px] font-medium text-white">
                            New
                          </span>
                        )}
                      </span>
                      {/* No `block` here: line-clamp sets its own display, and
                          adding one overrides it, which silently turns the
                          two-line preview into the whole notice body. */}
                      <span className="mt-0.5 line-clamp-2 text-sm text-ink-500">
                        {item.body}
                      </span>
                      <span className="mt-1 block text-xs text-ink-500">
                        {formatWhen(item.createdAt)}
                      </span>
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </PageContainer>
  )
}
