import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, CheckCheck, ClipboardCheck, Lock } from 'lucide-react'
import { useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchRoster, markAttendance } from '@/api/endpoints/attendance'
import { fetchSections } from '@/api/endpoints/academics'
import type { AttendanceStatus } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { cn } from '@/lib/cn'

/**
 * Statuses in the order a teacher reaches for them.
 *
 * Present first because it is the overwhelming majority of taps, then absent,
 * then the exceptions. Each carries a single-letter shorthand so the buttons
 * stay legible at phone width without wrapping.
 */
const STATUS_OPTIONS: { value: AttendanceStatus; label: string; short: string }[] = [
  { value: 'PRESENT', label: 'Present', short: 'P' },
  { value: 'ABSENT', label: 'Absent', short: 'A' },
  { value: 'LATE', label: 'Late', short: 'L' },
  { value: 'HALF_DAY', label: 'Half day', short: 'H' },
  { value: 'EXCUSED', label: 'Excused', short: 'E' },
]

const STATUS_STYLES: Record<AttendanceStatus, string> = {
  PRESENT: 'bg-success-600 text-white border-success-600',
  ABSENT: 'bg-danger-600 text-white border-danger-600',
  LATE: 'bg-warning-500 text-white border-warning-500',
  HALF_DAY: 'bg-info-500 text-white border-info-500',
  EXCUSED: 'bg-ink-500 text-white border-ink-500',
}

function today(): string {
  return new Date().toISOString().slice(0, 10)
}

/**
 * Taking the daily register.
 *
 * Built for speed on a phone: a teacher marks forty children while standing
 * up, so every status is one tap, "mark all present" handles the common case
 * in one, and nothing is submitted until they say so.
 */
