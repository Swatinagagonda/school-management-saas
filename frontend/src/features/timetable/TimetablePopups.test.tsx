import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as academics from '@/api/endpoints/academics'
import * as staff from '@/api/endpoints/staff'
import * as timetable from '@/api/endpoints/timetable'
import type { TimetableGridResponse } from '@/api/types'
import { PeriodSlotsPage } from './PeriodSlotsPage'
import { TimetablePage } from './TimetablePage'

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: () => true }),
}))
vi.mock('@/api/endpoints/academics', () => ({ fetchSections: vi.fn(), fetchCurriculum: vi.fn(), fetchSectionAssignments: vi.fn() }))
vi.mock('@/api/endpoints/staff', () => ({ fetchTeachers: vi.fn() }))
vi.mock('@/api/endpoints/timetable', () => ({
  fetchSectionTimetable: vi.fn(),
  createTimetableEntry: vi.fn(),
  updateTimetableEntry: vi.fn(),
  deleteTimetableEntry: vi.fn(),
  fetchPeriodSlots: vi.fn(),
  createPeriodSlot: vi.fn(),
  deletePeriodSlot: vi.fn(),
}))

const slot = (id: string, n: number, breakSlot = false) => ({
  id, periodNumber: n, label: breakSlot ? 'Break' : null, displayName: breakSlot ? 'Break' : `Period ${n}`,
  startTime: `0${8 + n}:00:00`, endTime: `0${8 + n}:45:00`, breakSlot, campusId: null, campusName: null, inUse: false,
})

const GRID: TimetableGridResponse = {
  scope: 'SECTION', scopeId: 's1', scopeName: 'Grade 5 - A', sessionName: '2026-2027', workingDays: [1, 2],
  slots: [slot('p1', 1), slot('br', 2, true), slot('p3', 3)], entries: [], unstaffed: 0,
}

const assignment = (staffId: string, teacherName: string, subjectId: string) => ({
  id: `${staffId}-${subjectId}`, staffId, teacherName, employeeNumber: 'E1', sectionId: 's1', sectionName: 'Grade 5 - A',
  subjectId, subjectName: subjectId, subjectCode: subjectId, sessionName: '2026-2027',
})

/** Opens the popup from the Monday, Period 3 box of Grade 5 - A. */
async function openFromBox(user: ReturnType<typeof userEvent.setup>) {
  await screen.findByRole('option', { name: 'Grade 5 - A' })
  await user.selectOptions(screen.getByLabelText('Section'), 's1')
  const cells = await screen.findAllByRole('button', { name: 'Add a lesson, Monday, Period 3' })
  await user.click(cells[0]!)
  return screen.findByRole('dialog', { name: 'Add lesson' })
}

function renderPage(node: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>{node}</MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(academics.fetchSections).mockResolvedValue([
    { id: 's1', name: 'A', displayName: 'Grade 5 - A', classId: 'c5', className: 'Grade 5', occupied: 5, classTeacherId: null },
  ] as never)
  vi.mocked(academics.fetchCurriculum).mockResolvedValue([{ subjectId: 'maths', subjectName: 'Mathematics' }] as never)
  vi.mocked(staff.fetchTeachers).mockResolvedValue([
    { id: 't1', fullName: 'Priya Nair' }, { id: 't2', fullName: 'Ravi Kumar' }, { id: 't3', fullName: 'Meena Iyer' },
  ] as never)
  // Classes > Subjects: Priya teaches Mathematics in Grade 5 - A.
  vi.mocked(academics.fetchSectionAssignments).mockResolvedValue([assignment('t1', 'Priya Nair', 'maths')] as never)
  vi.mocked(timetable.fetchSectionTimetable).mockResolvedValue(GRID)
  vi.mocked(timetable.createTimetableEntry).mockResolvedValue({} as never)
})

