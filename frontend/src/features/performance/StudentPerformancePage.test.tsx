import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/performance'
import { PerformanceDashboardCard, StudentPerformancePage } from './StudentPerformancePage'

vi.mock('@/api/endpoints/performance', () => ({ fetchSchoolPerformance: vi.fn(), fetchMySections: vi.fn(), fetchMySubjects: vi.fn() }))
const perms = new Set<string>()
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: (p: string) => perms.has(p) }) }))

const view: api.SchoolView = {
  yearName: '2026-2027', from: '2026-04-01', to: '2026-12-16', minimum: '75.00',
  sections: [
    { sectionId: 'a', className: 'Grade 5', sectionName: 'A', students: 4, attendance: '70.83', belowMinimum: 1,
      exams: [{ examId: 'e1', examName: 'Half-Yearly', average: '70.00', subjects: [
        { subjectId: 'm', subjectName: 'Mathematics', average: '70.00', marked: 4, absent: 0 },
        { subjectId: 's', subjectName: 'Science', average: '80.00', marked: 3, absent: 1 },
      ] }] },
    { sectionId: 'b', className: 'Grade 5', sectionName: 'B', students: 1, attendance: null, belowMinimum: 0, exams: [] },
  ],
}

function show(node: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><MemoryRouter>{node}</MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.clearAllMocks()
  perms.clear()
  vi.mocked(api.fetchSchoolPerformance).mockResolvedValue(view)
})

/* Owner, 2026-12-16, step P2: the whole school by class; facts only, no ranking. */
describe('Student performance', () => {
  it('the principal: each class in its usual order, with attendance, below the minimum and published exam averages', async () => {
    perms.add('performance:read')
    perms.add('dashboard:principal')
    show(<StudentPerformancePage />)
    const a = (await screen.findByText('Grade 5 – A')).closest('tr')!
    expect(within(a).getByText('70.83%')).toBeInTheDocument()
    expect(within(a).getByText('1')).toBeInTheDocument()
    expect(within(a).getByText('70.00%')).toBeInTheDocument()
    const b = screen.getByText('Grade 5 – B').closest('tr')!
    expect(within(b).getByText('Not marked yet')).toBeInTheDocument()
    expect(within(b).getByText('None published yet')).toBeInTheDocument()
    expect(screen.getByText(/Only published exams are counted/)).toBeInTheDocument()
    expect(screen.queryByRole('columnheader', { name: /rank/i })).toBeNull()
  })

  it('a class opens to each subject of each published exam: the class average, how many marked, absent left out', async () => {
    const user = userEvent.setup()
    perms.add('performance:read')
    perms.add('dashboard:principal')
    show(<StudentPerformancePage />)
    await user.click(await screen.findByRole('button', { name: 'Subjects for Grade 5 – A' }))
    const subjects = screen.getByRole('region', { name: 'Subject averages for Grade 5 – A' })
    expect(within(subjects).getByText('Half-Yearly: overall 70.00%')).toBeInTheDocument()
    expect(within(subjects).getByText('80.00%')).toBeInTheDocument()
    expect(within(subjects).getByText('3 marked · 1 absent, left out')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Subjects for Grade 5 – B' })).toBeNull()
  })

  it('a teacher gets their own class and subjects, never the whole school; a teacher with neither is told so', async () => {
    perms.add('performance:read')
    perms.add('dashboard:teacher')
    vi.mocked(api.fetchMySections).mockResolvedValue([{ sectionId: 'a', className: 'Grade 5', sectionName: 'A' }])
    vi.mocked(api.fetchMySubjects).mockResolvedValue([
      { sectionId: 'b', className: 'Grade 6', sectionName: 'B', subjectId: 'm', subjectName: 'Mathematics' }])
    const first = show(<StudentPerformancePage />)
    expect(await screen.findByRole('link', { name: 'Grade 5 – A' })).toHaveAttribute('href', '/performance/sections/a')
    expect(screen.getByRole('link', { name: 'Mathematics, Grade 6 – B' })).toHaveAttribute('href', '/performance/sections/b/subjects/m')
    expect(api.fetchSchoolPerformance).not.toHaveBeenCalled()
    first.unmount()
    vi.mocked(api.fetchMySections).mockResolvedValue([])
    vi.mocked(api.fetchMySubjects).mockResolvedValue([])
    show(<StudentPerformancePage />)
    expect(await screen.findByText('Nothing to show yet')).toBeInTheDocument()
  })

  it('the dashboard card: how many classes and students below the minimum, and a link to the page', async () => {
    show(<PerformanceDashboardCard />)
    expect(await screen.findByText('2 classes · 1 student below 75% attendance')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open' })).toHaveAttribute('href', '/performance')
  })
})