export function MarkAttendancePage() {
  const queryClient = useQueryClient()
  const [params, setParams] = useSearchParams()

  const sectionId = params.get('sectionId') ?? ''
  const date = params.get('date') ?? today()

  const [marks, setMarks] = useState<Record<string, AttendanceStatus>>({})
  const [error, setError] = useState<string | null>(null)
  const [saved, setSaved] = useState<string | null>(null)

  const sectionsQuery = useQuery({
    queryKey: ['academics', 'sections'],
    queryFn: fetchSections,
  })

  const rosterQuery = useQuery({
    queryKey: ['attendance', 'roster', sectionId, date],
    queryFn: () => fetchRoster(sectionId, date),
    enabled: Boolean(sectionId),
  })

  // Seed the local edits from whatever is already saved, so an existing
  // register opens showing its real state rather than blank.
  useEffect(() => {
    if (!rosterQuery.data) return
    const seeded: Record<string, AttendanceStatus> = {}
    for (const entry of rosterQuery.data.students) {
      if (entry.status) seeded[entry.studentId] = entry.status
    }
    setMarks(seeded)
    setSaved(null)
  }, [rosterQuery.data])

  const roster = rosterQuery.data
  const students = useMemo(() => roster?.students ?? [], [roster])

  const markedCount = students.filter((s) => marks[s.studentId]).length
  const allMarked = students.length > 0 && markedCount === students.length

  function setStatus(studentId: string, status: AttendanceStatus) {
    setMarks((current) => ({ ...current, [studentId]: status }))
    setSaved(null)
  }

  function markAllPresent() {
    const all: Record<string, AttendanceStatus> = {}
    for (const entry of students) all[entry.studentId] = 'PRESENT'
    setMarks(all)
    setSaved(null)
  }

  const submit = useMutation({
    mutationFn: () =>
      markAttendance({
        sectionId,
        date,
        // flatMap rather than filter+map: filtering does not narrow the
        // lookup's type, so the payload would still be typed as possibly
        // undefined. Unmarked students are simply omitted -- the server
        // leaves their existing row alone.
        records: students.flatMap((entry) => {
          const status = marks[entry.studentId]
          return status ? [{ studentId: entry.studentId, status }] : []
        }),
        override: false,
      }),
    onSuccess: (result) => {
      void queryClient.invalidateQueries({ queryKey: ['attendance'] })
      setSaved(
        `Saved: ${result.present} present, ${result.absent} absent, ` +
          `${result.late} late, ${result.halfDay} half day, ${result.excused} excused.`,
      )
    },
  })

  async function onSubmit() {
    setError(null)
    try {
      await submit.mutateAsync()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not save this register.')
    }
  }

  const selectStyles =
    'w-full rounded-md border border-ink-300 bg-white px-3 py-2 text-sm text-ink-900'

  return (
    <PageContainer>
      <PageHeader
        title="Take attendance"
        description="Mark today's register. Re-saving updates it; it never creates duplicates."
      />

      <Card className="mb-6">
        <CardBody>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="section" className="block text-sm font-medium text-ink-700">
                Section
              </label>
              <select
                id="section"
                className={selectStyles}
                value={sectionId}
                onChange={(e) => {
                  const next = new URLSearchParams(params)
                  next.set('sectionId', e.target.value)
                  setParams(next)
                }}
              >
                <option value="">Choose a section</option>
                {sectionsQuery.data?.map((section) => (
                  <option key={section.id} value={section.id}>
                    {section.displayName}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <label htmlFor="date" className="block text-sm font-medium text-ink-700">
                Date
              </label>
              <input
                id="date"
                type="date"
                className={selectStyles}
                value={date}
                max={today()}
                onChange={(e) => {
                  const next = new URLSearchParams(params)
                  next.set('date', e.target.value)
                  setParams(next)
                }}
              />
            </div>
          </div>
        </CardBody>
      </Card>

      {error && (
        <div
          role="alert"
          className="mb-4 flex items-start gap-2 rounded-md border border-danger-100 bg-danger-50 px-3 py-2.5 text-sm text-danger-700"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}

      {saved && (
        <div
          role="status"
          className="mb-4 flex items-start gap-2 rounded-md border border-success-100 bg-success-50 px-3 py-2.5 text-sm text-success-700"
        >
          <CheckCheck className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{saved}</span>
        </div>
      )}

      {!sectionId && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<ClipboardCheck className="size-6" aria-hidden="true" />}
              title="Choose a section"
              description="Pick a section above to load its register."
            />
          </CardBody>
        </Card>
      )}

      {sectionId && rosterQuery.isPending && (
        <Card>
          <CardBody className="p-0">
            <TableSkeleton rows={6} columns={2} />
          </CardBody>
        </Card>
      )}

      {sectionId && rosterQuery.isError && (
        <Card>
          <CardBody className="p-0">
            <ErrorState
              message={
                rosterQuery.error instanceof ApiError
                  ? rosterQuery.error.message
                  : 'An unexpected error occurred.'
              }
              onRetry={() => void rosterQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}

      {roster && !roster.markable && (
        <div className="mb-4 flex items-start gap-2 rounded-md border border-warning-100 bg-warning-50 px-3 py-2.5 text-sm text-warning-700">
          <Lock className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{roster.blockedReason}</span>
        </div>
      )}

      {roster && roster.students.length === 0 && (
        <Card>
          <CardBody className="p-0">
            <EmptyState
              icon={<ClipboardCheck className="size-6" aria-hidden="true" />}
              title="Nobody enrolled"
              description="This section has no students, so there is no register to take."
            />
          </CardBody>
        </Card>
      )}

      {roster && roster.students.length > 0 && (
        <Card>
          <CardHeader
            title={roster.sectionName}
            description={`${markedCount} of ${students.length} marked${
              roster.alreadyMarked ? ' · already saved once' : ''
            }`}
            action={
              <Button variant="secondary" size="sm" onClick={markAllPresent}>
                All present
              </Button>
            }
          />
          <CardBody className="p-0">
            <ul className="divide-y divide-ink-200">
              {students.map((entry) => (
                <li key={entry.studentId} className="px-4 py-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-ink-900">
                        {entry.studentName}
                      </p>
                      <p className="text-xs text-ink-500">
                        {entry.rollNumber ? `Roll ${entry.rollNumber} · ` : ''}
                        {entry.admissionNumber}
                      </p>
                    </div>

                    {!marks[entry.studentId] && <Badge tone="neutral">Not marked</Badge>}
                  </div>

                  <div className="mt-2 flex flex-wrap gap-1.5" role="group"
                       aria-label={`Attendance for ${entry.studentName}`}>
                    {STATUS_OPTIONS.map((option) => {
                      const active = marks[entry.studentId] === option.value
                      return (
                        <button
                          key={option.value}
                          type="button"
                          disabled={!roster.markable}
                          onClick={() => setStatus(entry.studentId, option.value)}
                          aria-pressed={active}
                          className={cn(
                            'min-w-11 rounded-md border px-2.5 py-1.5 text-xs font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-50',
                            active
                              ? STATUS_STYLES[option.value]
                              : 'border-ink-300 bg-white text-ink-600 hover:bg-ink-50',
                          )}
                        >
                          <span className="sm:hidden">{option.short}</span>
                          <span className="hidden sm:inline">{option.label}</span>
                        </button>
                      )
                    })}
                  </div>
                </li>
              ))}
            </ul>
          </CardBody>
        </Card>
      )}

      {roster && roster.students.length > 0 && (
        <div className="mt-6 flex flex-wrap items-center justify-between gap-3">
          <p className="text-xs text-ink-500">
            {allMarked
              ? 'Everyone is marked.'
              : `${students.length - markedCount} student(s) still unmarked — only marked students are saved.`}
          </p>
          <Button
            onClick={() => void onSubmit()}
            isLoading={submit.isPending}
            disabled={!roster.markable || markedCount === 0}
          >
            Save register
          </Button>
        </div>
      )}
    </PageContainer>
  )
}
