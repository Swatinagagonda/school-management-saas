import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as homeworkApi from '@/api/endpoints/homework'
import type { Homework, HomeworkLists, HomeworkSummary } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { localToday } from '@/lib/dates'
import { HomeworkDashboardCard } from './HomeworkDashboardCard'
import { HomeworkPage } from './HomeworkPage'

const auth = vi.hoisted(() => ({ permissions: ['homework:post', 'homework:read'] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))

vi.mock('@/api/endpoints/homework', () => ({
  fetchHomeworkLists: vi.fn(),
  fetchHomeworkOptions: vi.fn(),
  fetchNextSchoolDay: vi.fn(),
  fetchHomeworkSummary: vi.fn(),
  postHomework: vi.fn(),
  sendHomeworkNow: vi.fn(),
  uploadHomeworkFile: vi.fn(),
  removeHomeworkFile: vi.fn(),
  updateHomework: vi.fn(),
  repeatHomework: vi.fn(),
  deleteHomework: vi.fn(),
  openHomeworkFile: vi.fn(),
  staffHomeworkFilePath: (id: string) => `/homework/files/${id}`,
}))

const api = vi.mocked(homeworkApi)

function day(offset: number): string {
  const d = new Date(`${localToday()}T00:00:00`)
  d.setDate(d.getDate() + offset)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/** A day in this week (Monday = 0), as an ISO date. */
function thisWeek(index: number): string {
  const d = new Date(`${localToday()}T00:00:00`)
  return day(index - ((d.getDay() + 6) % 7))
}

function homework(overrides: Partial<Homework> = {}): Homework {
  return {
    id: 'h-1', classId: 'c5', className: 'Grade 5', subjectId: 'maths', subjectName: 'Mathematics',
    sections: [{ id: 'sa', name: 'Grade 5 - A' }], body: 'Page 12', dueOn: day(1), postedBy: 'Sana Teacher',
    mine: false, files: [], postedAt: '2026-11-06T08:00:00Z', sentNowAt: null, ...overrides,
  }
}

const EMPTY: HomeworkLists = { mine: [], myClassSections: [], myClass: [] }

function renderAt(path: string, node = <HomeworkPage />) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>
          <MemoryRouter initialEntries={[path]}>{node}</MemoryRouter>
        </ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  api.fetchHomeworkLists.mockResolvedValue(EMPTY)
  api.fetchHomeworkOptions.mockResolvedValue([
    { classId: 'c5', className: 'Grade 5', sectionId: 'sa', sectionName: 'A', subjectId: 'maths', subjectName: 'Mathematics' },
  ])
  api.fetchNextSchoolDay.mockResolvedValue(day(1))
})

