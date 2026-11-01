import { render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { TimetableGridResponse } from '@/api/types'
import { TimetableGrid } from './TimetableGrid'

const grid: TimetableGridResponse = {
  scope: 'SECTION',
  scopeId: 'section-a',
  scopeName: 'Grade 5 - A',
  sessionName: '2026-2027',
  workingDays: [1],
  slots: [
    {
      id: 'p1', periodNumber: 1, label: null, displayName: 'Period 1', startTime: '08:00:00',
      endTime: '08:45:00', breakSlot: false, campusId: null, campusName: null, inUse: true,
    },
  ],
  entries: [
    {
      id: 'e1', sectionId: 'section-a', sectionName: 'Grade 5 - A', dayOfWeek: 1, periodSlotId: 'p1',
      periodName: 'Period 1', startTime: '08:00:00', endTime: '08:45:00', subjectId: 'maths',
      subjectName: 'Mathematics', subjectCode: 'MATH', staffId: null, staffName: null, room: 'R-10',
    },
  ],
  unstaffed: 1,
}

describe('TimetableGrid', () => {
  it('flags a lesson with no teacher to whoever edits the timetable', () => {
    render(<TimetableGrid grid={grid} onCellClick={() => {}} />)
    expect(screen.getAllByText('needs a teacher').length).toBeGreaterThan(0)
    expect(screen.getAllByText('No teacher yet').length).toBeGreaterThan(0)
  })

  it('keeps that to-do out of a read-only grid, such as the portal', () => {
    render(<TimetableGrid grid={grid} />)
    expect(screen.getAllByText('Mathematics').length).toBeGreaterThan(0)
    expect(screen.queryByText('needs a teacher')).not.toBeInTheDocument()
    expect(screen.queryByText('No teacher yet')).not.toBeInTheDocument()
  })
})

describe("A teacher's timetable", () => {
  const teacherGrid: TimetableGridResponse = {
    ...grid, scope: 'TEACHER', scopeId: 't1', scopeName: 'Kavitha Rao',
    entries: [{ ...grid.entries[0]!, staffId: 't1', staffName: 'Kavitha Rao' }], unstaffed: 0,
  }

  it('leads with the class, the subject smaller under it, and the room without the word "Room" on show', () => {
    const { container } = render(<TimetableGrid grid={teacherGrid} />)
    const cell = within(container.querySelector('table')!)
    const cls = cell.getAllByText('Grade 5 - A')[0]!
    const subject = cell.getAllByText('Mathematics')[0]!
    expect(cls).toHaveClass('text-sm', 'font-medium')
    expect(subject).toHaveClass('text-xs')
    // The class comes first.
    expect(cls.compareDocumentPosition(subject) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    // The room is its number; "Room" is only read out, not shown.
    const room = cell.getAllByText('R-10')[0]!
    expect(room.textContent).toBe('Room R-10')
    expect(within(room).getByText('Room')).toHaveClass('sr-only')
  })

  it("a section's timetable is unchanged: subject first, then the teacher, then \"Room\"", () => {
    render(<TimetableGrid grid={{ ...grid, entries: [{ ...grid.entries[0]!, staffName: 'Kavitha Rao' }] }} />)
    expect(screen.getAllByText('Mathematics')[0]).toHaveClass('text-sm', 'font-medium')
    expect(screen.getAllByText('Kavitha Rao')[0]).toHaveClass('text-xs')
    expect(screen.getAllByText('Room R-10').length).toBeGreaterThan(0)
  })
})
