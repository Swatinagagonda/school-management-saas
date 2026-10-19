import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as demoApi from '@/api/endpoints/demo'
import { LandingPage } from './LandingPage'
import { PORTALS } from './portals'

vi.mock('@/api/endpoints/demo', () => ({ bookDemo: vi.fn() }))

const api = vi.mocked(demoApi)

function renderLanding() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
  const router = createMemoryRouter(
    [
      { path: '/', element: <LandingPage /> },
      { path: '/login', element: <p>Staff door</p> },
      { path: '/portal/login', element: <p>Family door</p> },
      { path: '/register', element: <p>Register</p> },
    ],
    { initialEntries: ['/'] },
  )
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

beforeEach(() => vi.clearAllMocks())

describe('Landing page', () => {
  it('leads with what the product does, for the school it is built for', () => {
    renderLanding()
    expect(
      screen.getByRole('heading', { level: 1, name: 'Run your whole school from one place' }),
    ).toBeInTheDocument()
    expect(screen.getByText('Built for Indian schools')).toBeInTheDocument()
  })

  it('offers four portals, each carrying its own key to the right door', () => {
    renderLanding()
    const cards = screen.getAllByRole('listitem').filter((li) => within(li).queryByRole('link', { name: /Sign in/ }))
    expect(cards).toHaveLength(4)

    // The table in portals.ts is the single source for both the card and the
    // page it opens, so the test walks it rather than repeating it.
    for (const portal of PORTALS) {
      const heading = screen.getByRole('heading', { level: 3, name: portal.title })
      const card = heading.closest('li') as HTMLElement
      expect(within(card).getByRole('link', { name: /Sign in/ }))
        .toHaveAttribute('href', `${portal.door}?as=${portal.key}`)
    }
  })

  it('sends Principal and Staff to the staff door, Parent and Student to the family one', () => {
    renderLanding()
    const href = (title: string) => {
      const card = screen.getByRole('heading', { level: 3, name: title }).closest('li') as HTMLElement
      return within(card).getByRole('link', { name: /Sign in/ }).getAttribute('href')
    }
    expect(href('Principal')).toBe('/login?as=principal')
    expect(href('Staff')).toBe('/login?as=staff')
    expect(href('Parent')).toBe('/portal/login?as=parent')
    expect(href('Student')).toBe('/portal/login?as=student')
  })

  it('names the four things a school is buying', () => {
    renderLanding()
    for (const feature of ['Attendance', 'Fees & receipts', 'Results', 'Parent alerts']) {
      expect(screen.getByRole('heading', { level: 3, name: feature })).toBeInTheDocument()
    }
  })

  it('shows Contact, Privacy and Terms as placeholders, not links to nowhere', () => {
    renderLanding()
    const footer = screen.getByRole('navigation', { name: 'Footer' })
    for (const label of ['Contact', 'Privacy', 'Terms']) {
      expect(within(footer).getByText(label)).toBeInTheDocument()
      expect(within(footer).queryByRole('link', { name: label })).not.toBeInTheDocument()
    }
  })

  it('says the demo school is not ready rather than pretending it is', async () => {
    renderLanding()
    await userEvent.click(screen.getByRole('button', { name: /Try demo school/ }))
    expect(await screen.findByText('Demo school is coming soon')).toBeInTheDocument()
  })
})

