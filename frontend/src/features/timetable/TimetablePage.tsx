import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarRange, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchCurriculum, fetchSections } from '@/api/endpoints/academics'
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
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { TimetableGrid } from './TimetableGrid'

const DAY_NAMES = ['', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']

/** What the editor is currently working on: a blank cell or an existing lesson. */
interface Editing {
  dayOfWeek: number
  periodSlotId: string
  entry: TimetableEntryResponse | null
}

/**
 * One section's week (TTB-2, TTB-4).
 *
 * Clicking an empty cell opens the editor for that slot; clicking a lesson
 * opens it for editing. The section and the class's curriculum drive the
 * subject list, so a subject that is not taught to this class cannot be
 * scheduled for it by accident.
 */
export function TimetablePage() {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('timetable:manage')

  const [sectionId, setSectionId] = useState('')
  const [editing, setEditing] = useState<Editing | null>(null)
  const [error, setError] = useState<string | null>(null)

  const [subjectId, setSubjectId] = useState('')
  const [staffId, setStaffId] = useState('')
  const [room, setRoom] = useState('')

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

  const invalidate = () =>
    void queryClient.invalidateQueries({ queryKey: ['timetable'] })

  const save = useMutation({
    mutationFn: () => {
      const payload = {
        sectionId,
        dayOfWeek: editing!.dayOfWeek,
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
      closeEditor()
    },
  })

  const remove = useMutation({
    mutationFn: deleteTimetableEntry,
    onSuccess: () => {
      invalidate()
      closeEditor()
    },
  })

  function openEditor(dayOfWeek: number, periodSlotId: string) {
    setError(null)
    setEditing({ dayOfWeek, periodSlotId, entry: null })
    setSubjectId('')
    setStaffId('')
    setRoom('')
  }

  function openEntry(entry: TimetableEntryResponse) {
    if (!canManage) return
    setError(null)
    setEditing({ dayOfWeek: entry.dayOfWeek, periodSlotId: entry.periodSlotId, entry })
    setSubjectId(entry.subjectId)
    setStaffId(entry.staffId ?? '')
    setRoom(entry.room ?? '')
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

  return (
    <PageContainer>
      <PageHeader
        title="Timetable"
        description="One section's week. Click a slot to schedule a lesson."
        action={
          canManage ? (
            <Link
              to="/timetable/periods"
              className="inline-flex items-center rounded-md border border-ink-300 bg-white px-3 py-2 text-sm font-medium text-ink-700 shadow-sm transition-colors hover:bg-ink-50"
            >
              Bell schedule
            </Link>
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
            className="w-full rounded-md border border-ink-300 px-3 py-2 text-sm text-ink-900 shadow-sm sm:max-w-xs"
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

      {error && (
        <div
          className="mb-4 rounded-lg border border-danger-100 bg-danger-50 px-4 py-3 text-sm text-danger-600"
          role="alert"
        >
          {error}
        </div>
      )}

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
              description="A timetable needs a bell schedule first."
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
            onCellClick={canManage ? openEditor : undefined}
            onEntryClick={canManage ? openEntry : undefined}
          />
        </>
      )}

      {editing && (
        <Card className="mt-6">
          <CardHeader
            title={editing.entry ? 'Edit lesson' : 'Schedule a lesson'}
            description={`${DAY_NAMES[editing.dayOfWeek]}, ${
              grid?.slots.find((slot) => slot.id === editing.periodSlotId)?.displayName ?? ''
            }`}
          />
          <CardBody className="space-y-4">
            <div>
              <label htmlFor="subject" className="mb-1.5 block text-sm font-medium text-ink-700">
                Subject
              </label>
              <select
                id="subject"
                value={subjectId}
                onChange={(event) => setSubjectId(event.target.value)}
                className="w-full rounded-md border border-ink-300 px-3 py-2 text-sm text-ink-900 shadow-sm"
              >
                <option value="">Select a subject</option>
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
                onChange={(event) => setStaffId(event.target.value)}
                className="w-full rounded-md border border-ink-300 px-3 py-2 text-sm text-ink-900 shadow-sm"
              >
                <option value="">Not assigned yet</option>
                {(teachersQuery.data ?? []).map((teacher) => (
                  <option key={teacher.id} value={teacher.id}>
                    {teacher.fullName}
                  </option>
                ))}
              </select>
              <p className="mt-1.5 text-xs text-ink-500">
                A teacher must already be assigned this subject for this section. The server
                refuses anyone who is not, so the timetable and marks entry agree on who
                teaches what.
              </p>
            </div>

            <Input
              label="Room"
              value={room}
              onChange={(event) => setRoom(event.target.value)}
              maxLength={60}
              hint="Optional."
            />

            <div className="flex flex-wrap gap-2">
              <Button
                isLoading={save.isPending}
                disabled={!subjectId}
                onClick={() => void run(() => save.mutateAsync(), 'Could not save the lesson')}
              >
                {editing.entry ? 'Save changes' : 'Schedule'}
              </Button>
              <Button variant="secondary" onClick={closeEditor}>
                Cancel
              </Button>
              {editing.entry && (
                <Button
                  variant="ghost"
                  isLoading={remove.isPending}
                  onClick={() =>
                    void run(
                      () => remove.mutateAsync(editing.entry!.id),
                      'Could not clear the slot',
                    )
                  }
                  leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                >
                  Clear slot
                </Button>
              )}
            </div>
          </CardBody>
        </Card>
      )}
    </PageContainer>
  )
}
