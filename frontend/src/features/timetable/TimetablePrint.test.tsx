import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academics from '@/api/endpoints/academics'
import * as staff from '@/api/endpoints/staff'
import * as timetable from '@/api/endpoints/timetable'
import type { TimetableGridResponse } from '@/api/types'
import { TeacherTimetablePage } from './TeacherTimetablePage'
import { TimetablePage } from './TimetablePage'
import { TimetablePrintPage } from './TimetablePrintPage'

const auth = vi.hoisted(() => ({ permissions: ['timetable:read'] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { schoolName: 'Green Valley School', schoolLogoUrl: null },
    can: (p: string) => auth.permissions.includes(p),
  }),
}))
vi.mock('@/api/endpoints/academics', () => ({ fetchSections: vi.fn(), fetchCurriculum: vi.fn(), fetchSectionAssignments: vi.fn() }))
vi.mock('@/api/endpoints/staff', () => ({ fetchTeachers: vi.fn() }))
vi.mock('@/api/endpoints/timetable', () => ({
  fetchSectionTimetable: vi.fn(), fetchTeacherTimetable: vi.fn(), fetchMyTimetable: vi.fn(),
  createTimetableEntry: vi.fn(), updateTimetableEntry: vi.fn(), deleteTimetableEntry: vi.fn(),
}))

const slot = (id: string, n: number, start: string, end: string, breakSlot = false) => ({
  id, periodNumber: n, label: breakSlot ? 'Short break' : null, displayName: breakSlot ? 'Short break' : `Period ${n}`,
  startTime: `${start}:00`, endTime: `${end}:00`, breakSlot, campusId: null, campusName: null, inUse: true,
})
const entry = { id: 'e1', sectionId: 's1', sectionName: 'Grade 5 - A', dayOfWeek: 1, periodSlotId: 'p1', periodName: 'Period 1',
  startTime: '08:30:00', endTime: '09:15:00', subjectId: 'maths', subjectName: 'Mathematics', subjectCode: 'MATH',
  staffId: 't1', staffName: 'Deepa Menon', room: '5A' }
const SECTION: TimetableGridResponse = {
  scope: 'SECTION', scopeId: 's1', scopeName: 'Grade 5 - A', sessionName: '2026-2027', workingDays: [1, 2],
  slots: [slot('p1', 1, '08:30', '09:15'), slot('br', 2, '09:15', '09:30', true)], entries: [entry], unstaffed: 0,
}
const TEACHER: TimetableGridResponse = { ...SECTION, scope: 'TEACHER', scopeId: 't1', scopeName: 'Deepa Menon' }

function renderAt(path: string, node: React.ReactNode) {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}>{node}</MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.permissions = ['timetable:read']
  vi.mocked(timetable.fetchSectionTimetable).mockResolvedValue(SECTION)
  vi.mocked(timetable.fetchTeacherTimetable).mockResolvedValue(TEACHER)
  vi.mocked(academics.fetchSections).mockResolvedValue([
    { id: 's1', name: 'A', displayName: 'Grade 5 - A', classId: 'c5', className: 'Grade 5', occupied: 5,
      classTeacherId: 't9', classTeacherName: 'Lakshmi Rao' },
  ] as never)
  vi.mocked(staff.fetchTeachers).mockResolvedValue([{ id: 't1', fullName: 'Deepa Menon' }] as never)
})

