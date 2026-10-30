import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as authApi from '@/api/endpoints/auth'
import type { LoginResponse } from '@/api/types'
import { PhoneSignIn } from './PhoneSignIn'
import { PortalLoginPage } from './PortalLoginPage'

const auth = vi.hoisted(() => ({ acceptSession: vi.fn(), signIn: vi.fn() }))
vi.mock('./AuthProvider', () => ({ useAuth: () => ({ ...auth, user: null }) }))
vi.mock('@/api/endpoints/auth', () => ({
  sendPhoneCode: vi.fn(),
  verifyPhoneCode: vi.fn(),
  choosePhoneAccount: vi.fn(),
}))

const api = vi.mocked(authApi)
const session = { accessToken: 'a', refreshToken: 'r', user: { fullName: 'Lata Rao' } } as unknown as LoginResponse

function renderForm() {
  return render(
    <MemoryRouter initialEntries={['/portal/login']}>
      <Routes>
        <Route path="/portal/login" element={<PhoneSignIn />} />
        <Route path="/" element={<p>Signed in home</p>} />
      </Routes>
    </MemoryRouter>,
  )
}

async function toCode(user: ReturnType<typeof userEvent.setup>) {
  api.sendPhoneCode.mockResolvedValue({ message: 'If this number has a parent or student login, a code is on its way.', testCode: '482913' })
  renderForm()
  await user.type(screen.getByLabelText(/Mobile number/), '98450 11111')
  await user.click(screen.getByRole('button', { name: 'Send code' }))
  return screen.findByLabelText('6-digit code')
}

beforeEach(() => vi.clearAllMocks())

describe('Signing in with a phone number', () => {
  it('a number too short is caught before asking the server', async () => {
    const user = userEvent.setup()
    renderForm()
    await user.type(screen.getByLabelText(/Mobile number/), '98450')
    await user.click(screen.getByRole('button', { name: 'Send code' }))
    expect(screen.getByText('Enter your 10-digit mobile number')).toBeInTheDocument()
    expect(api.sendPhoneCode).not.toHaveBeenCalled()
  })

  it('sends the code, says where to, and in test mode shows it', async () => {
    const user = userEvent.setup()
    await toCode(user)
    expect(api.sendPhoneCode).toHaveBeenCalledWith('98450 11111')
    expect(screen.getByText('+91 98450 11111')).toBeInTheDocument()
    expect(screen.getByText('Test mode: no SMS is sent yet')).toBeInTheDocument()
    expect(screen.getByText('482913')).toBeInTheDocument()
  }, 20_000)

  it('the right code signs in and goes on', async () => {
    const user = userEvent.setup()
    api.verifyPhoneCode.mockResolvedValue({ signedIn: session })
    await user.type(await toCode(user), '482913')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(api.verifyPhoneCode).toHaveBeenCalledWith('98450 11111', '482913')
    expect(auth.acceptSession).toHaveBeenCalledWith(session)
    expect(await screen.findByText('Signed in home')).toBeInTheDocument()
  }, 20_000)

  it("a wrong code shows the server's words and keeps the form", async () => {
    const user = userEvent.setup()
    api.verifyPhoneCode.mockRejectedValue(new ApiError(401, 'INVALID_CREDENTIALS', 'That code is wrong or has expired. Ask for a new one.'))
    await user.type(await toCode(user), '000000')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('That code is wrong or has expired. Ask for a new one.')
    expect(screen.getByLabelText('6-digit code')).toBeInTheDocument()
    expect(auth.acceptSession).not.toHaveBeenCalled()
  }, 20_000)

  it('only digits go into the code, six at most', async () => {
    const user = userEvent.setup()
    const code = await toCode(user)
    await user.type(code, '48a29-1395')
    expect(code).toHaveValue('482913')
  }, 20_000)

  it('a number with two logins: choose which, then signed in to that one', async () => {
    const user = userEvent.setup()
    api.verifyPhoneCode.mockResolvedValue({
      choiceToken: 'tok',
      choices: [
        { id: 'u1', schoolName: 'Greenfield Public School', name: 'Lata Rao', kind: 'Parent' },
        { id: 'u2', schoolName: 'Sunrise School', name: 'Lata Rao', kind: 'Parent' },
      ],
    })
    api.choosePhoneAccount.mockResolvedValue(session)
    await user.type(await toCode(user), '482913')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    const list = await screen.findByRole('list', { name: 'Logins for this number' })
    expect(within(list).getAllByRole('button')).toHaveLength(2)
    await user.click(within(list).getByRole('button', { name: /Sunrise School/ }))
    expect(api.choosePhoneAccount).toHaveBeenCalledWith('tok', 'u2')
    expect(auth.acceptSession).toHaveBeenCalledWith(session)
  }, 20_000)

  it('the family page opens on Phone number; opened by Switch account with an email, on Email and password', async () => {
    const user = userEvent.setup()
    const { unmount } = render(<MemoryRouter initialEntries={['/portal/login?as=parent']}><PortalLoginPage /></MemoryRouter>)
    expect(screen.getByRole('tab', { name: 'Phone number' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByLabelText(/Mobile number/)).toBeInTheDocument()
    await user.click(screen.getByRole('tab', { name: 'Email and password' }))
    expect(screen.getByLabelText('Email')).toBeInTheDocument()
    unmount()

    render(<MemoryRouter initialEntries={['/portal/login?as=parent&email=lata%40home.test']}><PortalLoginPage /></MemoryRouter>)
    expect(screen.getByRole('tab', { name: 'Email and password' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByLabelText('Email')).toHaveValue('lata@home.test')
  }, 20_000)
})