describe('Adding a lesson', () => {
  it('"+ Add lesson" opens a popup asking for the class, day, period, subject and teacher', async () => {
    const user = userEvent.setup()
    renderPage(<TimetablePage />)

    await user.click(await screen.findByRole('button', { name: 'Add lesson' }))
    const popup = await screen.findByRole('dialog', { name: 'Add lesson' })
    const add = within(popup).getByRole('button', { name: 'Add lesson' })
    expect(add).toBeDisabled()

    await user.selectOptions(within(popup).getByLabelText('Class and section'), 's1')
    await within(popup).findByRole('option', { name: 'Tuesday' })
    // Breaks are not offered as periods.
    expect(within(popup).queryByRole('option', { name: /^Break/ })).not.toBeInTheDocument()
    await user.selectOptions(within(popup).getByLabelText('Day'), '2')
    await user.selectOptions(within(popup).getByLabelText('Period'), 'p3')
    await within(popup).findByRole('option', { name: 'Mathematics' })
    await user.selectOptions(within(popup).getByLabelText('Subject'), 'maths')
    await user.selectOptions(within(popup).getByLabelText('Teacher'), 't1')
    await user.click(add)

    expect(timetable.createTimetableEntry).toHaveBeenCalledWith({
      sectionId: 's1', dayOfWeek: 2, periodSlotId: 'p3', subjectId: 'maths', staffId: 't1', room: null,
    })
  })

  it('an empty box opens the popup with its class, day and period as one line, asking only subject, teacher and room', async () => {
    const user = userEvent.setup()
    renderPage(<TimetablePage />)
    const popup = within(await openFromBox(user))

    expect(popup.getByTestId('lesson-slot')).toHaveTextContent('Grade 5 - A · Monday · Period 3')
    expect(popup.queryByLabelText('Class and section')).not.toBeInTheDocument()
    expect(popup.queryByLabelText('Day')).not.toBeInTheDocument()
    expect(popup.queryByLabelText('Period')).not.toBeInTheDocument()
    expect(popup.getByLabelText('Subject')).toBeInTheDocument()
    expect(popup.getByLabelText('Teacher')).toBeInTheDocument()
    expect(popup.getByLabelText('Room')).toBeInTheDocument()

    // "Change day or period" brings the full dropdowns back, filled in.
    await user.click(popup.getByRole('button', { name: 'Change day or period' }))
    expect(popup.getByLabelText('Class and section')).toHaveValue('s1')
    expect(popup.getByLabelText('Day')).toHaveValue('1')
    expect(popup.getByLabelText('Period')).toHaveValue('p3')
  })

  it("the only teacher assigned to the subject is filled in, said so, and can be changed; only assigned teachers are listed", async () => {
    const user = userEvent.setup()
    renderPage(<TimetablePage />)
    const popup = within(await openFromBox(user))
    await popup.findByRole('option', { name: 'Mathematics' })
    await user.selectOptions(popup.getByLabelText('Subject'), 'maths')

    const teacher = popup.getByLabelText('Teacher')
    expect(teacher).toHaveValue('t1')
    expect(popup.getByTestId('teacher-auto')).toHaveTextContent('Filled in for you: the only teacher assigned to Mathematics')
    // Ravi and Meena are not assigned Mathematics here, so they are not offered.
    expect(within(teacher).getAllByRole('option').map((o) => o.textContent)).toEqual(['No teacher for now', 'Priya Nair'])

    // Changing it is one choice away, and the note goes.
    await user.selectOptions(teacher, '')
    expect(teacher).toHaveValue('')
    expect(popup.queryByTestId('teacher-auto')).not.toBeInTheDocument()

    await user.selectOptions(teacher, 't1')
    await user.click(popup.getByRole('button', { name: 'Add lesson' }))
    expect(timetable.createTimetableEntry).toHaveBeenCalledWith({
      sectionId: 's1', dayOfWeek: 1, periodSlotId: 'p3', subjectId: 'maths', staffId: 't1', room: null,
    })
  })

  it('two teachers assigned: both offered, neither picked for you', async () => {
    vi.mocked(academics.fetchSectionAssignments).mockResolvedValue([
      assignment('t1', 'Priya Nair', 'maths'), assignment('t2', 'Ravi Kumar', 'maths'),
    ] as never)
    const user = userEvent.setup()
    renderPage(<TimetablePage />)
    const popup = within(await openFromBox(user))
    await popup.findByRole('option', { name: 'Mathematics' })
    await user.selectOptions(popup.getByLabelText('Subject'), 'maths')
    const teacher = popup.getByLabelText('Teacher')
    expect(teacher).toHaveValue('')
    expect(within(teacher).getAllByRole('option').map((o) => o.textContent)).toEqual(['No teacher for now', 'Priya Nair', 'Ravi Kumar'])
    expect(popup.queryByTestId('teacher-auto')).not.toBeInTheDocument()
  })

  it('no teacher assigned: says so with a link to assign one, and the lesson still saves without a teacher', async () => {
    vi.mocked(academics.fetchSectionAssignments).mockResolvedValue([])
    const user = userEvent.setup()
    renderPage(<TimetablePage />)
    const popup = within(await openFromBox(user))
    await popup.findByRole('option', { name: 'Mathematics' })
    await user.selectOptions(popup.getByLabelText('Subject'), 'maths')

    const note = popup.getByTestId('teacher-none')
    expect(note).toHaveTextContent('No teacher is assigned to Mathematics for Grade 5 - A yet. You can save the lesson without one.')
    expect(within(note).getByRole('link', { name: 'Assign a teacher' })).toHaveAttribute('href', '/academics/classes/c5/curriculum')

    await user.click(popup.getByRole('button', { name: 'Add lesson' }))
    expect(timetable.createTimetableEntry).toHaveBeenCalledWith({
      sectionId: 's1', dayOfWeek: 1, periodSlotId: 'p3', subjectId: 'maths', staffId: null, room: null,
    })
  })

  it('if the assignments cannot be read, every teacher is offered as before', async () => {
    vi.mocked(academics.fetchSectionAssignments).mockRejectedValue(new Error('offline'))
    const user = userEvent.setup()
    renderPage(<TimetablePage />)
    const popup = within(await openFromBox(user))
    await popup.findByRole('option', { name: 'Mathematics' })
    await user.selectOptions(popup.getByLabelText('Subject'), 'maths')
    expect(within(popup.getByLabelText('Teacher')).getAllByRole('option')).toHaveLength(4)
  })
})

describe('Period timings', () => {
  it('adds a period in a popup, not a form pushed into the page', async () => {
    vi.mocked(timetable.fetchPeriodSlots).mockResolvedValue([slot('p1', 1)])
    vi.mocked(timetable.createPeriodSlot).mockResolvedValue(slot('p2', 2) as never)
    const user = userEvent.setup()
    renderPage(<PeriodSlotsPage />)

    expect(await screen.findByRole('heading', { level: 1, name: 'Period timings' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Add period' }))
    const popup = await screen.findByRole('dialog', { name: 'Add a period' })
    await user.click(within(popup).getByRole('button', { name: 'Add period' }))
    expect(timetable.createPeriodSlot).toHaveBeenCalled()
  })
})

describe('Opened from a class list ("Timetable")', () => {
  it('starts on the section named in the link, still changeable', async () => {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/timetable?sectionId=s1']}><TimetablePage /></MemoryRouter>
      </QueryClientProvider>,
    )
    await screen.findByRole('option', { name: 'Grade 5 - A' })
    expect(screen.getByLabelText('Section')).toHaveValue('s1')
    expect(timetable.fetchSectionTimetable).toHaveBeenCalledWith('s1')
  })
})