describe('Printing a timetable', () => {
  it("a section's week: school, section and session at the top; days across, periods down; breaks shown", async () => {
    renderAt('/print/timetable?sectionId=s1', <TimetablePrintPage />)
    const table = await screen.findByRole('table')
    // Centred: the school, "Class Timetable", the class, then the class teacher and session.
    expect(screen.getByText('Green Valley School').closest('header')).toHaveClass('text-center')
    expect(screen.getByText('Class Timetable')).toBeInTheDocument()
    expect(screen.getByText('Grade 5 - A', { selector: 'header p' })).toBeInTheDocument()
    await vi.waitFor(() => expect(screen.getByTestId('print-details')).toHaveTextContent('Class teacher: Lakshmi Rao · Session 2026-2027'))
    expect(within(table).getAllByRole('columnheader').map((h) => h.textContent)).toEqual(['Period', 'Monday', 'Tuesday'])
    const first = within(table).getByRole('row', { name: /Period 1/ })
    expect(first).toHaveTextContent('08:30–09:15')
    // Subject in bold, then the teacher and the room.
    expect(within(first).getByText('Mathematics')).toHaveClass('font-bold')
    expect(first).toHaveTextContent(/Mathematics\s*Deepa Menon\s*Room 5A/)
    // The room on its own line, with no dot in front of it.
    const room = within(first).getAllByTestId('print-room')[0]!
    expect(room).toHaveClass('flex')
    expect(room.textContent).toBe('Room 5A')
    expect(first.textContent).not.toContain('·')
    // A break: one full-width row with its name and times.
    const breakRow = within(table).getByRole('row', { name: /Short break/ })
    expect(within(breakRow).getByRole('rowheader')).toHaveAttribute('colspan', '3')
    expect(breakRow).toHaveTextContent('Short break · 09:15–09:30')
    // "Printed on 01 Nov 2026": a short month name; " by …" follows when someone is signed in (2026-11-06).
    expect(screen.getByTestId('print-footer')).toHaveTextContent(/^Printed on \d{2} [A-Z][a-z]{2} \d{4}( by .+)?$/)
    expect(timetable.fetchSectionTimetable).toHaveBeenCalledWith('s1')
  })

  it("a teacher's week leads with the class, as on screen", async () => {
    renderAt('/print/timetable?staffId=t1', <TimetablePrintPage />)
    const table = await screen.findByRole('table')
    expect(screen.getByText('Teacher Timetable')).toBeInTheDocument()
    expect(screen.getByText('Deepa Menon', { selector: 'header p' })).toBeInTheDocument()
    expect(screen.getByTestId('print-details')).toHaveTextContent(/^Session 2026-2027$/)
    const first = within(table).getByRole('row', { name: /Period 1/ })
    expect(within(first).getByText('Grade 5 - A')).toHaveClass('font-bold')
    expect(first).toHaveTextContent(/Grade 5 - A\s*Mathematics\s*Room 5A/)
    expect(within(first).getAllByTestId('print-room')[0]!.textContent).toBe('Room 5A')
    expect(first.textContent).not.toContain('·')
    expect(timetable.fetchTeacherTimetable).toHaveBeenCalledWith('t1')
  })

  it("the Print button on the section timetable appears once a section is chosen, for anyone who can see it", async () => {
    const user = userEvent.setup()
    renderAt('/timetable', <TimetablePage />)
    await screen.findByRole('option', { name: 'Grade 5 - A' })
    expect(screen.queryByRole('link', { name: /Print/ })).not.toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Section'), 's1')
    const print = screen.getByRole('link', { name: /Print/ })
    expect(print).toHaveAttribute('href', '/print/timetable?sectionId=s1')
    expect(print).toHaveAttribute('target', '_blank')
    // A read-only viewer: Print, but not Add lesson.
    expect(screen.queryByRole('button', { name: 'Add lesson' })).not.toBeInTheDocument()
  })

  it('a teacher (no staff list) sees My timetable, their own week, with no teacher to choose (2026-11-18)', async () => {
    vi.mocked(timetable.fetchMyTimetable).mockResolvedValue({ ...TEACHER, scopeName: 'Kavitha Rao' })
    renderAt('/timetable/teacher', <TeacherTimetablePage />)
    expect(await screen.findByRole('heading', { name: 'My timetable' })).toBeInTheDocument()
    await screen.findByRole('table')
    expect(timetable.fetchMyTimetable).toHaveBeenCalledTimes(1)
    // Never another teacher's: no id is sent, no picker, and the staff list is never asked for.
    expect(timetable.fetchTeacherTimetable).not.toHaveBeenCalled()
    expect(staff.fetchTeachers).not.toHaveBeenCalled()
    expect(screen.queryByLabelText('Teacher')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Print/ })).toHaveAttribute('href', '/print/timetable?mine=1')
  })

  it('prints my own week from ?mine=1, asking the server for "mine", never by id', async () => {
    vi.mocked(timetable.fetchMyTimetable).mockResolvedValue({ ...TEACHER, scopeName: 'Kavitha Rao' })
    renderAt('/print/timetable?mine=1', <TimetablePrintPage />)
    await screen.findByRole('table')
    expect(timetable.fetchMyTimetable).toHaveBeenCalledTimes(1)
    expect(timetable.fetchTeacherTimetable).not.toHaveBeenCalled()
  })

  it('the Print button on the teacher timetable appears once a teacher is chosen', async () => {
    const user = userEvent.setup()
    // Choosing among teachers needs the staff list (staff:read), as the office has (2026-11-18).
    auth.permissions = ['timetable:read', 'staff:read']
    renderAt('/timetable/teacher', <TeacherTimetablePage />)
    await screen.findByRole('option', { name: 'Deepa Menon' })
    expect(screen.queryByRole('link', { name: /Print/ })).not.toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Teacher'), 't1')
    expect(screen.getByRole('link', { name: /Print/ })).toHaveAttribute('href', '/print/timetable?staffId=t1')
  })

  it('a section with no class teacher: the line is left out, not left blank', async () => {
    vi.mocked(academics.fetchSections).mockResolvedValue([
      { id: 's1', name: 'A', displayName: 'Grade 5 - A', classId: 'c5', className: 'Grade 5', occupied: 5, classTeacherId: null, classTeacherName: null },
    ] as never)
    renderAt('/print/timetable?sectionId=s1', <TimetablePrintPage />)
    await screen.findByRole('table')
    expect(screen.getByTestId('print-details')).toHaveTextContent(/^Session 2026-2027$/)
  })

  it('twelve periods still fit one sheet: the rows get shorter and the text steps down to 9 pt', async () => {
    const many = Array.from({ length: 12 }, (_, i) => slot(`p${i + 1}`, i + 1, '08:00', '08:40'))
    vi.mocked(timetable.fetchSectionTimetable).mockResolvedValue({ ...SECTION, slots: [...many, slot('br', 13, '12:00', '12:20', true)] })
    renderAt('/print/timetable?sectionId=s1', <TimetablePrintPage />)
    const table = await screen.findByRole('table')
    expect(table).toHaveAttribute('data-font-pt', '9')
    // One A4 landscape page with a 12 mm white edge on all four sides: 273 x 186 mm inside it.
    expect(screen.getByTestId('print-sheet').style.height).toBe('186mm')
    expect(screen.getByTestId('print-sheet').style.width).toBe('273mm')
    // Since 2026-11-06 the page itself has no margin (so the browser prints no date or address);
    // a clear 12 mm border on the paper keeps the white edge.
    const css = document.querySelector('style')!.textContent
    expect(css).toContain('size: A4 landscape; margin: 0;')
    expect(css).toContain('border: 12mm solid transparent')
  })
})
