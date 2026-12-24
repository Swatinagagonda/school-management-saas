import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '@/api/endpoints/performance'
import { LeaderboardCard } from './LeaderboardCard'

vi.mock('@/api/endpoints/performance', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/performance')>()),
  fetchLeaderboard: vi.fn(),
}))

const fiveA: api.ClassBoard = {
  sectionId: 's1', className: 'Grade 5', sectionName: 'A', examId: 'e1', examName: 'Final', notPlaced: 1,
  top: [
    { rank: 1, studentId: 'a', name: 'Asha Rao', percentage: '90.00' },
    { rank: 2, studentId: 'b', name: 'Bala K', percentage: '80.00' },
    { rank: 2, studentId: 'c', name: 'Chitra M', percentage: '80.00' },
  ],
}
const fiveB: api.ClassBoard = {
  sectionId: 's2', className: 'Grade 5', sectionName: 'B', examId: 'e1', examName: 'Final', notPlaced: 0,
  top: [{ rank: 1, studentId: 'f', name: 'Farah S', percentage: '70.00' }],
}

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><LeaderboardCard /></QueryClientProvider>)
}

beforeEach(() => vi.clearAllMocks())

describe('LeaderboardCard', () => {
  it('shows a class top list with shared ranks and the Absent note; the principal can switch class', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchLeaderboard).mockResolvedValue([fiveA, fiveB])
    show()
    const list = await screen.findByRole('list', { name: 'Leaderboard, Grade 5 A, Final' })
    expect(within(list).getAllByLabelText('Rank 2')).toHaveLength(2)
    expect(within(list).getByText('Asha Rao')).toBeInTheDocument()
    expect(screen.getByText(/1 student has no position yet: a paper is marked\s+Absent \(never counted as zero\)/)).toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Class'), 's2')
    expect(await screen.findByRole('list', { name: 'Leaderboard, Grade 5 B, Final' })).toBeInTheDocument()
    expect(screen.getByText('Farah S')).toBeInTheDocument()
  })

  it('a class teacher with one class gets no class picker', async () => {
    vi.mocked(api.fetchLeaderboard).mockResolvedValue([fiveB])
    show()
    expect(await screen.findByText('Farah S')).toBeInTheDocument()
    expect(screen.queryByLabelText('Class')).toBeNull()
  })

  it('shows nothing to a teacher with no class', async () => {
    vi.mocked(api.fetchLeaderboard).mockResolvedValue([])
    const { container } = show()
    await vi.waitFor(() => expect(api.fetchLeaderboard).toHaveBeenCalled())
    expect(container).toBeEmptyDOMElement()
  })

  it('says so when a class has no published exam yet', async () => {
    vi.mocked(api.fetchLeaderboard).mockResolvedValue([{ ...fiveB, examId: null, examName: null, top: [] }])
    show()
    expect(await screen.findByText('Grade 5 B has no published exam this year yet.')).toBeInTheDocument()
  })
})
