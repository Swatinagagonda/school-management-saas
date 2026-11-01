import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarRange, Clock, Plus, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchCurriculum, fetchSectionAssignments, fetchSections } from '@/api/endpoints/academics'
import { fetchTeachers } from '@/api/endpoints/staff'
import {
  createTimetableEntry,
  deleteTimetableEntry,
  fetchSectionTimetable,
  updateTimetableEntry,
} from '@/api/endpoints/timetable'
import type { TimetableEntryResponse } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { PrintLink } from '@/features/finance/print/PrintLink'
import { useSaved } from '@/lib/useSaved'
import { TimetableGrid } from './TimetableGrid'

const DAY_NAMES = ['', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']

/**
 * What the popup is working on: a new lesson (from "+ Add lesson" or an
 * empty cell, day and period chosen or pre-filled) or an existing one.
 */
interface Editing {
  dayOfWeek: number | null
  periodSlotId: string
  entry: TimetableEntryResponse | null
  /**
   * Opened from a "+ Add" box: its class, day and period are already known, so
   * they show as one line instead of three dropdowns (owner, 2026-11-01).
   */
  fromBox: boolean
}

/**
 * One section's week (TTB-2, TTB-4).
 *
 * "+ Add lesson" opens a popup asking for the class and section, day,
 * period, subject and teacher; clicking an empty cell opens the same popup
 * with the day and period filled in, and clicking a lesson opens it for
 * editing. The class's curriculum drives the subject list, so a subject that
 * is not taught to this class cannot be scheduled for it by accident.
 */
export function TimetablePage() {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('timetable:manage')

  // A section named in the link (the class list's "Timetable") is chosen to start with; changeable as ever.
  const [params] = useSearchParams()
  const [sectionId, setSectionId] = useState(() => params.get('sectionId') ?? '')
  const [editing, setEditing] = useState<Editing | null>(null)
  const [error, setError] = useState<string | null>(null)

  const [subjectId, setSubjectId] = useState('')
  const [staffId, setStaffId] = useState('')
  const [room, setRoom] = useState('')
  // The teacher was picked for the reader (the only one assigned to the subject); said so beside the choice.
  const [autoPicked, setAutoPicked] = useState(false)

  const sectionsQuery = useQuery({ queryKey: ['academics', 'sections'], queryFn: fetchSections })

  const selected = sectionsQuery.data?.find((section) => section.id === sectionId)

  const gridQuery = useQuery({
    queryKey: ['timetable', 'section', sectionId],
    queryFn: () => fetchSectionTimetable(sectionId),
    enabled: Boolean(sectionId),
  })

  // Only the class's own subjects are offered. The server enforces the same
  // rule, so this is a convenience rather than the guard -- but offering a
  // subject that will be refused is a worse form of honesty than not offering
  // it at all.
  const curriculumQuery = useQuery({
    queryKey: ['academics', 'curriculum', selected?.classId],
    queryFn: () => fetchCurriculum(selected!.classId),
    enabled: Boolean(selected?.classId),
  })

  const teachersQuery = useQuery({
    queryKey: ['staff', 'teachers'],
    queryFn: fetchTeachers,
    enabled: canManage,
  })

  // Who teaches what in this section (Classes > Subjects). Only those teachers are offered for a subject:
  // the server refuses anyone else, so offering them only led to a refusal on Save.
  const assignmentsQuery = useQuery({
    queryKey: ['academics', 'assignments', sectionId],
    queryFn: () => fetchSectionAssignments(sectionId),
    enabled: canManage && Boolean(sectionId) && editing != null,
  })
  const assigned = (assignmentsQuery.data ?? []).filter((a) => a.subjectId === subjectId)
  // If the assignments cannot be read, every teacher is offered as before, and the server still checks.
  const filterTeachers = assignmentsQuery.isSuccess
  const teacherOptions = filterTeachers
    ? assigned.map((a) => ({ id: a.staffId, fullName: a.teacherName }))
    : [...(teachersQuery.data ?? [])]
  // A lesson saved earlier with a teacher no longer assigned keeps showing them, so editing never drops them silently.
  if (staffId && !teacherOptions.some((t) => t.id === staffId)) {
    const current = (teachersQuery.data ?? []).find((t) => t.id === staffId)
    if (current) teacherOptions.push({ id: current.id, fullName: current.fullName })
  }
  const subjectName = (curriculumQuery.data ?? []).find((item) => item.subjectId === subjectId)?.subjectName

  /** A subject chosen: its one assigned teacher is picked for the reader; otherwise the choice is theirs. */
  function chooseSubject(value: string) {
    setSubjectId(value)
    const forSubject = (assignmentsQuery.data ?? []).filter((a) => a.subjectId === value)
    if (forSubject.length === 1) {
      setStaffId(forSubject[0]!.staffId)
      setAutoPicked(true)
    } else {
      setStaffId('')
      setAutoPicked(false)
    }
  }

  const invalidate = () =>
    void queryClient.invalidateQueries({ queryKey: ['timetable'] })

  const button = useSaved()
  const save = useMutation({
    mutationFn: () => {
      const payload = {
        sectionId,
        dayOfWeek: editing!.dayOfWeek!,
        periodSlotId: editing!.periodSlotId,
        subjectId,
        staffId: staffId || null,
        room: room || null,
      }
      return editing!.entry
        ? updateTimetableEntry(editing!.entry.id, payload)
        : createTimetableEntry(payload)
    },
    onSuccess: () => {
      invalidate()
      button.markSavedThen(closeEditor)
    },
  })

  const remove = useMutation({
    mutationFn: deleteTimetableEntry,
    onSuccess: () => {
      invalidate()
      closeEditor()
    },
  })

  function openEditor(dayOfWeek: number | null, periodSlotId: string, fromBox = false) {
    setError(null)
    setEditing({ dayOfWeek, periodSlotId, entry: null, fromBox })
    setSubjectId('')
    setStaffId('')
    setRoom('')
    setAutoPicked(false)
  }

  function openEntry(entry: TimetableEntryResponse) {
    if (!canManage) return
    setError(null)
    setEditing({ dayOfWeek: entry.dayOfWeek, periodSlotId: entry.periodSlotId, entry, fromBox: false })
    setSubjectId(entry.subjectId)
    setStaffId(entry.staffId ?? '')
    setRoom(entry.room ?? '')
    setAutoPicked(false)
  }

  function closeEditor() {
    setEditing(null)
    setError(null)
  }

  async function run(action: () => Promise<unknown>, fallback: string) {
    setError(null)
    try {
      await action()
    } catch (err) {
      // The server's 409 names who is already teaching what, where. Showing
      // it verbatim is the whole value of that message.
      setError(err instanceof ApiError ? err.message : fallback)
    }
  }

  const grid = gridQuery.data
  const teachingSlots = (grid?.slots ?? []).filter((slot) => !slot.breakSlot)
  const boxSlot = teachingSlots.find((slot) => slot.id === editing?.periodSlotId)

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Timetable"
        description="One section's week. Add a lesson with the button, or click any empty box with a +."
        action={
          sectionId || canManage ? (
            <>
              {/* The chosen section's week on paper, for whoever can see it here. */}
              {sectionId && <PrintLink to={`/print/timetable?sectionId=${sectionId}`} label="Print" />}
              {canManage && (
              <>
              <Link
                to="/timetable/periods"
                className="inline-flex min-h-10 items-center gap-2 rounded-lg border border-ink-200 bg-white px-4 py-2 text-sm font-medium text-ink-800 shadow-xs transition-colors hover:bg-ink-50"
              >
                <Clock className="size-4" aria-hidden="true" />
                Period timings
              </Link>
              <Button onClick={() => openEditor(null, '')} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
                Add lesson
              </Button>
              </>
              )}
            </>
          ) : undefined
        }
      />

      <Card className="mb-6">
        <CardBody>
          <label htmlFor="section" className="mb-1.5 block text-sm font-medium text-ink-700">
            Section
          </label>
          <select
            id="section"
            value={sectionId}
            onChange={(event) => {
              setSectionId(event.target.value)
              closeEditor()
            }}
            className={`${fieldStyles} sm:max-w-xs`}
          >
            <option value="">Select a section</option>
            {(sectionsQuery.data ?? []).map((section) => (
              <option key={section.id} value={section.id}>
                {section.displayName}
              </option>
            ))}
          </select>
        </CardBody>
      </Card>


      {!sectionId && (
        <Card>
          <CardBody>
            <EmptyState
              title="Choose a section"
              description="Its weekly timetable appears here."
              icon={<CalendarRange className="size-6" aria-hidden="true" />}
            />
          </CardBody>
        </Card>
      )}

      {sectionId && gridQuery.isPending && (
        <Card>
          <CardBody>
            <TableSkeleton rows={5} columns={4} />
          </CardBody>
        </Card>
      )}

      {sectionId && gridQuery.isError && (
        <Card>
          <CardBody>
            <ErrorState
              message="The timetable could not be loaded."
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
              icon={<CalendarRange className="size-6" aria-hidden="true" />}
              action={
                canManage ? (
                  <Link
                    to="/timetable/periods"
                    className="inline-flex items-center rounded-md bg-brand-600 px-3 py-2 text-sm font-medium text-white"
                  >
                    Set up periods
                  </Link>
                ) : undefined
              }
            />
          </CardBody>
        </Card>
      )}

      {grid && grid.slots.length > 0 && (
        <>
          {grid.unstaffed > 0 && (
            <p className="mb-4 rounded-lg border border-warning-100 bg-warning-50 px-4 py-3 text-sm text-warning-700">
              {grid.unstaffed} {grid.unstaffed === 1 ? 'lesson has' : 'lessons have'} no teacher
              assigned yet.
            </p>
          )}

          <TimetableGrid
            grid={grid}
            onCellClick={canManage ? (day, slotId) => openEditor(day, slotId, true) : undefined}
            onEntryClick={canManage ? openEntry : undefined}
          />
        </>
      )}

      {editing && (
        <Modal
          open
          onClose={closeEditor}
          size="md"
          title={editing.entry ? 'Edit lesson' : 'Add lesson'}
          description={editing.fromBox ? undefined : selected ? selected.displayName : 'Choose the class and section first.'}
          footer={
            <>
              {editing.entry && (
                <Button
                  variant="dangerGhost"
                  className="mr-auto"
                  isLoading={remove.isPending}
                  onClick={() =>
                    void run(
                      () => remove.mutateAsync(editing.entry!.id),
                      'Could not remove the lesson',
                    )
                  }
                  leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                >
                  Remove lesson
                </Button>
              )}
              <Button variant="secondary" onClick={closeEditor}>
                Cancel
              </Button>
              <Button
                isLoading={save.isPending}
                disabled={!sectionId || editing.dayOfWeek == null || !editing.periodSlotId || !subjectId}
                onClick={() => void run(() => save.mutateAsync(), 'Could not save the lesson')}
                saved={button.saved}
              >
                {editing.entry ? 'Save changes' : 'Add lesson'}
              </Button>
            </>
          }
        >
          <div className="space-y-4">
            {error && (
              <div className="rounded-lg border border-danger-100 bg-danger-50 px-4 py-3 text-sm text-danger-700" role="alert">
                {error}
              </div>
            )}
            {editing.fromBox && selected && editing.dayOfWeek != null && boxSlot ? (
              // From a "+ Add" box: what the box already says, in one line, with a way to change it.
              <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-ink-200 bg-ink-50 px-3 py-2.5">
                <p className="text-sm font-medium text-ink-900" data-testid="lesson-slot">
                  {selected.displayName} · {DAY_NAMES[editing.dayOfWeek]} · {boxSlot.displayName}{' '}
                  <span className="font-normal text-ink-500">
                    ({boxSlot.startTime.slice(0, 5)} to {boxSlot.endTime.slice(0, 5)})
                  </span>
                </p>
                <button
                  type="button"
                  onClick={() => setEditing({ ...editing, fromBox: false })}
                  className="text-sm font-medium text-brand-700 hover:text-brand-800"
                >
                  Change day or period
                </button>
              </div>
            ) : (
              <>
              <div>
                <label htmlFor="lesson-section" className="mb-1.5 block text-sm font-medium text-ink-700">
                  Class and section
                </label>
                <select
                  id="lesson-section"
                  value={sectionId}
                  disabled={editing.entry != null}
                  onChange={(event) => {
                    setSectionId(event.target.value)
                    setSubjectId('')
                    setStaffId('')
                  }}
                  className={fieldStyles}
                >
                  <option value="">Choose…</option>
                  {(sectionsQuery.data ?? []).map((section) => (
                    <option key={section.id} value={section.id}>
                      {section.displayName}
                    </option>
                  ))}
                </select>
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="lesson-day" className="mb-1.5 block text-sm font-medium text-ink-700">
                    Day
                  </label>
                  <select
                    id="lesson-day"
                    value={editing.dayOfWeek ?? ''}
                    disabled={!grid}
                    onChange={(event) =>
                      setEditing({ ...editing, dayOfWeek: event.target.value ? Number(event.target.value) : null })
                    }
                    className={fieldStyles}
                  >
                    <option value="">Choose…</option>
                    {(grid?.workingDays ?? []).map((day) => (
                      <option key={day} value={day}>
                        {DAY_NAMES[day]}
                      </option>
                    ))}
                  </select>
                </div>
                <div>
                  <label htmlFor="lesson-period" className="mb-1.5 block text-sm font-medium text-ink-700">
                    Period
                  </label>
                  <select
                    id="lesson-period"
                    value={editing.periodSlotId}
                    disabled={!grid}
                    onChange={(event) => setEditing({ ...editing, periodSlotId: event.target.value })}
                    className={fieldStyles}
                  >
                    <option value="">Choose…</option>
                    {teachingSlots.map((slot) => (
                      <option key={slot.id} value={slot.id}>
                        {slot.displayName} ({slot.startTime.slice(0, 5)} to {slot.endTime.slice(0, 5)})
                      </option>
                    ))}
                  </select>
                </div>
              </div>
              </>
            )}

            <div>
              <label htmlFor="subject" className="mb-1.5 block text-sm font-medium text-ink-700">
                Subject
              </label>
              <select
                id="subject"
                value={subjectId}
                disabled={!sectionId}
                onChange={(event) => chooseSubject(event.target.value)}
                className={fieldStyles}
              >
                <option value="">Choose…</option>
                {(curriculumQuery.data ?? []).map((item) => (
                  <option key={item.subjectId} value={item.subjectId}>
                    {item.subjectName}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label htmlFor="teacher" className="mb-1.5 block text-sm font-medium text-ink-700">
                Teacher
              </label>
              <select
                id="teacher"
                value={staffId}
                onChange={(event) => {
                  setStaffId(event.target.value)
                  setAutoPicked(false)
                }}
                className={fieldStyles}
              >
                <option value="">No teacher for now</option>
                {teacherOptions.map((teacher) => (
                  <option key={teacher.id} value={teacher.id}>
                    {teacher.fullName}
                  </option>
                ))}
              </select>
              {autoPicked && staffId ? (
                <p className="mt-1.5 text-xs text-ink-600" data-testid="teacher-auto">
                  Filled in for you: the only teacher assigned to {subjectName}. Change it above if you need to.
                </p>
              ) : filterTeachers && subjectId && assigned.length === 0 ? (
                <p className="mt-1.5 text-xs text-ink-600" data-testid="teacher-none">
                  No teacher is assigned to {subjectName} for {selected?.displayName} yet. You can save the lesson
                  without one.{' '}
                  {can('academics:manage') && selected ? (
                    <Link to={`/academics/classes/${selected.classId}/curriculum`} className="font-medium text-brand-700 hover:text-brand-800">
                      Assign a teacher
                    </Link>
                  ) : (
                    'The office can assign one.'
                  )}
                </p>
              ) : (
                <p className="mt-1.5 text-xs text-ink-500">Only teachers assigned to this subject for this class are listed.</p>
              )}
            </div>

            <Input
              label="Room"
              value={room}
              onChange={(event) => setRoom(event.target.value)}
              maxLength={60}
              hint="Optional."
            />
          </div>
        </Modal>
      )}
    </PageContainer>
  )
}
