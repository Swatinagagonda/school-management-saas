import { useQuery } from '@tanstack/react-query'
import { DoorOpen } from 'lucide-react'
import type { CSSProperties } from 'react'
import { useSearchParams } from 'react-router-dom'
import { fetchImageDataUrl } from '@/api/client'
import { fetchSections } from '@/api/endpoints/academics'
import { fetchMyTimetable, fetchSectionTimetable, fetchTeacherTimetable } from '@/api/endpoints/timetable'
import type { TimetableGridResponse } from '@/api/types'
import { useAuth } from '@/features/auth/AuthProvider'
import { Paper, PrintShell } from '@/features/finance/print/PrintShell'
import { usePrintFrame } from '@/features/finance/print/printFrame'
import { numbersLine } from '@/features/finance/print/printLook'
import { localToday, showMonth } from '@/lib/dates'

const DAY_NAMES = ['', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']

/*
 * The sheet: one A4 landscape page with 12 mm margins on all four sides (the @page margin, so nothing
 * touches the paper's edge), leaving 273 x 186 mm. The heading, the table and the "Printed on" line share
 * those edges. The header,
 * the day-name row and the footer have fixed heights; the lesson rows share what is left evenly and
 * break rows are thinner, so the table fills the page and still fits with 10 or more periods (the
 * text steps down from 11 pt to 9 pt as the rows get shorter). Sizes in pt and mm: this is for paper.
 */
const MARGIN_MM = 12
const SHEET = { width: 297 - 2 * MARGIN_MM, height: 210 - 2 * MARGIN_MM }
const HEADER_MM = 42
const DAY_ROW_MM = 8
const FOOTER_MM = 7
const BREAK_ROW_MM = 6.5

/** "01 Nov 2026", with the same month names as everywhere else ("Sep", never "Sept"). */
function printedOn(isoDate: string) {
  return `${isoDate.slice(8, 10)} ${showMonth(isoDate.slice(0, 7))}`
}

/** The school's address, phone and numbers under its name, from the shared letterhead, in one small line. */
function SchoolLines() {
  const school = usePrintFrame()?.school
  if (!school) return null
  const line = [[school.address, school.city].filter(Boolean).join(', '), school.phone, school.email, numbersLine(school)]
    .filter(Boolean)
    .join(' · ')
  return line ? <p style={{ fontSize: '8.5pt', color: '#333', marginTop: '0.5mm' }}>{line}</p> : null
}

/** " by Meena Rao", after the printed date. */
function PrintedByName() {
  const by = usePrintFrame()?.printedBy
  return by ? <> by {by}</> : null
}

/**
 * One week's timetable on a sheet of A4, landscape: /print/timetable?sectionId= (a class and section)
 * or ?staffId= (a teacher). Opened from the Print button on the Section and Teacher timetable pages;
 * printed with the browser's own print window. Readable by whoever may read that timetable, as on screen.
 */
export function TimetablePrintPage() {
  const [params] = useSearchParams()
  const sectionId = params.get('sectionId')
  const staffId = params.get('staffId')
  // ?mine=1: the signed-in teacher's own week, found by the server from the account (2026-11-18).
  const mine = params.get('mine') === '1'
  const { user } = useAuth()
  const query = useQuery({
    queryKey: ['timetable', 'print', sectionId, staffId, mine],
    queryFn: () => (sectionId ? fetchSectionTimetable(sectionId) : mine ? fetchMyTimetable() : fetchTeacherTimetable(staffId!)),
    enabled: Boolean(sectionId || staffId || mine),
  })
  const grid = query.data
  // The section's class teacher, for its sheet. The same list the timetable page reads; if it cannot be
  // read, the sheet simply has no class teacher.
  const sections = useQuery({ queryKey: ['academics', 'sections'], queryFn: fetchSections, enabled: Boolean(sectionId) })
  const classTeacher = sections.data?.find((s) => s.id === sectionId)?.classTeacherName ?? null
  // The logo, which any signed-in member of the school may read; the name from the sign-in.
  const logo = useQuery({
    queryKey: ['school', 'logo', 'print'],
    queryFn: () => fetchImageDataUrl('/settings/school/logo'),
    enabled: Boolean(user?.schoolLogoUrl),
    staleTime: 5 * 60_000,
    retry: false,
  })

  return (
    <PrintShell
      title={grid ? `Timetable · ${grid.scopeName}` : 'Timetable'}
      orientation="landscape"
      marginMm={MARGIN_MM}
      isLoading={Boolean(sectionId || staffId || mine) && query.isPending}
      error={sectionId || staffId || mine ? query.error : new Error('Choose a class or a teacher first.')}
    >
      {grid && (
        // On screen the paper shows the same 12 mm margin round the sheet; on paper the @page margin gives it.
        <Paper className="w-fit overflow-hidden p-[12mm] print:p-0!" footer={false}>
          <div
            data-testid="print-sheet"
            className="flex flex-col"
            style={{ width: `${SHEET.width}mm`, height: `${SHEET.height}mm`, color: '#111', boxSizing: 'content-box' }}
          >
            <header className="flex flex-col items-center justify-center text-center" style={{ height: `${HEADER_MM}mm` }}>
              <div className="flex items-center justify-center gap-[3mm]">
                {logo.data && <img src={logo.data} alt="" style={{ height: '12mm', width: 'auto', maxWidth: '30mm', objectFit: 'contain' }} />}
                <p className="font-bold leading-tight" style={{ fontSize: '20pt' }}>{user?.schoolName}</p>
              </div>
              <SchoolLines />
              <p className="font-bold leading-tight" style={{ fontSize: '14pt', marginTop: '1.5mm' }}>
                {grid.scope === 'TEACHER' ? 'Teacher Timetable' : 'Class Timetable'}
              </p>
              <p className="font-bold leading-tight" style={{ fontSize: '16pt', marginTop: '0.5mm' }}>{grid.scopeName}</p>
              <p data-testid="print-details" style={{ fontSize: '11pt', color: '#333', marginTop: '1mm' }}>
                {[grid.scope === 'SECTION' && classTeacher ? `Class teacher: ${classTeacher}` : null, `Session ${grid.sessionName}`]
                  .filter(Boolean)
                  .join(' · ')}
              </p>
            </header>
            {grid.slots.length === 0 ? (
              <p className="flex-1 text-center" style={{ fontSize: '11pt' }}>No periods are set up yet.</p>
            ) : (
              <PrintGrid grid={grid} />
            )}
            <div
              className="mt-auto flex items-end justify-between"
              style={{ height: `${FOOTER_MM}mm`, fontSize: '8pt', color: '#333' }}
            >
              <span className="border-t border-[#111] pt-[0.5mm] text-center" style={{ width: '45mm' }}>Principal</span>
              <span data-testid="print-footer">
                Printed on {printedOn(localToday())}
                <PrintedByName />
              </span>
            </div>
          </div>
        </Paper>
      )}
    </PrintShell>
  )
}

function PrintGrid({ grid }: { grid: TimetableGridResponse }) {
  const teacher = grid.scope === 'TEACHER'
  const at = (day: number, slotId: string) => grid.entries.find((e) => e.dayOfWeek === day && e.periodSlotId === slotId)
  const breaks = grid.slots.filter((s) => s.breakSlot).length
  const lessons = grid.slots.length - breaks
  const tableMm = SHEET.height - HEADER_MM - FOOTER_MM
  const rowMm = Math.max((tableMm - DAY_ROW_MM - breaks * BREAK_ROW_MM) / Math.max(lessons, 1), 8)
  // Shorter rows, smaller text: 11 pt while there is room, then 10, then 9.
  const fontPt = rowMm >= 13 ? 11 : rowMm >= 11 ? 10 : 9
  const cell: CSSProperties = { border: '0.3mm solid #111', padding: '0.8mm 1.5mm', verticalAlign: 'top' }

  return (
    <table
      className="w-full border-collapse"
      style={{ tableLayout: 'fixed', fontSize: `${fontPt}pt`, lineHeight: 1.2 }}
      data-font-pt={fontPt}
    >
      <caption className="sr-only">
        {grid.scopeName}, session {grid.sessionName}
      </caption>
      <colgroup>
        <col style={{ width: '27mm' }} />
        {grid.workingDays.map((day) => (
          <col key={day} />
        ))}
      </colgroup>
      <thead>
        <tr style={{ height: `${DAY_ROW_MM}mm`, background: '#f3f3f3' }}>
          <th scope="col" style={{ ...cell, verticalAlign: 'middle' }} className="text-left font-bold">Period</th>
          {grid.workingDays.map((day) => (
            <th key={day} scope="col" style={{ ...cell, verticalAlign: 'middle' }} className="text-center font-bold">
              {DAY_NAMES[day]}
            </th>
          ))}
        </tr>
      </thead>
      <tbody>
        {grid.slots.map((slot) =>
          slot.breakSlot ? (
            <tr key={slot.id} style={{ height: `${BREAK_ROW_MM}mm`, background: '#e4e4e4' }}>
              <th
                scope="row"
                colSpan={grid.workingDays.length + 1}
                style={{ ...cell, verticalAlign: 'middle' }}
                className="text-center font-semibold"
              >
                {slot.displayName} · {slot.startTime.slice(0, 5)}–{slot.endTime.slice(0, 5)}
              </th>
            </tr>
          ) : (
            <tr key={slot.id} style={{ height: `${rowMm}mm` }}>
              <th scope="row" style={cell} className="text-left font-normal">
                <span className="block font-bold">{slot.displayName}</span>
                <span className="block" style={{ fontSize: '0.9em' }}>{slot.startTime.slice(0, 5)}–{slot.endTime.slice(0, 5)}</span>
              </th>
              {grid.workingDays.map((day) => {
                const entry = at(day, slot.id)
                const second = entry ? (teacher ? entry.subjectName : entry.staffName) : null
                return (
                  <td key={day} style={cell}>
                    {entry && (
                      <>
                        {/* A section's sheet: the subject, then the teacher. A teacher's: the class, then the subject. */}
                        <span className="block font-bold">{teacher ? entry.sectionName : entry.subjectName}</span>
                        {second && (
                          <span className="block" style={{ fontSize: '0.9em', color: '#222' }}>{second}</span>
                        )}
                        {/* The room on its own line, only when the lesson has one; no dot in front, so a long
                            name ("Science Lab") never wraps into a line starting with "·" (owner, 2026-11-01). */}
                        {entry.room && (
                          <span className="flex items-center gap-0.5" style={{ fontSize: '0.85em', color: '#222' }} data-testid="print-room">
                            <DoorOpen className="shrink-0" style={{ width: '0.9em', height: '0.9em' }} aria-hidden="true" />
                            <span className="sr-only">Room </span>
                            {entry.room}
                          </span>
                        )}
                      </>
                    )}
                  </td>
                )
              })}
            </tr>
          ),
        )}
      </tbody>
    </table>
  )
}
