import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as exams from '@/api/endpoints/exams'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { ExamsPage } from './ExamsPage'

vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => ({ can: () => true }) }))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn().mockResolvedValue([]), fetchSubjects: vi.fn().mockResolvedValue([]) }))
vi.mock('@/api/endpoints/examPrints', () => ({ fetchExamPrintSettings: vi.fn().mockResolvedValue({}), updateExamPrintSettings: vi.fn() }))
vi.mock('@/api/endpoints/exams', () => ({
  addExamSchedule: vi.fn(), createExam: vi.fn(), deleteExam: vi.fn(), deleteExamSchedule: vi.fn(),
  fetchExamSchedules: vi.fn(), fetchExams: vi.fn(), publishExam: vi.fn(),
}))

async function openForm() {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>
        <ToastProvider>
          <ConfirmProvider>
            <ExamsPage />
          </ConfirmProvider>
        </ToastProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  )
  await userEvent.click((await screen.findAllByRole('button', { name: /New exam/ }))[0]!)
}

/** A date box takes a typed value as one change. */
const setDate = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(exams.fetchExams).mockResolvedValue([])
  vi.mocked(exams.createExam).mockResolvedValue({} as never)
})

describe('New exam', () => {
  it('hints at a name: "e.g. Unit Test 1, Half Yearly"', async () => {
    await openForm()
    expect(screen.getByLabelText('Name', { exact: true })).toHaveAttribute('placeholder', 'e.g. Unit Test 1, Half Yearly')
  })

  it('the end date follows the start date, and says so', async () => {
    await openForm()
    expect(screen.getByText('Follows the start date until you change it.')).toBeInTheDocument()
    setDate('Starts', '2026-12-07')
    expect(screen.getByLabelText('Ends')).toHaveValue('2026-12-07')
    setDate('Starts', '2026-12-09')
    expect(screen.getByLabelText('Ends')).toHaveValue('2026-12-09')
  })

  it('once changed, the end date stays put; it is never left before the start', async () => {
    await openForm()
    setDate('Starts', '2026-12-07')
    setDate('Ends', '2026-12-14')
    expect(screen.queryByText('Follows the start date until you change it.')).not.toBeInTheDocument()
    setDate('Starts', '2026-12-08')
    expect(screen.getByLabelText('Ends')).toHaveValue('2026-12-14')
    // A start after the chosen end takes the end with it.
    setDate('Starts', '2026-12-20')
    expect(screen.getByLabelText('Ends')).toHaveValue('2026-12-20')
  })

  it('creates the exam with the dates shown', async () => {
    await openForm()
    await userEvent.type(screen.getByLabelText('Name', { exact: true }), 'Half Yearly')
    setDate('Starts', '2026-12-07')
    await userEvent.click(screen.getByRole('button', { name: 'Create exam' }))
    expect(exams.createExam).toHaveBeenCalledWith({ name: 'Half Yearly', examType: 'MIDTERM', startDate: '2026-12-07', endDate: '2026-12-07' })
  })
})
