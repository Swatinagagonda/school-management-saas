import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as aiApi from '@/api/endpoints/ai'
import type { AiStatus } from '@/api/types'
import { AiNoticeButton } from './AiNoticeDialog'

vi.mock('@/api/endpoints/ai', () => ({
  fetchAiStatus: vi.fn(),
  draftNotice: vi.fn(),
}))

const api = vi.mocked(aiApi)

const ON: AiStatus = {
  enabled: true, inPlan: true, usedThisMonth: 10, monthlyLimit: 300, provider: 'simulated', providerLabel: 'Simulated', external: false,
}

/** The notice form's two boxes, as the notices page has them. */
function Form({ initialContent = '' }: { initialContent?: string }) {
  const [title, setTitle] = useState('')
  const [content, setContent] = useState(initialContent)
  return (
    <>
      <AiNoticeButton title={title} content={content}
        onUse={(d) => { if (d.title) setTitle(d.title); setContent(d.content) }} />
      <p data-testid="title">{title}</p>
      <p data-testid="content">{content}</p>
    </>
  )
}

function renderForm(initialContent?: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><Form initialContent={initialContent} /></QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  api.fetchAiStatus.mockResolvedValue(ON)
})

describe('AI notice writer', () => {
  it('is not offered when the school has the AI switched off', async () => {
    api.fetchAiStatus.mockResolvedValue({ ...ON, enabled: false })
    renderForm()
    await waitFor(() => expect(api.fetchAiStatus).toHaveBeenCalled())
    expect(screen.queryByRole('button', { name: 'AI draft' })).not.toBeInTheDocument()
  })

  it('writes a draft in Kannada, shows it first, and fills the form only on Use this', async () => {
    const user = userEvent.setup()
    api.draftNotice.mockResolvedValue({ title: 'ಶುಕ್ರವಾರ ಶಾಲೆಗೆ ರಜೆ', content: 'ಆತ್ಮೀಯ ಪೋಷಕರೇ' })
    renderForm()

    await user.click(await screen.findByRole('button', { name: 'AI draft' }))
    expect(screen.getByText('290 AI requests left this month.')).toBeInTheDocument()
    await user.type(screen.getByLabelText('What is the notice about?'), 'School closed on Friday')
    await user.selectOptions(screen.getByLabelText('Language'), 'KANNADA')
    await user.click(screen.getByRole('button', { name: 'Write draft' }))

    expect(api.draftNotice).toHaveBeenCalledWith({ mode: 'WRITE', language: 'KANNADA', idea: 'School closed on Friday' })
    expect(await screen.findByText('ಆತ್ಮೀಯ ಪೋಷಕರೇ')).toBeInTheDocument()
    expect(screen.getByTestId('content')).toHaveTextContent('')

    await user.click(screen.getByRole('button', { name: 'Use this' }))
    expect(screen.getByTestId('title')).toHaveTextContent('ಶುಕ್ರವಾರ ಶಾಲೆಗೆ ರಜೆ')
    expect(screen.getByTestId('content')).toHaveTextContent('ಆತ್ಮೀಯ ಪೋಷಕರೇ')
  })

  it('translates what is in the form; translation is offered only once there is text', async () => {
    const user = userEvent.setup()
    api.draftNotice.mockResolvedValue({ title: 'विद्यालय बंद', content: 'प्रिय अभिभावकगण' })
    renderForm('School closed on Friday.')

    await user.click(await screen.findByRole('button', { name: 'AI draft' }))
    await user.click(screen.getByRole('radio', { name: 'Translate what I wrote' }))
    await user.selectOptions(screen.getByLabelText('Language'), 'HINDI')
    await user.click(screen.getByRole('button', { name: 'Translate' }))

    expect(api.draftNotice).toHaveBeenCalledWith({ mode: 'TRANSLATE', language: 'HINDI', title: '', content: 'School closed on Friday.' })
    expect(await screen.findByText('प्रिय अभिभावकगण')).toBeInTheDocument()
  })

  it('says why when the text was not sent', async () => {
    const user = userEvent.setup()
    api.draftNotice.mockRejectedValue(new ApiError(422, 'AI_BLOCKED',
      'Not sent to the AI: the text seems to have a phone number. Leave it out, and add it yourself after the AI has written the rest.'))
    renderForm()

    await user.click(await screen.findByRole('button', { name: 'AI draft' }))
    await user.type(screen.getByLabelText('What is the notice about?'), 'Call 9845012345')
    await user.click(screen.getByRole('button', { name: 'Write draft' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Not sent to the AI')
  })
})