describe('Homework step two', () => {
  it('the dashboard button opens the Post form straight away', async () => {
    renderAt('/homework?post=1')
    expect(await screen.findByRole('dialog', { name: 'Post homework' })).toBeInTheDocument()
  })

  it('Urgent sends it to families once it is posted; without the tick it waits for the evening', async () => {
    const user = userEvent.setup()
    api.postHomework.mockResolvedValue(homework({ id: 'h-new', mine: true }))
    api.sendHomeworkNow.mockResolvedValue(homework({ id: 'h-new', mine: true, sentNowAt: '2026-11-06T10:00:00Z' }))
    renderAt('/homework?post=1')

    const dialog = await screen.findByRole('dialog', { name: 'Post homework' })
    await waitFor(() => expect(within(dialog).getByLabelText('Section A')).toBeChecked())
    expect(within(dialog).getByText(/Otherwise families get it in the evening message/)).toBeInTheDocument()
    await user.type(within(dialog).getByLabelText('Homework'), 'Bring the project')
    await user.click(within(dialog).getByLabelText(/Urgent: send to families now/))
    await user.click(within(dialog).getByRole('button', { name: 'Post homework' }))

    await waitFor(() => expect(api.sendHomeworkNow).toHaveBeenCalledWith('h-new'))
  })

  it('without the Urgent tick nothing is sent now', async () => {
    const user = userEvent.setup()
    api.postHomework.mockResolvedValue(homework({ id: 'h-new', mine: true }))
    renderAt('/homework?post=1')

    const dialog = await screen.findByRole('dialog', { name: 'Post homework' })
    await waitFor(() => expect(within(dialog).getByLabelText('Section A')).toBeChecked())
    await user.type(within(dialog).getByLabelText('Homework'), 'Page 12')
    await user.click(within(dialog).getByRole('button', { name: 'Post homework' }))

    await waitFor(() => expect(api.postHomework).toHaveBeenCalled())
    expect(api.sendHomeworkNow).not.toHaveBeenCalled()
  })

  it("the class teacher's week shows a count per day and subject, and a box opens its homework", async () => {
    const user = userEvent.setup()
    api.fetchHomeworkLists.mockResolvedValue({
      ...EMPTY,
      myClassSections: ['Grade 5 - A'],
      myClass: [
        homework({ id: 'm1', dueOn: thisWeek(1), body: 'Maths one' }),
        homework({ id: 'm2', dueOn: thisWeek(1), body: 'Maths two' }),
        homework({ id: 'e1', subjectName: 'English', dueOn: thisWeek(3), body: 'Essay' }),
        homework({ id: 'old', subjectName: 'English', dueOn: thisWeek(-5), body: 'Last week' }),
      ],
    })
    renderAt('/homework?view=week')

    const grid = await screen.findByRole('table')
    expect(within(grid).getByRole('rowheader', { name: 'English' })).toBeInTheDocument()
    const maths = within(grid).getByRole('button', { name: /^Mathematics, .*: 2 homework$/ })
    expect(within(grid).getAllByRole('button')).toHaveLength(2)

    await user.click(maths)
    expect(screen.getByText('Maths one')).toBeInTheDocument()
    expect(screen.getByText('Maths two')).toBeInTheDocument()
    expect(screen.queryByText('Essay')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Previous week' }))
    expect(within(screen.getByRole('table')).getByRole('button', { name: /^English, .*: 1 homework$/ })).toBeInTheDocument()
  })

  it('marks homework already sent to families', async () => {
    api.fetchHomeworkLists.mockResolvedValue({ ...EMPTY, mine: [homework({ mine: true, sentNowAt: '2026-11-06T10:00:00Z' })] })
    renderAt('/homework')
    expect(await screen.findByText(/Sent to families now/)).toBeInTheDocument()
  })
})

describe('The teacher dashboard card', () => {
  it("shows this week's count, a Post homework button, and the class teacher's subjects set today", async () => {
    const summary: HomeworkSummary = {
      postedThisWeek: 3,
      weekStart: thisWeek(0),
      classToday: [{
        sectionName: 'Grade 5 - A',
        subjects: [{ subjectName: 'Mathematics', set: true }, { subjectName: 'English', set: false }],
      }],
    }
    api.fetchHomeworkSummary.mockResolvedValue(summary)
    renderAt('/', <HomeworkDashboardCard />)

    expect(await screen.findByText('3 posted by you this week.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Post homework' })).toHaveAttribute('href', '/homework?post=1')
    expect(screen.getByText(/1 of 2 subjects set/)).toBeInTheDocument()
    expect(screen.getByText(': set')).toBeInTheDocument()
    expect(screen.getByText(': not set yet')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'See the week' })).toHaveAttribute('href', '/homework?view=week')
  })

  it('a teacher who is not a class teacher sees only the count and the button', async () => {
    api.fetchHomeworkSummary.mockResolvedValue({ postedThisWeek: 0, weekStart: thisWeek(0), classToday: [] })
    renderAt('/', <HomeworkDashboardCard />)

    expect(await screen.findByText('None posted this week yet.')).toBeInTheDocument()
    expect(screen.queryByText(/subjects set/)).not.toBeInTheDocument()
  })
})
