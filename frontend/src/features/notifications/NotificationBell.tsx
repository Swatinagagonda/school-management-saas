import { useQuery } from '@tanstack/react-query'
import { Bell } from 'lucide-react'
import { Link } from 'react-router-dom'
import { fetchUnreadCount } from '@/api/endpoints/notifications'

/** Above this the badge reads "9+"; the exact number stops being useful. */
const BADGE_CAP = 9

/**
 * The unread badge in the header (NOT-3).
 *
 * Polls the dedicated count endpoint rather than the inbox, so the header
 * costs one integer rather than a page of notifications on every refresh.
 *
 * Sixty seconds is deliberately unhurried. An in-app notification is not a
 * chat message, and a school with three hundred staff refreshing every five
 * seconds would generate more load than the rest of the product combined.
 *
 * `to` is where the inbox lives for this shell: the portal has its own.
 */
export function NotificationBell({ to = '/notifications' }: { to?: string } = {}) {
  const countQuery = useQuery({
    queryKey: ['notifications', 'unread-count'],
    queryFn: fetchUnreadCount,
    refetchInterval: 60_000,
    // A failed count must not surface an error in the header; the bell simply
    // shows no badge.
    retry: false,
  })

  const unread = countQuery.data?.unread ?? 0
  const label = unread > 0 ? `Notifications, ${unread} unread` : 'Notifications'

  return (
    <Link
      to={to}
      aria-label={label}
      className="relative flex size-10 items-center justify-center rounded-lg text-ink-500 transition-colors hover:bg-ink-100 hover:text-ink-900"
    >
      <Bell className="size-5" aria-hidden="true" />

      {unread > 0 && (
        <span
          className="absolute right-1 top-1 flex min-w-4 items-center justify-center rounded-full bg-danger-600 px-1 text-[10px] font-semibold leading-4 text-white ring-2 ring-white"
          // The count is already in the link's aria-label, so announcing it
          // again here would read it twice.
          aria-hidden="true"
        >
          {unread > BADGE_CAP ? `${BADGE_CAP}+` : unread}
        </span>
      )}
    </Link>
  )
}
