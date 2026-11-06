import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, ArrowUpRight, CalendarRange, ClipboardCheck, FileText, UserPlus, Users } from 'lucide-react'
import { useMemo, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  changeEnrollmentStatus,
  enrolStudent,
  fetchClasses,
  fetchRoster,
  fetchSections,
  transferEnrollment,
} from '@/api/endpoints/academics'
import { fetchStudents } from '@/api/endpoints/students'
import type { EnrollmentResponse } from '@/api/types'

import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { BackLink, PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { PromoteDialog } from './PromoteDialog'
import { Modal } from '@/components/ui/Modal'
import { LeaveSchoolDialog } from '@/features/students/LeaveSchoolDialog'
import { cn } from '@/lib/cn'
import { showDate } from '@/lib/dates'

/** Roll numbers as numbers where they are numbers (2 before 10), then as text; none last, by name. */
function byRoll(a: EnrollmentResponse, b: EnrollmentResponse): number {
  if (a.rollNumber == null || b.rollNumber == null) {
    if (a.rollNumber !== b.rollNumber) return a.rollNumber == null ? 1 : -1
    return a.studentName.localeCompare(b.studentName)
  }
  return a.rollNumber.localeCompare(b.rollNumber, undefined, { numeric: true }) || a.studentName.localeCompare(b.studentName)
}

/**
 * The register for one section: who is in it, and the actions on that list.
 *
 * Capacity is shown against occupancy because the server refuses an enrolment
 * into a full section, and a clerk should see that coming rather than meet it
 * as an error.
 */
export function SectionRosterPage() {
  const toast = useToast()
  const { id: sectionId = '' } = useParams()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canPlace = can('student:update')

  const [error, setError] = useState<string | null>(null)
  // Opened straight away when the Classes set-up guide's "Next step" brings you here (?add=1).
  const [params] = useSearchParams()
  const [adding, setAdding] = useState(() => params.get('add') === '1')
  const [studentToEnrol, setStudentToEnrol] = useState('')
  /** Null until changed: the box then shows the next free roll number. */
  const [rollNumber, setRollNumber] = useState<string | null>(null)
  const [search, setSearch] = useState('')
  // Withdraw asks first: out of this class only, or left the school (owner, 2026-11-06).
  const [withdrawing, setWithdrawing] = useState<EnrollmentResponse | null>(null)
  const [leaving, setLeaving] = useState<EnrollmentResponse | null>(null)
  const [transferring, setTransferring] = useState<EnrollmentResponse | null>(null)
  const [transferTarget, setTransferTarget] = useState('')
  const [promoting, setPromoting] = useState(false)

  const rosterQuery = useQuery({
    queryKey: ['academics', 'roster', sectionId],
    queryFn: () => fetchRoster(sectionId),
    enabled: Boolean(sectionId),
  })

  const classesQuery = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses })
  const sectionsQuery = useQuery({ queryKey: ['academics', 'sections'], queryFn: fetchSections })

  const section = sectionsQuery.data?.find((entry) => entry.id === sectionId)

  // This section's other pages, one click each (owner, 2026-11-02); only the ones the reader can already open.
  const quickLinks = section
    ? [
        can('attendance:read') && { label: 'Attendance', to: `/attendance/mark?sectionId=${section.id}`, icon: ClipboardCheck },
        can('timetable:read') && { label: 'Timetable', to: `/timetable?sectionId=${section.id}`, icon: CalendarRange },
        can('invoice:read') && { label: 'Fees', to: `/fees/invoices?classId=${section.classId}&sectionId=${section.id}`, icon: FileText },
      ].filter((link) => link !== false)
    : []

  // Students who could be placed here: only those in no section this session
  // (owner, 2026-11-01). Students in another class move with Transfer, and
  // admission's "Not yet - place later" leaves students on this list. Fetched
  // once the box is opened; the server still refuses a double enrolment.
  const studentsQuery = useQuery({
    queryKey: ['students', 'for-enrolment'],
    queryFn: () => fetchStudents({ status: 'ACTIVE', unplaced: true, page: 0, size: 100, sort: 'lastName,asc' }),
    enabled: canPlace && adding,
  })

  // The next free roll number: one more than the highest number in the section.
  const nextRoll = useMemo(() => {
    const numbers = (rosterQuery.data ?? []).map((entry) => Number(entry.rollNumber)).filter((n) => Number.isInteger(n) && n > 0)
    return String((numbers.length ? Math.max(...numbers) : 0) + 1)
  }, [rosterQuery.data])
  const rollShown = rollNumber ?? nextRoll

  // Roll number order, as numbers (2 before 10); students without one last, by name (owner, 2026-11-02).
  const ordered = useMemo(() => [...(rosterQuery.data ?? [])].sort(byRoll), [rosterQuery.data])
  // The search box: a name, or a roll number exactly ("7" is roll 7, not 17).
  const query = search.trim().toLowerCase()
  const shown = query
    ? ordered.filter((entry) => entry.studentName.toLowerCase().includes(query) || entry.rollNumber?.toLowerCase() === query)
    : ordered

  const invalidate = () => {
    void queryClient.invalidateQueries({ queryKey: ['academics'] })
    void queryClient.invalidateQueries({ queryKey: ['students'] })
  }

  const enrol = useMutation({
    mutationFn: () =>
      enrolStudent({
        studentId: studentToEnrol,
        sectionId,
        rollNumber: rollShown || undefined,
      }),
    onSuccess: () => {
      invalidate()
      setStudentToEnrol('')
      setRollNumber(null)
    },
  })

  const transfer = useMutation({
    mutationFn: () => transferEnrollment(transferring!.id, { sectionId: transferTarget }),
    onSuccess: () => {
      invalidate()
      setTransferring(null)
      setTransferTarget('')
    },
  })

  const withdraw = useMutation({
    mutationFn: (id: string) => changeEnrollmentStatus(id, 'WITHDRAWN'),
    onSuccess: invalidate,
  })

  /**
   * Runs an action, reporting failure in the page's error banner.
   *
   * Failures stay inline, next to the roster they concern; the toast
   * acknowledges success, which these actions otherwise leave no sign of.
   */
  async function run(action: () => Promise<unknown>, fallback: string, onSuccess?: string) {
    setError(null)
    try {
      await action()
      if (onSuccess) toast.success(onSuccess)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : fallback)
    }
  }

  function onWithdraw(entry: EnrollmentResponse) {
    setWithdrawing(entry)
  }

  async function withdrawFromClassOnly(entry: EnrollmentResponse) {
    setWithdrawing(null)
    await run(
      () => withdraw.mutateAsync(entry.id),
      'Could not withdraw this student.',
      `${entry.studentName} withdrawn.`,
    )
  }


  const occupied = rosterQuery.data?.length ?? 0
  const isFull = section?.capacity != null && occupied >= section.capacity

  return (
    <PageContainer>
      <BackLink to="/academics/classes">Classes</BackLink>

      <PageHeader
        title={section?.displayName ?? 'Section roster'}
        description={
          section
            ? section.capacity == null
              ? `${occupied} students · no capacity limit${
                  section.classTeacherName ? ` · ${section.classTeacherName}` : ''
                }`
              : `${occupied} of ${section.capacity} seats${
                  section.classTeacherName ? ` · ${section.classTeacherName}` : ''
                }`
            : undefined
        }
        action={
          canPlace && section && (rosterQuery.data?.length ?? 0) > 0 ? (
            <Button variant="secondary" onClick={() => setPromoting(true)}
              leftIcon={<ArrowUpRight className="size-4" aria-hidden="true" />}>
              Promote to next session
            </Button>
          ) : undefined
        }
      />

      {quickLinks.length > 0 && (
        <nav aria-label={`${section?.displayName} pages`} className="-mt-2 mb-5 flex flex-wrap gap-2">
          {quickLinks.map(({ label, to, icon: Icon }) => (
            <Link
              key={label}
              to={to}
              className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-ink-200 bg-white px-3 text-sm font-medium text-ink-800 shadow-xs hover:border-ink-300 hover:bg-ink-50"
            >
              <Icon className="size-4 text-ink-500" aria-hidden="true" />
              {label}
            </Link>
          ))}
        </nav>
      )}

      {section && rosterQuery.data && (
        <PromoteDialog
          open={promoting}
          onClose={() => setPromoting(false)}
          section={section}
          roster={rosterQuery.data}
        />
      )}

      {error && (
        <div
          role="alert"
          className="mb-4 flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}

      {canPlace && !adding && (
        // Folded (owner, 2026-11-01): most students are placed while being admitted, so this is
        // for the few admitted with "Not yet - place later".
        <p className="mb-4">
          <button
            type="button"
            onClick={() => setAdding(true)}
            className="inline-flex items-center gap-1.5 rounded-md text-sm font-medium text-brand-700 hover:text-brand-800 hover:underline"
          >
            <UserPlus className="size-4" aria-hidden="true" />
            Add a student who isn't in any class
          </button>
        </p>
      )}

      {canPlace && adding && (
        <Card className="mb-6">
          <CardHeader
            title="Add a student who isn't in any class"
            description="Only students in no class this session. To move someone from another class, use Transfer there."
            action={
              <Button variant="ghost" size="sm" onClick={() => setAdding(false)}>
                Close
              </Button>
            }
          />
          <CardBody>
            {isFull && (
              <p className="mb-3 rounded-md bg-warning-50 px-3 py-2 text-sm text-warning-700">
                This section is full. Increase its capacity before enrolling anyone else.
              </p>
            )}

            <div className="grid gap-4 sm:grid-cols-3">
              <div className="space-y-1.5 sm:col-span-2">
                <label htmlFor="student" className="block text-sm font-medium text-ink-700">
                  Student
                </label>
                <select
                  id="student"
                  className={fieldStyles}
                  value={studentToEnrol}
                  onChange={(e) => setStudentToEnrol(e.target.value)}
                >
                  <option value="">
                    {studentsQuery.data && studentsQuery.data.content.length === 0
                      ? 'Every student is in a class this session'
                      : 'Choose a student'}
                  </option>
                  {studentsQuery.data?.content.map((student) => (
                    <option key={student.id} value={student.id}>
                      {student.fullName} ({student.admissionNumber})
                    </option>
                  ))}
                </select>
                {studentsQuery.data && studentsQuery.data.totalElements > studentsQuery.data.content.length && (
                  <p className="text-xs text-ink-500">
                    Showing the first {studentsQuery.data.content.length} of {studentsQuery.data.totalElements}, by surname.
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <label htmlFor="rollNumber" className="block text-sm font-medium text-ink-700">
                  Roll number
                </label>
                <input
                  id="rollNumber"
                  className={fieldStyles}
                  value={rollShown}
                  onChange={(e) => setRollNumber(e.target.value)}
                  placeholder="Optional"
                />
                {rollNumber === null && (
                  <p className="text-xs text-ink-500" data-testid="roll-note">
                    The next free number in this section. Change it if you like.
                  </p>
                )}
              </div>
            </div>

            <div className="mt-4 flex justify-end">
              <Button
                disabled={!studentToEnrol || isFull}
                isLoading={enrol.isPending}
                leftIcon={<UserPlus className="size-4" aria-hidden="true" />}
                onClick={() => void run(() => enrol.mutateAsync(), 'Could not enrol this student.')}
              >
                Enrol
              </Button>
            </div>
          </CardBody>
        </Card>
      )}

      {transferring && (
        <Card className="mb-6">
          <CardHeader title={`Transfer ${transferring.studentName}`} />
          <CardBody>
            <div className="space-y-1.5">
              <label htmlFor="target" className="block text-sm font-medium text-ink-700">
                Move to
              </label>
              <select
                id="target"
                className={fieldStyles}
                value={transferTarget}
                onChange={(e) => setTransferTarget(e.target.value)}
              >
                <option value="">Choose a section</option>
                {classesQuery.data?.flatMap((schoolClass) =>
                  schoolClass.sections
                    .filter((candidate) => candidate.id !== sectionId)
                    .map((candidate) => (
                      <option key={candidate.id} value={candidate.id}>
                        {candidate.displayName}
                      </option>
                    )),
                )}
              </select>
              <p className="text-xs text-ink-500">
                The roll number is cleared, because it may already be taken in the new section.
              </p>
            </div>

            <div className="mt-4 flex justify-end gap-3">
              <Button variant="secondary" onClick={() => setTransferring(null)}>
                Cancel
              </Button>
              <Button
                disabled={!transferTarget}
                isLoading={transfer.isPending}
                onClick={() =>
                  void run(() => transfer.mutateAsync(), 'Could not transfer this student.')
                }
              >
                Transfer
              </Button>
            </div>
          </CardBody>
        </Card>
      )}

      <Card>
        <CardHeader
          title="Class list"
          description={query && rosterQuery.data ? `${shown.length} of ${rosterQuery.data.length} students` : undefined}
          action={
            rosterQuery.data && rosterQuery.data.length > 0 ? (
              <input
                type="search"
                aria-label="Find a student by name or roll number"
                placeholder="Name or roll number"
                className={cn(fieldStyles, 'w-48 sm:w-56')}
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
            ) : undefined
          }
        />
        <CardBody className="p-0">
          {rosterQuery.isPending && <TableSkeleton rows={5} columns={3} />}

          {rosterQuery.isError && (
            <ErrorState
              message={
                rosterQuery.error instanceof ApiError
                  ? rosterQuery.error.message
                  : 'An unexpected error occurred.'
              }
              onRetry={() => void rosterQuery.refetch()}
            />
          )}

          {rosterQuery.data && rosterQuery.data.length === 0 && (
            <EmptyState
              icon={<Users className="size-6" aria-hidden="true" />}
              title="Nobody in this section yet"
              description="Enrol students to build the class list."
            />
          )}

          {rosterQuery.data && rosterQuery.data.length > 0 && shown.length === 0 && (
            <p className="px-5 py-6 text-sm text-ink-500">No student matches “{search.trim()}”.</p>
          )}

          {shown.length > 0 && (
            <ul className="divide-y divide-ink-200">
              {shown.map((entry) => (
                <li key={entry.id} className="flex flex-wrap items-center gap-3 px-5 py-4">
                  {/* The roll number first: the order a register is read in. */}
                  <span
                    className="w-9 shrink-0 text-right text-sm font-semibold tabular-nums text-ink-700"
                    aria-label={entry.rollNumber ? `Roll ${entry.rollNumber}` : 'No roll number'}
                    title={entry.rollNumber ? `Roll ${entry.rollNumber}` : 'No roll number'}
                  >
                    {entry.rollNumber ?? '–'}
                  </span>
                  {/* Room for the name: on a phone, Transfer and Withdraw move to their own line instead. */}
                  <div className="min-w-[11rem] flex-1">
                    <div className="flex items-center gap-2">
                      <Link
                        to={`/students/${entry.studentId}`}
                        className="truncate text-sm font-medium text-ink-900 hover:text-brand-700"
                      >
                        {entry.studentName}
                      </Link>
                    </div>
                    <p className="mt-0.5 text-xs text-ink-500">
                      {entry.admissionNumber} · enrolled {showDate(entry.enrolledOn)}
                    </p>
                  </div>

                  {canPlace && (
                    <div className="ml-auto flex gap-2">
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => {
                          setTransferring(entry)
                          setTransferTarget('')
                        }}
                      >
                        Transfer
                      </Button>
                      <Button variant="dangerGhost" size="sm" onClick={() => onWithdraw(entry)}>
                        Withdraw
                      </Button>
                    </div>
                  )}
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
      {withdrawing && (
        <Modal
          open
          onClose={() => setWithdrawing(null)}
          title={`Withdraw ${withdrawing.studentName}?`}
          description={`Is ${withdrawing.studentName} only leaving ${withdrawing.sectionName}, or leaving the school? Their record is kept either way.`}
          footer={
            <>
              <Button variant="secondary" onClick={() => setWithdrawing(null)}>Cancel</Button>
              <Button variant="secondary" onClick={() => void withdrawFromClassOnly(withdrawing)}>Only this class</Button>
              <Button
                variant="danger"
                onClick={() => {
                  setLeaving(withdrawing)
                  setWithdrawing(null)
                }}
              >
                Left the school…
              </Button>
            </>
          }
        />
      )}
      {leaving && (
        <LeaveSchoolDialog
          student={{ id: leaving.studentId, fullName: leaving.studentName }}
          open
          onClose={() => setLeaving(null)}
          onDone={() => toast.success(`${leaving.studentName} has left the school; their record is kept.`)}
        />
      )}
    </PageContainer>
  )
}