describe('Book a demo', () => {
  async function openForm() {
    renderLanding()
    await userEvent.click(screen.getAllByRole('button', { name: /Book a (free )?demo/ })[0]!)
    return screen.findByRole('dialog')
  }

  it('will not send without the consent tick, and sends nothing to the server', async () => {
    await openForm()

    await userEvent.type(screen.getByLabelText('Your name'), 'Meena Rao')
    await userEvent.type(screen.getByLabelText('School name'), 'Green Valley School')
    await userEvent.type(screen.getByLabelText('City'), 'Bengaluru')
    await userEvent.type(screen.getByLabelText('Phone'), '+91 98450 12345')
    await userEvent.type(screen.getByLabelText('Email'), 'meena@example.com')

    await userEvent.click(screen.getByRole('button', { name: 'Request a demo' }))

    expect(await screen.findByText(/tick the box/i)).toBeInTheDocument()
    expect(api.bookDemo).not.toHaveBeenCalled()
  })

  it('sends the form and replaces it with the server’s thank-you', async () => {
    api.bookDemo.mockResolvedValue({ message: 'Thank you. We will call you within one working day.' })
    await openForm()

    await userEvent.type(screen.getByLabelText('Your name'), 'Meena Rao')
    await userEvent.type(screen.getByLabelText('School name'), 'Green Valley School')
    await userEvent.type(screen.getByLabelText('City'), 'Bengaluru')
    await userEvent.type(screen.getByLabelText('Phone'), '+91 98450 12345')
    await userEvent.type(screen.getByLabelText('Email'), 'meena@example.com')
    await userEvent.click(screen.getByRole('checkbox'))
    await userEvent.click(screen.getByRole('button', { name: 'Request a demo' }))

    expect(await screen.findByText(/within one working day/)).toBeInTheDocument()
    // TanStack Query calls a mutationFn with (variables, context), so the
    // payload is asserted on its own rather than as the whole argument list.
    expect(api.bookDemo.mock.calls[0]?.[0]).toEqual({
      fullName: 'Meena Rao',
      schoolName: 'Green Valley School',
      city: 'Bengaluru',
      phone: '+91 98450 12345',
      email: 'meena@example.com',
      consent: true,
    })
    // Nothing left to send twice.
    expect(screen.queryByRole('button', { name: 'Request a demo' })).not.toBeInTheDocument()
  })

  it('shows the server’s refusal when it is rate limited', async () => {
    api.bookDemo.mockRejectedValue(
      new ApiError(429, 'RATE_LIMIT_EXCEEDED', 'Too many requests. Please wait a minute.'),
    )
    await openForm()

    await userEvent.type(screen.getByLabelText('Your name'), 'Meena Rao')
    await userEvent.type(screen.getByLabelText('School name'), 'Green Valley School')
    await userEvent.type(screen.getByLabelText('City'), 'Bengaluru')
    await userEvent.type(screen.getByLabelText('Phone'), '+91 98450 12345')
    await userEvent.type(screen.getByLabelText('Email'), 'meena@example.com')
    await userEvent.click(screen.getByRole('checkbox'))
    await userEvent.click(screen.getByRole('button', { name: 'Request a demo' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Please wait a minute')
  })

  it('refuses an address that is not one', async () => {
    await openForm()
    await userEvent.type(screen.getByLabelText('Email'), 'not-an-email')
    await userEvent.click(screen.getByRole('button', { name: 'Request a demo' }))

    expect(await screen.findByText('Enter a valid email address')).toBeInTheDocument()
    expect(api.bookDemo).not.toHaveBeenCalled()
  })
})

describe('Landing page, for a school deciding', () => {
  it('signs anyone in from the top bar, through the same four doors as the cards', async () => {
    const router = renderLanding()
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    const items = screen.getAllByRole('menuitem')
    expect(items.map((i) => i.textContent)).toEqual(PORTALS.map((p) => `${p.title} sign-in`))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Parent sign-in' }))
    expect(router.state.location.pathname).toBe('/portal/login')
    expect(router.state.location.search).toBe('?as=parent')
  })

  it('shows everything the school runs on: nine features, three steps to start, and the questions schools ask', () => {
    renderLanding()
    for (const feature of ['Admissions', 'Online fee payment', 'Timetable', 'Staff attendance & salary', 'Reports']) {
      expect(screen.getByRole('heading', { level: 3, name: feature })).toBeInTheDocument()
    }
    const features = screen.getByRole('heading', { level: 2, name: 'Everything your school runs on' }).closest('section')!
    expect(within(features).getAllByRole('heading', { level: 3 })).toHaveLength(9)
    expect(screen.getByRole('heading', { level: 2, name: 'Up and running in three steps' })).toBeInTheDocument()
    expect(screen.getByText('Do parents need to install an app?')).toBeInTheDocument()
    expect(screen.getByText('Can parents pay fees online?')).toBeInTheDocument()
  })

  it('ends with a way to start: a demo, or registering the school', async () => {
    const router = renderLanding()
    const last = screen.getByRole('heading', { level: 2, name: 'See it with your own school' }).closest('section')!
    await userEvent.click(within(last).getByRole('link', { name: /Register your school/ }))
    expect(router.state.location.pathname).toBe('/register')
  })

  it('labels the product picture as a sample school, and hides it from screen readers', () => {
    renderLanding()
    const sample = screen.getByText('Sample school', { exact: true })
    expect(sample.closest('[aria-hidden="true"]')).not.toBeNull()
  })
})
