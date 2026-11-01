import { Coffee, DoorOpen, Plus } from 'lucide-react'
import type { TimetableEntryResponse, TimetableGridResponse } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { cn } from '@/lib/cn'

/** ISO-8601 weekday names, indexed 1-7 to match the API and DayOfWeek. */
const DAY_NAMES = ['', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']
const DAY_SHORT = ['', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']

/**
 * Each subject keeps one soft colour across the week, so Maths on Monday and
 * Maths on Thursday read as the same thing at a glance.
 */
const SUBJECT_COLOURS = [
  'border-brand-400 bg-brand-50',
  'border-violet-400 bg-violet-50',
  'border-teal-400 bg-teal-50',
  'border-amber-400 bg-amber-50',
  'border-pink-400 bg-pink-50',
  'border-success-500 bg-success-50',
]

function subjectColour(subjectId: string): string {
  let hash = 0
  for (const char of subjectId) hash = (hash * 31 + char.charCodeAt(0)) >>> 0
  return SUBJECT_COLOURS[hash % SUBJECT_COLOURS.length]!
}

/** "08:00:00" -> "08:00". The API sends a LocalTime; only hours matter here. */
function time(value: string): string {
  return value.slice(0, 5)
}

interface TimetableGridProps {
  grid: TimetableGridResponse
  /** Omitted for a read-only grid, such as the teacher view. */
  onCellClick?: (dayOfWeek: number, periodSlotId: string) => void
  onEntryClick?: (entry: TimetableEntryResponse) => void
}

/**
 * One week, laid out two ways from the same flat list.
 *
 * The API returns the axes (working days, bell schedule) and an unordered list
 * of lessons; the pivot happens here. Keying a lookup by `day:slot` turns what
 * would be a nested scan per cell into one pass over the entries, which
 * matters because a full week is up to seven days by a dozen periods.
 *
 * Two layouts, not one responsive table. A timetable is genuinely
 * two-dimensional, and there is no honest way to fit seven columns into 360px
 * -- shrinking it produces a grid nobody can read, and letting it scroll
 * sideways hides half the week. So the phone gets a different shape: the same
 * data grouped by day, which is how somebody checks "what have I got on
 * Tuesday?" anyway. The table is simply not rendered below `sm`, which is also
 * what guarantees the page cannot scroll horizontally.
 */
export function TimetableGrid({ grid, onCellClick, onEntryClick }: TimetableGridProps) {
  // day:slot -> lesson. Built once per render rather than searched per cell.
  const byCell = new Map<string, TimetableEntryResponse>()
  for (const entry of grid.entries) {
    byCell.set(`${entry.dayOfWeek}:${entry.periodSlotId}`, entry)
  }

  const editable = Boolean(onCellClick)

  if (grid.slots.length === 0) {
    return null
  }

  return (
    <>
      {/* ------------------------------------------------ phone: by day */}
      <div className="space-y-4 sm:hidden">
        {grid.workingDays.map((day) => (
          <section key={day} className="rounded-lg border border-ink-200 bg-white">
            <h3 className="border-b border-ink-200 px-4 py-2.5 text-sm font-semibold text-ink-900">
              {DAY_NAMES[day]}
            </h3>
            <ul className="divide-y divide-ink-100">
              {grid.slots.map((slot) => {
                const entry = byCell.get(`${day}:${slot.id}`)
                return (
                  <li key={slot.id}>
                    <CellButton
                      // The day is in the visible heading above, but not in
                      // this button's accessible name unless it is put there:
                      // otherwise every "Add a lesson, Period 1" in the week
                      // sounds identical to a screen reader.
                      label={`${DAY_NAMES[day]}, ${slot.displayName}, ${time(slot.startTime)}`}
                      entry={entry}
                      slotName={slot.displayName}
                      slotTime={`${time(slot.startTime)}-${time(slot.endTime)}`}
                      isBreak={slot.breakSlot}
                      scope={grid.scope}
                      editable={editable && !slot.breakSlot}
                      onClick={() => {
                        if (entry) onEntryClick?.(entry)
                        else if (!slot.breakSlot) onCellClick?.(day, slot.id)
                      }}
                      stacked
                    />
                  </li>
                )
              })}
            </ul>
          </section>
        ))}
      </div>

      {/* ------------------------------------------ tablet and up: table */}
      <div className="hidden overflow-x-auto sm:block">
        <table className="w-full min-w-[40rem] border-collapse text-sm">
          <caption className="sr-only">
            {grid.scopeName}, {grid.sessionName}
          </caption>
          <thead>
            <tr>
              <th
                scope="col"
                className="w-28 border border-ink-200 bg-ink-50 px-2 py-2 text-left text-xs font-semibold text-ink-600"
              >
                Period
              </th>
              {grid.workingDays.map((day) => (
                <th
                  key={day}
                  scope="col"
                  className="border border-ink-200 bg-ink-50 px-2 py-2 text-left text-xs font-semibold text-ink-600"
                >
                  <span className="hidden md:inline">{DAY_NAMES[day]}</span>
                  <span className="md:hidden">{DAY_SHORT[day]}</span>
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {grid.slots.map((slot) => (
              <tr key={slot.id} className={cn(slot.breakSlot && 'bg-amber-50/60')}>
                <th
                  scope="row"
                  className="border border-ink-200 px-2 py-2 text-left align-top text-xs font-medium text-ink-700"
                >
                  {slot.displayName}
                  <span className="mt-0.5 block font-normal text-ink-500">
                    {time(slot.startTime)}-{time(slot.endTime)}
                  </span>
                </th>

                {grid.workingDays.map((day) => {
                  const entry = byCell.get(`${day}:${slot.id}`)
                  return (
                    <td
                      key={day}
                      className="border border-ink-200 p-0 align-top"
                    >
                      <CellButton
                        label={`${DAY_NAMES[day]}, ${slot.displayName}`}
                        entry={entry}
                        slotName={slot.displayName}
                        slotTime={`${time(slot.startTime)}-${time(slot.endTime)}`}
                        isBreak={slot.breakSlot}
                        scope={grid.scope}
                        editable={editable && !slot.breakSlot}
                        onClick={() => {
                          if (entry) onEntryClick?.(entry)
                          else if (!slot.breakSlot) onCellClick?.(day, slot.id)
                        }}
                      />
                    </td>
                  )
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}

interface CellButtonProps {
  label: string
  entry: TimetableEntryResponse | undefined
  slotName: string
  slotTime: string
  isBreak: boolean
  scope: TimetableGridResponse['scope']
  editable: boolean
  onClick: () => void
  /** Phone layout: show the period name alongside the lesson. */
  stacked?: boolean
}

/** One cell, in whichever of the two layouts is showing. */
function CellButton({
  label,
  entry,
  slotName,
  slotTime,
  isBreak,
  scope,
  editable,
  onClick,
  stacked = false,
}: CellButtonProps) {
  const interactive = editable || (entry != null && editable)

  const body = (
    <>
      {stacked && (
        <span className="mb-1 block text-xs font-medium text-ink-500">
          {slotName} &middot; {slotTime}
        </span>
      )}

      {isBreak ? (
        <span className="inline-flex items-center gap-1.5 text-xs font-medium text-amber-700">
          <Coffee className="size-3.5" aria-hidden="true" />
          Break
        </span>
      ) : entry ? (
        <span className={cn('block rounded-lg border-l-4 px-2.5 py-1.5', subjectColour(entry.subjectId))}>
          {scope === 'TEACHER' ? (
            // A teacher's own grid: which class they are in is the question, so the class leads and the
            // subject (usually the same all week) is the smaller line; the room is its number only
            // (owner, 2026-11-01: "Room" was repeated in every box).
            <>
              <span className="block text-sm font-medium text-ink-900">{entry.sectionName}</span>
              <span className="mt-0.5 block text-xs text-ink-600">{entry.subjectName}</span>
              {entry.room && (
                <span className="mt-0.5 flex items-center gap-1 text-xs text-ink-500">
                  <DoorOpen className="size-3 shrink-0" aria-hidden="true" />
                  <span className="sr-only">Room </span>
                  {entry.room}
                </span>
              )}
            </>
          ) : (
          <>
          <span className="block text-sm font-medium text-ink-900">{entry.subjectName}</span>
          {/* On a section's grid the teacher is the second line. */}
          {/* A missing teacher is the editor's to-do, not something to show a
              parent, a student or a read-only viewer. */}
          {(entry.staffName != null || editable) && (
            <span className="mt-0.5 block text-xs text-ink-500">{entry.staffName ?? 'No teacher yet'}</span>
          )}
          {entry.staffName == null && editable && (
            <Badge tone="warning" className="mt-1.5">
              needs a teacher
            </Badge>
          )}
          {entry.room && (
            <span className="mt-0.5 block text-xs text-ink-500">Room {entry.room}</span>
          )}
          </>
          )}
        </span>
      ) : editable ? (
        // An empty cell that can be filled: plainly a place to click.
        <span className="flex min-h-11 items-center justify-center gap-1.5 rounded-lg border-2 border-dashed border-teal-200 bg-teal-50/40 text-xs font-medium text-teal-700 transition-colors group-hover:border-teal-400 group-hover:bg-teal-50">
          <span className="flex size-5 items-center justify-center rounded-full bg-teal-600 text-white">
            <Plus className="size-3.5" aria-hidden="true" />
          </span>
          Add
        </span>
      ) : (
        <span className="text-xs text-ink-500">Free</span>
      )}
    </>
  )

  if (!interactive) {
    return <div className="block p-1.5 text-left">{body}</div>
  }

  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={entry ? `${entry.subjectName}, ${label}` : `Add a lesson, ${label}`}
      className="group block w-full p-1.5 text-left transition-colors hover:bg-ink-50/60 focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-teal-500"
    >
      {body}
    </button>
  )
}
