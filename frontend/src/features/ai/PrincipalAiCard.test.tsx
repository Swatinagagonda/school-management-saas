import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as aiApi from '@/api/endpoints/ai'
import type { AiStatus } from '@/api/types'
import { PrincipalAiCard } from './PrincipalAiCard'

vi.mock('@/api/endpoints/ai', () => ({
  fetchAiStatus: vi.fn(),
  fetchPrincipalSummary: vi.fn(),
  fetchPrincipalQuestions: vi.fn(),
  askPrincipalQuestion: vi.fn(),
}))

const ai = vi.mocked(aiApi)
const ON: AiStatus = { inPlan: true, staffOn: true, studentHelperOn: false, simulated: false, remaining: 100 }

function renderCard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><PrincipalAiCard /></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  ai.fetchPrincipalQuestions.mockResolvedValue([
    { id: 'NOT_MARKED', text: 'Which sections have not marked attendance yet?' },
    { id: 'FEES_OWED', text: 'How much fee is still owed?' },
  ])
})

describe('The principal AI card', () => {
  it('shows nothing while the school has AI off', async () => {
    ai.fetchAiStatus.mockResolvedValue({ ...ON, staffOn: false })
    const { container } = renderCard()
    await vi.waitFor(() => expect(ai.fetchAiStatus).toHaveBeenCalled())
    expect(container).toBeEmptyDOMElement()
  })

  it('asks only fixed questions, and shows the server numbers under the words', async () => {
    ai.fetchAiStatus.mockResolvedValue(ON)
    ai.askPrincipalQuestion.mockResolvedValue({
      question: 'Which sections have not marked attendance yet?',
      text: 'Two sections have not marked attendance yet: Class 5 - A and Class 5 - B.',
      facts: [{ label: 'Sections with no attendance marked yet', value: '2' }],
    })
    const user = userEvent.setup()
    renderCard()

    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
    await user.click(await screen.findByRole('button', { name: 'Which sections have not marked attendance yet?' }))

    expect(ai.askPrincipalQuestion).toHaveBeenCalledWith('NOT_MARKED')
    expect(await screen.findByText(/Two sections have not marked/)).toBeInTheDocument()
    expect(screen.getByText('AI can make mistakes. The numbers below come straight from the school records.')).toBeInTheDocument()
    expect(screen.getByText('Sections with no attendance marked yet')).toBeInTheDocument()
    expect(screen.getByText('2')).toBeInTheDocument()
  })

  it('writes the daily summary on request', async () => {
    ai.fetchAiStatus.mockResolvedValue(ON)
    ai.fetchPrincipalSummary.mockResolvedValue({ question: "Give me today's summary of the school.", text: 'A calm day.', facts: [] })
    const user = userEvent.setup()
    renderCard()

    await user.click(await screen.findByRole('button', { name: "Today's summary" }))
    expect(await screen.findByText('A calm day.')).toBeInTheDocument()
  })
})
