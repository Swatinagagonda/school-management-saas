import { Lock, TriangleAlert } from 'lucide-react'
import { useAuth } from '@/features/auth/AuthProvider'
import { showDate } from '@/lib/dates'
import { useSubscription } from './useSubscription'

/**
 * Says plainly when the school's plan has ended (owner, 2026-11-07).
 *
 * Read-only: shown to everyone, since nobody can save -- you can still view
 * and download everything. Ended but in its grace days: shown to whoever runs
 * the school, with the day it turns read-only.
 */
export function PlanBanner() {
  const { can } = useAuth()
  const { data } = useSubscription()
  if (!data) return null

  if (data.phase === 'READ_ONLY') {
    return (
      <div role="status" className="flex items-start gap-2.5 border-b border-danger-100 bg-danger-50 px-4 py-2.5 text-sm text-danger-700 sm:px-6 lg:px-8">
        <Lock className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
        <p>
          <span className="font-semibold">Read-only.</span> The plan ended on {showDate(data.endsOn)}. You can view and
          download everything, but not add or change anything. Contact us to renew.
        </p>
      </div>
    )
  }
  if (data.phase === 'EXPIRED' && can('school:configure')) {
    return (
      <div role="status" className="flex items-start gap-2.5 border-b border-warning-100 bg-warning-50 px-4 py-2.5 text-sm text-warning-700 sm:px-6 lg:px-8">
        <TriangleAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
        <p>
          Your plan ended on {showDate(data.endsOn)}. Everything works until {showDate(data.readOnlyFrom)}; after that the
          school becomes read-only. Contact us to renew.
        </p>
      </div>
    )
  }
  return null
}
