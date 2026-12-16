import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as api from '@/api/endpoints/hiring'
import { QuestionBankPage } from './QuestionBankPage'

vi.mock('@/api/endpoints/hiring', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/hiring')>()),
  fetchQuestionPosts: vi.fn(), fetchQuestions: vi.fn(), addQuestion: vi.fn(), updateQuestion: vi.fn(), deleteQuestion: vi.fn(),
}))
const confirmed = vi.fn(() => Promise.resolve(true))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => confirmed }))

const question = (over: Partial<api.Question> = {}): api.Question => ({
  id: 'q1', post: 'Clerk', question: 'What is a ledger?', marks: '5.00', answerKey: 'A book of accounts', version: 0, ...over,
})

function show() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter><QuestionBankPage /></MemoryRouter>
    </QueryClientProvider>,
  )
}

/** Once the posts have loaded. */
async function pick(user: ReturnType<typeof userEvent.setup>, post: string) {
  await screen.findByRole('option', { name: new RegExp(`^${post} \\(`) })
  await user.selectOptions(screen.getByLabelText('Post'), post)
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchQuestionPosts).mockResolvedValue([{ post: 'Clerk', questions: 1 }, { post: 'Librarian', questions: 0 }])
  vi.mocked(api.fetchQuestions).mockResolvedValue([question(), question({ id: 'q2', question: 'Type a letter.', marks: '2.50', answerKey: null })])
})

describe('QuestionBankPage', () => {
  it('lists a post\'s questions with marks, the total and the answer keys', async () => {
    const user = userEvent.setup()
    show()
    expect(await screen.findByText('No post chosen')).toBeInTheDocument()
    await pick(user, 'Clerk')
    expect(await screen.findByText('What is a ledger?')).toBeInTheDocument()
    expect(screen.getByText('A book of accounts')).toBeInTheDocument()
    expect(screen.getByText(/2 questions, 7.5 marks in all/)).toBeInTheDocument()
    expect(api.fetchQuestions).toHaveBeenCalledWith('Clerk')
  })

  it('adds a question for a new post, with marks checked before saving', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchQuestions).mockResolvedValue([])
    vi.mocked(api.addQuestion).mockResolvedValue(question({ post: 'Mathematics teacher' }))
    show()
    await user.selectOptions(await screen.findByLabelText('Post'), 'Another post…')
    await user.type(screen.getByLabelText('Name of the post'), 'Mathematics teacher')
    expect(await screen.findByText('No questions for Mathematics teacher yet')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Add question' }))
    const dialog = screen.getByRole('dialog')
    await user.type(within(dialog).getByLabelText('Question'), 'What is 7 x 8?')
    await user.type(within(dialog).getByLabelText('Marks'), '0')
    expect(within(dialog).getByText(/Marks must be more than 0/)).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Add question' })).toBeDisabled()
    await user.clear(within(dialog).getByLabelText('Marks'))
    await user.type(within(dialog).getByLabelText('Marks'), '2')
    await user.type(within(dialog).getByLabelText('Answer key (optional)'), '56')
    await user.click(within(dialog).getByRole('button', { name: 'Add question' }))
    await waitFor(() => expect(api.addQuestion).toHaveBeenCalledWith({
      post: 'Mathematics teacher', question: 'What is 7 x 8?', marks: 2, answerKey: '56',
    }))
  })

  it('changes a question with the version seen, and says so when someone else changed it first', async () => {
    const user = userEvent.setup()
    vi.mocked(api.updateQuestion).mockRejectedValue(new ApiError(409, 'CONCURRENT_MODIFICATION' as never, 'changed', []))
    show()
    await pick(user, 'Clerk')
    await user.click(await screen.findByRole('button', { name: 'Change question 1' }))
    const dialog = screen.getByRole('dialog')
    expect(within(dialog).getByLabelText('Marks')).toHaveValue('5')
    await user.clear(within(dialog).getByLabelText('Marks'))
    await user.type(within(dialog).getByLabelText('Marks'), '4')
    await user.click(within(dialog).getByRole('button', { name: 'Save changes' }))
    await waitFor(() => expect(api.updateQuestion).toHaveBeenCalledWith('q1', {
      post: 'Clerk', question: 'What is a ledger?', marks: 4, answerKey: 'A book of accounts', version: 0,
    }))
    expect(await within(dialog).findByText('Someone else changed this question. Reload to see their changes.')).toBeInTheDocument()
  })

  it('removes a question after asking, with the version seen', async () => {
    const user = userEvent.setup()
    vi.mocked(api.deleteQuestion).mockResolvedValue()
    show()
    await pick(user, 'Clerk')
    await user.click(await screen.findByRole('button', { name: 'Remove question 2' }))
    expect(confirmed).toHaveBeenCalled()
    await waitFor(() => expect(api.deleteQuestion).toHaveBeenCalledWith('q2', 0))
  })
})
