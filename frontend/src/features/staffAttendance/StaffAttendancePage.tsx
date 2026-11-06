import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { FileBarChart, QrCode, UserCheck } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchStaffDay, markStaffDay } from '@/api/endpoints/staffAttendance'
import type { StaffAttendanceStatus, StaffDayEntry } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { localToday } from '@/lib/dates'
import { useSaved } from '@/lib/useSaved'
import { CheckinSettingsCard } from './CheckinSettingsCard'
import { STATUS_LABELS, STATUS_ORDER, scanFromLine, timeOf } from './labels'

/**
 * The staff register for a day: who scanned in and when, and the fallback for
 * marking anyone by hand -- no card, a phone that was not to hand, or a
 * correction.
 */
export function StaffAttendancePage() {
  const { can } = useAuth()
  const canMark = can('staff_attendance:mark')
  const queryClient = useQueryClient()
  const toast = useToast()
  const [date, setDate] = useState(localToday())
  // Changes not yet saved, by staff id. The server's answer is the rest.
  const [edits, setEdits] = useState<Record<string, StaffAttendanceStatus>>({})
  const [error, setError] = useState<string | null>(null)

  const day = useQuery({ queryKey: ['staff-attendance', 'day', date], queryFn: () => fetchStaffDay(date) })

  const button = useSaved()
  const save = useMutation({
    mutationFn: () =>
      markStaffDay({
        date,
        entries: Object.entries(edits).map(([staffId, status]) => ({ staffId, status })),
      }),
    onSuccess: (board) => {
      queryClient.setQueryData(['staff-attendance', 'day', date], board)
      void queryClient.invalidateQueries({ queryKey: ['staff-attendance', 'day', 'today'] })
      setEdits({})
      button.markSaved()
      toast.success('Staff attendance saved.')
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not save staff attendance.'),
  })

  const board = day.data
  const changed = Object.keys(edits).length
  const statusOf = (entry: StaffDayEntry) => edits[entry.staffId] ?? entry.status ?? null

  function markUnmarkedAbsent() {
    if (!board) return
    const next = { ...edits }
    for (const entry of board.staff) {
      if (statusOf(entry) == null) next[entry.staffId] = 'ABSENT'
    }
    setEdits(next)
  }

  return (
    <PageContainer>
      <PageHeader
        title="Staff attendance"
        description="Who came in today, and when. Scan ID cards, or mark anyone by hand."
        action={
          <div className="flex flex-wrap gap-2">
            {/* Straight to this month's staff attendance, already run, ready to print or download as PDF or
                Excel (owner, 2026-11-06); before, this opened the Reports list with nothing chosen. */}
            <Link
              to={`/reports?report=staff-attendance-daily&from=${date.slice(0, 8)}01&to=${date}`}
              className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-ink-200 px-3 text-sm font-medium text-brand-700 hover:bg-brand-50"
            >
              <FileBarChart className="size-4" aria-hidden="true" />
              Download report
            </Link>
            {canMark && (
              <Link
                to="/scan"
                className="inline-flex min-h-9 items-center gap-1.5 rounded-lg bg-brand-600 px-3 text-sm font-semibold text-white hover:bg-brand-700"
              >
                <QrCode className="size-4" aria-hidden="true" />
                Scan cards
              </Link>
            )}
          </div>
        }
      />

      <div className="mb-4 flex flex-wrap items-end gap-4">
        <div className="w-44">
          <label htmlFor="staff-day" className="mb-1 block text-xs font-medium text-ink-600">Date</label>
          <input
            id="staff-day"
            type="date"
            className={fieldStyles}
            value={date}
            max={localToday()}
            onChange={(e) => {
              setDate(e.target.value)
              setEdits({})
              setError(null)
            }}
          />
        </div>
        {board && (
          <p className="pb-2 text-sm text-ink-600">
            <span className="font-semibold text-ink-900">{board.atSchool}</span> at school ·{' '}
            <span className="font-semibold text-ink-900">{board.notMarked}</span> not marked · late after{' '}
            {board.lateAfter.slice(0, 5)}
          </p>
        )}
      </div>

      {error && <Alert tone="danger" className="mb-4">{error}</Alert>}

      <Card>
        <CardHeader title="Register" icon={<UserCheck className="size-[18px]" aria-hidden="true" />} />
        <CardBody className="p-0">
          {day.isPending && <TableSkeleton rows={5} columns={3} />}
          {day.isError && (
            <ErrorState message="Staff attendance could not be loaded." onRetry={() => void day.refetch()} />
          )}
          {board && board.staff.length === 0 && (
            <EmptyState title="No active staff" description="Add staff under Teachers & staff first." />
          )}
          {board && board.staff.length > 0 && (
            <ul className="divide-y divide-ink-100">
              {board.staff.map((entry) => {
                const status = statusOf(entry)
                return (
                  <li key={entry.staffId} className="flex flex-wrap items-center gap-3 px-4 py-3 sm:px-5">
                    <PersonPhoto name={entry.name} photoUrl={entry.photoUrl} />
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-medium text-ink-900">{entry.name}</p>
                      <p className="truncate text-xs text-ink-500">
                        {entry.designation}
                        {entry.checkInAt ? ` · in at ${timeOf(entry.checkInAt)}` : ''}
                      </p>
                      {scanFromLine(entry.scanFrom) && (
                        <p className="text-xs break-words text-ink-500">Scanned {scanFromLine(entry.scanFrom)}</p>
                      )}
                    </div>
                    {entry.source === 'QR' && <Badge tone="info">Scanned</Badge>}
                    {entry.source === 'LEAVE' && <Badge tone="neutral">Leave request</Badge>}
                    <select
                      aria-label={`Attendance for ${entry.name}`}
                      className={`${fieldStyles} w-36`}
                      value={status ?? ''}
                      disabled={!canMark}
                      onChange={(e) =>
                        setEdits({ ...edits, [entry.staffId]: e.target.value as StaffAttendanceStatus })
                      }
                    >
                      {status == null && <option value="">Not marked</option>}
                      {STATUS_ORDER.map((s) => (
                        <option key={s} value={s}>{STATUS_LABELS[s]}</option>
                      ))}
                    </select>
                  </li>
                )
              })}
            </ul>
          )}
        </CardBody>
      </Card>

      {canMark && board && board.staff.length > 0 && (
        <div className="mt-4 flex flex-wrap gap-2">
          <Button onClick={() => { setError(null); save.mutate() }} isLoading={save.isPending} disabled={changed === 0} saved={button.saved}>
            {changed === 0 ? 'Save' : `Save ${changed} change${changed === 1 ? '' : 's'}`}
          </Button>
          <Button variant="secondary" onClick={markUnmarkedAbsent} disabled={board.notMarked === 0}>
            Mark everyone not marked as absent
          </Button>
          {changed > 0 && <Button variant="ghost" onClick={() => setEdits({})}>Discard changes</Button>}
        </div>
      )}

      {can('school:configure') && (
        <div className="mt-8">
          <CheckinSettingsCard />
        </div>
      )}
    </PageContainer>
  )
}
