import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as api from '@/api/endpoints/hiring'
import { ApplyLinkDialog } from './ApplyLinkDialog'
import { ApplyPage } from './ApplyPage'

vi.mock('@/api/endpoints/hiring', async (original) => ({
  ...(await original<typeof import('@/api/endpoints/hiring')>()),
  fetchApplyPage: vi.fn(), sendApplication: vi.fn(), fetchApplyLink: vi.fn(), saveApplyLink: vi.fn(), renewApplyLink: vi.fn(),
}))
const confirmed = vi.fn(() => Promise.resolve(true))
vi.mock('@/components/ui/ConfirmProvider', () => ({ useConfirm: () => confirmed }))

const CODE = 'a'.repeat(43)
const page: api.ApplyPage = {
  schoolName: 'Greenfield School', hasLogo: false, openPosts: ['Mathematics teacher', 'Clerk'],
  notice: {
    version: 'HIRING-NOTICE-2026-12-2', title: 'How Greenfield School uses your details',
    points: ['What we collect: your name.', 'You may also complain to the Data Protection Board of India.'],
    agreement: 'I am 18 or older, I have read this notice, and I agree.',
  },
}

function show(ui: React.ReactNode, path = `/apply/${CODE}`) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/apply/:code" element={ui} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchApplyPage).mockResolvedValue(page)
  vi.mocked(api.sendApplication).mockResolvedValue({ message: 'Thank you. Your application has been sent; the school will contact you.' })
})

describe('ApplyPage (public)', () => {
  it('shows the school, its open posts and its notice; sends only after the agreement', async () => {
    const user = userEvent.setup()
    show(<ApplyPage />)
    expect(await screen.findByText('Greenfield School')).toBeInTheDocument()
    expect(screen.getByText(/Data Protection Board of India/)).toBeInTheDocument()
    const send = screen.getByRole('button', { name: 'Send application' })
    await user.selectOptions(screen.getByLabelText('Post you are applying for'), 'Clerk')
    await user.type(screen.getByLabelText('First name'), 'Asha')
    await user.type(screen.getByLabelText('Last name'), 'Rao')
    await user.type(screen.getByLabelText('Phone'), '+919845000111')
    await user.selectOptions(screen.getByLabelText('Type of job'), 'NON_TEACHING')
    expect(send).toBeDisabled()
    await user.click(screen.getByLabelText(/I am 18 or older/))
    await user.click(screen.getByLabelText(/future openings/))
    await user.upload(screen.getByLabelText('Resume (if any)'), new File(['%PDF-1.4'], 'Asha CV.pdf', { type: 'application/pdf' }))
    await user.click(send)
    await waitFor(() => expect(api.sendApplication).toHaveBeenCalledWith(CODE, expect.objectContaining({
      firstName: 'Asha', lastName: 'Rao', phone: '+919845000111', post: 'Clerk', staffType: 'NON_TEACHING',
      agreed: true, keepOnFile: true, website: '',
    })))
    expect(await screen.findByRole('heading', { name: 'Application sent' })).toBeInTheDocument()
    expect(screen.getByText(/the school will contact you/)).toBeInTheDocument()
  })

  it('says the link is not open when the school closed it or made a new one', async () => {
    vi.mocked(api.fetchApplyPage).mockRejectedValue(new ApiError(404, 'NOT_FOUND' as never, 'not open', []))
    show(<ApplyPage />)
    expect(await screen.findByRole('heading', { name: 'This application link is not open' })).toBeInTheDocument()
  })

  it('hides the spam trap from people', async () => {
    show(<ApplyPage />)
    await screen.findByText('Greenfield School')
    expect(screen.getByLabelText('Website', { selector: 'input' })).toHaveAttribute('tabindex', '-1')
    expect(screen.queryByRole('textbox', { name: 'Website' })).toBeNull()
  })
})

describe('ApplyLinkDialog', () => {
  it('says plainly when the saved link is closed, and offers no sharing until it is open', async () => {
    vi.mocked(api.fetchApplyLink).mockResolvedValue({ enabled: false, link: `http://localhost:5173/apply/${CODE}`, openPosts: [], version: 0 })
    show(<ApplyLinkDialog onClose={() => {}} />)
    const dialog = await screen.findByRole('dialog')
    expect(await within(dialog).findByText(/The link is closed, so candidates see "not open"/)).toBeInTheDocument()
    expect(within(dialog).queryByRole('button', { name: /Copy link/ })).toBeNull()
    expect(within(dialog).queryByRole('link', { name: /Share on WhatsApp/ })).toBeNull()
  })

  it('opens the link with its posts, then offers copy, WhatsApp, the poster and a new link', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchApplyLink).mockResolvedValue({ enabled: false, openPosts: [], version: -1 })
    vi.mocked(api.saveApplyLink).mockResolvedValue({
      enabled: true, link: `http://localhost:5173/apply/${CODE}`, openPosts: ['Mathematics teacher', 'Clerk'], version: 0,
    })
    vi.mocked(api.renewApplyLink).mockResolvedValue({
      enabled: true, link: `http://localhost:5173/apply/${'b'.repeat(43)}`, openPosts: ['Mathematics teacher', 'Clerk'], version: 1,
    })
    show(<ApplyLinkDialog onClose={() => {}} />)
    const dialog = await screen.findByRole('dialog')
    await user.click(await within(dialog).findByLabelText('Open for applications'))
    expect(within(dialog).getByRole('button', { name: 'Save' })).toBeDisabled()
    await user.type(within(dialog).getByLabelText('Posts open now, one a line'), 'Mathematics teacher{enter}Clerk')
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(api.saveApplyLink).toHaveBeenCalledWith({
      enabled: true, openPosts: ['Mathematics teacher', 'Clerk'], version: undefined,
    }))
    expect(await within(dialog).findByText(`http://localhost:5173/apply/${CODE}`)).toBeInTheDocument()
    expect(within(dialog).getByRole('link', { name: /Share on WhatsApp/ }).getAttribute('href')).toContain(encodeURIComponent(CODE))
    expect(within(dialog).getByRole('link', { name: /Poster with QR/ })).toHaveAttribute('href', '/hiring/apply-poster')
    await user.click(within(dialog).getByRole('button', { name: 'Make a new link' }))
    expect(confirmed).toHaveBeenCalled()
    await waitFor(() => expect(api.renewApplyLink).toHaveBeenCalledWith(0))
    expect(await within(dialog).findByText(`http://localhost:5173/apply/${'b'.repeat(43)}`)).toBeInTheDocument()
  })
})
