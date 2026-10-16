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
vi.mock('@/api/endpoints/academics', () => ({ fetchSections: vi.fn(), fetchCurriculum: vi.fn() }))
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
  vi.mocked(staff.fetchTeachers).mockResolvedValue([{ id: 't1', fullName: 'Priya Nair' }] as never)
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

  it('an empty box in the grid is a coloured "+", and opens the same popup with its day and period filled in', async () => {
    const user = userEvent.setup()
    renderPage(<TimetablePage />)
    await screen.findByRole('option', { name: 'Grade 5 - A' })
    await user.selectOptions(screen.getByLabelText('Section'), 's1')

    const cells = await screen.findAllByRole('button', { name: 'Add a lesson, Monday, Period 3' })
    await user.click(cells[0]!)
    const popup = await screen.findByRole('dialog', { name: 'Add lesson' })
    expect(within(popup).getByLabelText('Class and section')).toHaveValue('s1')
    expect(within(popup).getByLabelText('Day')).toHaveValue('1')
    expect(within(popup).getByLabelText('Period')).toHaveValue('p3')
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
