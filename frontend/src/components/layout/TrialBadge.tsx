import { useQuery } from '@tanstack/react-query'
import { Clock3, X } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { fetchDashboard } from '@/api/endpoints/schoolAdmin'
import { useAuth } from '@/features/auth/AuthProvider'
import { useSubscription } from '@/features/subscription/useSubscription'
import { cn } from '@/lib/cn'
import { showDate } from '@/lib/dates'

/**
 * How long is left on the trial, as a badge beside the session.
 *
 * It used to be a full-width banner on the dashboard, which spent a whole row
 * of the screen restating one number every single day. A badge keeps it in
 * view -- a trial quietly expiring is a bad surprise -- while the detail,
 * which is read once or twice in a month, moves into a popup.
 *
 * Shares the dashboard's query key, so on the dashboard this costs no extra
 * request; elsewhere it is one cached call for people who can see the plan.
 */
export function TrialBadge() {
  const { can } = useAuth()
  const [open, setOpen] = useState(false)
  const rootRef = useRef<HTMLDivElement>(null)

  const admin = useQuery({
    queryKey: ['dashboard', 'admin'],
    queryFn: fetchDashboard,
    enabled: can('dashboard:admin'),
    staleTime: 5 * 60_000,
  })
  // When the trial or the paid plan ends, and whether to warn (owner, 2026-11-07).
  const plan = useSubscription()

  useEffect(() => {
    if (!open) return
    function onPointerDown(event: PointerEvent) {
      if (!rootRef.current?.contains(event.target as Node)) setOpen(false)
    }
    function onKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') setOpen(false)
    }
    document.addEventListener('pointerdown', onPointerDown)
    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('pointerdown', onPointerDown)
      document.removeEventListener('keydown', onKeyDown)
    }
  }, [open])

  const data = admin.data
  const status = plan.data
  // "Your plan ends in N days": the school admin, within the warning days of the end.
  if (!can('dashboard:admin') || !status?.warn || status.daysLeft == null || status.daysLeft < 0) return null
  const days = status.daysLeft
  const trial = status.phase === 'TRIAL'

  // Urgency rises as the trial runs out; the words never nag.
  const tone =
    days <= 3
      ? 'border-danger-200 bg-danger-50 text-danger-700 hover:bg-danger-100'
      : days <= 7
        ? 'border-warning-200 bg-warning-50 text-warning-700 hover:bg-warning-100'
        : 'border-warning-200/70 bg-warning-50/70 text-warning-700 hover:bg-warning-100'

  const headline = days === 0
    ? (trial ? 'Trial ends today' : 'Plan ends today')
    : `Your plan ends in ${days} day${days === 1 ? '' : 's'}`
  // Shorter on a phone or a small tablet, where the top bar is full (Step E).
  const short = days === 0 ? 'Ends today' : `${days} day${days === 1 ? '' : 's'}`

  return (
    <div ref={rootRef} className="relative">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        aria-expanded={open}
        aria-haspopup="dialog"
        className={cn(
          'inline-flex h-9 items-center gap-1.5 rounded-lg border px-2.5 text-xs font-medium transition-colors',
          tone,
        )}
      >
        <Clock3 className="size-3.5" aria-hidden="true" />
        <span className="whitespace-nowrap md:hidden">{short}</span>
        <span className="hidden whitespace-nowrap md:inline">{headline}</span>
      </button>

      {open && (
        <div
          role="dialog"
          aria-label="Trial and plan"
          className="absolute right-0 top-full z-40 mt-1.5 w-72 rounded-xl border border-ink-200 bg-white p-4 shadow-overlay"
        >
          <div className="flex items-start justify-between gap-3">
            <p className="text-sm font-semibold text-ink-900">{headline}</p>
            <button
              type="button"
              onClick={() => setOpen(false)}
              className="-mr-1 -mt-1 rounded p-1 text-ink-400 hover:text-ink-700"
              aria-label="Close"
            >
              <X className="size-4" aria-hidden="true" />
            </button>
          </div>

          <p className="mt-1.5 text-sm text-ink-600">
            You are on the <span className="font-medium text-ink-900">{status.planName}</span> plan
            {trial ? ' trial' : ''}. It runs until {showDate(status.endsOn)}; contact us to renew.
          </p>

          {data && <dl className="mt-3 space-y-1.5 border-t border-ink-100 pt-3 text-sm">
            <div className="flex justify-between gap-3">
              <dt className="text-ink-500">Campuses</dt>
              <dd className="font-medium text-ink-900 tabular">
                {data.usage.campuses} of {data.usage.maxCampuses}
              </dd>
            </div>
            <div className="flex justify-between gap-3">
              <dt className="text-ink-500">Active users</dt>
              <dd className="font-medium text-ink-900 tabular">{data.usage.activeUsers}</dd>
            </div>
            {/* The plan's ceiling, not a count: the dashboard's own student
                tile has the live figure, and two numbers claiming to be the
                same thing is how a dashboard loses trust. */}
            {data.subscription.maxStudents != null && (
              <div className="flex justify-between gap-3">
                <dt className="text-ink-500">Student limit</dt>
                <dd className="font-medium text-ink-900 tabular">{data.subscription.maxStudents}</dd>
              </div>
            )}
          </dl>}

          <Link
            to="/settings/school"
            onClick={() => setOpen(false)}
            className="mt-3 inline-flex text-sm font-medium text-brand-700 hover:text-brand-800"
          >
            School &amp; plan settings
          </Link>
        </div>
      )}
    </div>
  )
}
