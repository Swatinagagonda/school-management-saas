import { useQuery } from '@tanstack/react-query'
import { CalendarDays } from 'lucide-react'
import { fetchTimetable, scopeKey } from '@/api/endpoints/portal'
import { EmptyState } from '@/components/ui/States'
import { TimetableGrid } from '@/features/timetable/TimetableGrid'
import { PortalQuery } from './PortalQuery'
import { usePortalScope } from './usePortalScope'

/**
 * The student's section timetable, drawn by the same grid the staff screens
 * use -- read-only, because no click handlers are passed.
 */
export function PortalTimetablePage() {
  const scope = usePortalScope()
  const query = useQuery({ queryKey: [...scopeKey(scope), 'timetable'], queryFn: () => fetchTimetable(scope) })

  return (
    <PortalQuery
      query={query}
      subject="a timetable for this session"
      isEmpty={(grid) => grid.slots.length === 0 || grid.entries.length === 0}
      empty={
        <EmptyState
          title="No timetable yet"
          description="The school has not published a timetable for this class."
          icon={<CalendarDays className="size-6" aria-hidden="true" />}
        />
      }
    >
      {(grid) => (
        <div className="space-y-3">
          <p className="text-sm text-ink-500">
            {grid.scopeName} -- {grid.sessionName}
          </p>
          <TimetableGrid grid={grid} />
        </div>
      )}
    </PortalQuery>
  )
}
