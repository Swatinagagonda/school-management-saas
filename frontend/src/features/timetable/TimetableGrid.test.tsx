import { render, screen } from '@testing-library/react'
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
