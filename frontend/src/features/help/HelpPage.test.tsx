import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as aiApi from '@/api/endpoints/ai'
import * as helpApi from '@/api/endpoints/help'
import type { AiStatus, GuideEntry } from '@/api/types'
import { HelpPage } from './HelpPage'
import { matchGuide } from './matchGuide'

vi.mock('@/api/endpoints/ai', () => ({ fetchAiStatus: vi.fn(), askHelp: vi.fn() }))
vi.mock('@/api/endpoints/help', () => ({ fetchGuide: vi.fn() }))

const ai = vi.mocked(aiApi)
const help = vi.mocked(helpApi)

const GUIDE: GuideEntry[] = [
  { id: 'id-cards', title: 'Print ID cards', area: 'Students › Students', text: 'Press ID cards, preview them, then download the PDF.', keywords: ['badge'] },
  { id: 'enter-marks', title: 'Enter marks', area: 'Academics › Enter marks', text: 'Choose the exam, the section and the paper.', keywords: ['scores'] },
]
const ON: AiStatus = { enabled: true, inPlan: true, usedThisMonth: 0, monthlyLimit: 300, provider: 'simulated', providerLabel: 'Simulated', external: false }

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><MemoryRouter><HelpPage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  help.fetchGuide.mockResolvedValue(GUIDE)
  ai.fetchAiStatus.mockResolvedValue({ ...ON, enabled: false })
})

describe('Help', () => {
  it('lists the guide and searches it without the AI', async () => {
    const user = userEvent.setup()
    renderPage()
    expect(await screen.findByText('Print ID cards')).toBeInTheDocument()
    expect(screen.queryByLabelText('Ask a question')).not.toBeInTheDocument()

    await user.type(screen.getByLabelText('Search the guide'), 'scores')
    expect(screen.queryByText('Print ID cards')).not.toBeInTheDocument()
    expect(screen.getByText('Choose the exam, the section and the paper.')).toBeInTheDocument()
  })

  it('asks the AI when it is on, and shows where the answer came from', async () => {
    const user = userEvent.setup()
    ai.fetchAiStatus.mockResolvedValue(ON)
    ai.askHelp.mockResolvedValue({ found: true, answer: '1. Press ID cards.\n2. Download the PDF.', sources: [{ id: 'id-cards', title: 'Print ID cards', area: 'Students › Students' }] })
    renderPage()

    await user.type(await screen.findByLabelText('Ask a question'), 'How do I print ID cards?')
    await user.click(screen.getByRole('button', { name: 'Ask' }))
    expect(ai.askHelp).toHaveBeenCalledWith('How do I print ID cards?')
    expect(await screen.findByRole('status')).toHaveTextContent('Press ID cards.')
    expect(screen.getByRole('link', { name: 'Print ID cards' })).toBeInTheDocument()
  })

  it('says so when the guide does not cover the question', async () => {
    const user = userEvent.setup()
    ai.fetchAiStatus.mockResolvedValue(ON)
    ai.askHelp.mockResolvedValue({ found: false, answer: null, sources: [] })
    renderPage()

    await user.type(await screen.findByLabelText('Ask a question'), 'weather tomorrow')
    await user.click(screen.getByRole('button', { name: 'Ask' }))
    expect(await screen.findByRole('status')).toHaveTextContent('That is not in the guide yet.')
  })
})

describe('matchGuide', () => {
  it('keeps the entries holding every word, all of them when the search is empty', () => {
    expect(matchGuide(GUIDE, '')).toHaveLength(2)
    expect(matchGuide(GUIDE, 'print badge').map((e) => e.id)).toEqual(['id-cards'])
    expect(matchGuide(GUIDE, 'print marks')).toHaveLength(0)
  })
})
