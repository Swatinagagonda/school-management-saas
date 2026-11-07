import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as helpApi from '@/api/endpoints/help'
import type { GuideEntry } from '@/api/types'
import { HelpPage } from './HelpPage'
import { matchGuide } from './matchGuide'

vi.mock('@/api/endpoints/help', () => ({ fetchGuide: vi.fn() }))

const help = vi.mocked(helpApi)

const GUIDE: GuideEntry[] = [
  { id: 'id-cards', title: 'Print ID cards', area: 'Students › Students', text: 'Press ID cards, preview them, then download the PDF.', keywords: ['badge'] },
  { id: 'enter-marks', title: 'Enter marks', area: 'Academics › Enter marks', text: 'Choose the exam, the section and the paper.', keywords: ['scores'] },
]

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><MemoryRouter><HelpPage /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  help.fetchGuide.mockResolvedValue(GUIDE)
})

describe('Help', () => {
  it('lists the guide and searches it as you type; there is no question box', async () => {
    const user = userEvent.setup()
    renderPage()
    expect(await screen.findByText('Print ID cards')).toBeInTheDocument()
    expect(screen.queryByLabelText('Ask a question')).not.toBeInTheDocument()

    await user.type(screen.getByLabelText('Search the guide'), 'scores')
    expect(screen.queryByText('Print ID cards')).not.toBeInTheDocument()
    expect(screen.getByText('Choose the exam, the section and the paper.')).toBeInTheDocument()
  })

  it('opens an entry to show its steps', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: /Print ID cards/ }))
    expect(screen.getByText('Press ID cards, preview them, then download the PDF.')).toBeInTheDocument()
  })

  it('says so when nothing matches', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByLabelText('Search the guide'), 'weather')
    expect(screen.getByText('Nothing in the guide for that')).toBeInTheDocument()
  })
})

describe('matchGuide', () => {
  it('keeps the entries holding every word, all of them when the search is empty', () => {
    expect(matchGuide(GUIDE, '')).toHaveLength(2)
    expect(matchGuide(GUIDE, 'print badge').map((e) => e.id)).toEqual(['id-cards'])
    expect(matchGuide(GUIDE, 'print marks')).toHaveLength(0)
  })
})
