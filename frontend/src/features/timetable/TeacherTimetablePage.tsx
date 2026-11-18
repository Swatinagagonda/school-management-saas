import { useQuery } from '@tanstack/react-query'
import { useAuth } from '@/features/auth/AuthProvider'
import { UserRound } from 'lucide-react'
import { useState } from 'react'
import { fetchTeachers } from '@/api/endpoints/staff'
import { fetchMyTimetable, fetchTeacherTimetable } from '@/api/endpoints/timetable'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { TimetableGrid } from './TimetableGrid'

/**
 * One teacher's week (TTB-4).
 *
 * The same records as the section grid, read from the other direction: where
 * that view asks "what does this class do on Tuesday?", this one asks "where
 * is Mr Khan at 10am?". Read-only -- a lesson belongs to a section, so editing
 * happens there, and offering an edit here would invite someone to move a
 * lesson out from under a class without seeing that class's week.
 */
export function TeacherTimetablePage() {
  const [staffId, setStaffId] = useState('')

  // The teacher list is staff records (staff:read): not asked for by someone who may not read them (2026-11-18).
  const { can } = useAuth()
  const teachersQuery = useQuery({ queryKey: ['staff', 'teachers'], queryFn: fetchTeachers, enabled: can('staff:read') })

  // Someone who may not read the staff list (a teacher) sees their own week (owner, 2026-11-18):
  // the server finds it from the account, so no teacher id is ever sent.
  const mine = !can('staff:read')
  const showing = mine || Boolean(staffId)
  const gridQuery = useQuery({
    queryKey: mine ? ['timetable', 'mine'] : ['timetable', 'teacher', staffId],
    queryFn: () => (mine ? fetchMyTimetable() : fetchTeacherTimetable(staffId)),
    enabled: showing,
  })

  const grid = gridQuery.data

  return (
    <PageContainer width="wide">
      <PageHeader
        title={mine ? 'My timetable' : 'Teacher timetable'}
        description={mine
          ? 'Your week this school year, hour by hour, across every class you teach.'
          : 'Where a teacher is, hour by hour, across every class they teach.'}
        action={mine
          ? <PrintLink to="/print/timetable?mine=1" label="Print" />
          : staffId ? <PrintLink to={`/print/timetable?staffId=${staffId}`} label="Print" /> : undefined}
      />

      {!mine && (
      <Card className="mb-6">
        <CardBody>
          <label htmlFor="teacher" className="mb-1.5 block text-sm font-medium text-ink-700">
            Teacher
          </label>
          <select
            id="teacher"
            value={staffId}
            onChange={(event) => setStaffId(event.target.value)}
            className={`${fieldStyles} sm:max-w-xs`}
          >
            <option value="">Select a teacher</option>
            {(teachersQuery.data ?? []).map((teacher) => (
              <option key={teacher.id} value={teacher.id}>
                {teacher.fullName}
              </option>
            ))}
          </select>
        </CardBody>
      </Card>
      )}

      {!showing && (
        <Card>
          <CardBody>
            <EmptyState
              title="Choose a teacher"
              description="Their weekly timetable appears here."
              icon={<UserRound className="size-6" aria-hidden="true" />}
            />
          </CardBody>
        </Card>
      )}

      {showing && gridQuery.isPending && (
        <Card>
          <CardBody>
            <TableSkeleton rows={5} columns={4} />
          </CardBody>
        </Card>
      )}

      {showing && gridQuery.isError && (
        <Card>
          <CardBody>
            <ErrorState
              message="That timetable could not be loaded."
              onRetry={() => void gridQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}

      {grid && grid.slots.length === 0 && (
        <Card>
          <CardBody>
            <EmptyState
              title="No periods defined yet"
              description="A timetable needs its period timings first."
              icon={<UserRound className="size-6" aria-hidden="true" />}
            />
          </CardBody>
        </Card>
      )}

      {grid && grid.slots.length > 0 && (
        <>
          {grid.entries.length === 0 && (
            <p className="mb-4 rounded-lg border border-ink-200 bg-white px-4 py-3 text-sm text-ink-500">
              {grid.scopeName} has no lessons scheduled this session.
            </p>
          )}
          <TimetableGrid grid={grid} />
        </>
      )}
    </PageContainer>
  )
}
