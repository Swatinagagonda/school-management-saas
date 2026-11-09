import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as demoApi from '@/api/endpoints/demo'
import { BRAND_NAME } from './brand'
import { AVAILABILITY_LABEL, FAQ, FEATURE_GROUPS, SECURITY_FACTS, STEPS } from './content'
import { LandingPage } from './LandingPage'
import { KEY_SHOTS, SHOWCASE } from './media'
import { PHOTO_CREDITS, PHOTOS } from './photos'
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
      { path: '/privacy', element: <p>Privacy page</p> },
      { path: '/terms', element: <p>Terms page</p> },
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

const SECTIONS = [
  'The real app, not a mock-up',
  'One system, three points of view',
  'Sign in to your portal',
  'Everything a school runs on',
  'From demo to your first day',
  'Built to keep children’s records safe',
  'Children’s data, handled with care',
  'About EasyFlowSchool',
  'Questions schools ask',
  'Less paperwork starts with one call',
]

beforeEach(() => vi.clearAllMocks())
afterEach(() => vi.unstubAllGlobals())

describe('Homepage: the first screen', () => {
  it('opens with the owner’s words, a free demo and the demo school', () => {
    renderLanding()
    expect(screen.getByRole('heading', { level: 1, name: 'Less paperwork. More teaching.' })).toBeInTheDocument()
    expect(screen.getByText(
      'Run your whole school from one simple place: admissions, attendance, fees, exams and parent messages, made for Indian schools. Set up with you.',
    )).toBeInTheDocument()
    const hero = screen.getByRole('heading', { level: 1 }).closest('section') as HTMLElement
    expect(within(hero).getByRole('button', { name: 'Book a free demo' })).toBeInTheDocument()
    expect(within(hero).getByRole('button', { name: 'Try demo school' })).toBeInTheDocument()
    expect(within(hero).getByText('Made for Indian schools')).toBeInTheDocument()
  })

  it('shows the hero photo first, and the preview figures marked as sample', async () => {
    renderLanding()
    const photo = screen.getByRole('img', { name: PHOTOS.officeHero.alt })
    expect(photo).toHaveAttribute('loading', 'eager')
    expect(photo).toHaveAttribute('src', '/landing/photos/office-hero-960.webp')
    const preview = screen.getByRole('group', { name: 'Sample figures from the Sample School' })
    expect(within(preview).getAllByText('Sample data')).toHaveLength(2)
    // The ring and the counter run up to the sample figures.
    expect(await within(preview).findByText('83%', {}, { timeout: 3000 })).toBeInTheDocument()
    expect(await within(preview).findByText('₹2,06,450', {}, { timeout: 3000 })).toBeInTheDocument()
  })

  it('with reduced motion asked for, shows the final figures at once', () => {
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: query.includes('reduce'), media: query, addEventListener: () => {}, removeEventListener: () => {},
    }))
    renderLanding()
    const preview = screen.getByRole('group', { name: 'Sample figures from the Sample School' })
    expect(within(preview).getByText('83%')).toBeInTheDocument()
    expect(within(preview).getByText('₹2,06,450')).toBeInTheDocument()
  })

  it('says the demo school is being prepared, and offers the screens or a demo', async () => {
    renderLanding()
    await userEvent.click(screen.getByRole('button', { name: 'Try demo school' }))
    const dialog = await screen.findByRole('dialog', { name: 'The demo school is being prepared' })
    expect(within(dialog).getByRole('link', { name: 'See the screens' })).toHaveAttribute('href', '#screens')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Book a free demo' }))
    expect(await screen.findByLabelText('Your name')).toBeInTheDocument()
  })

  it('has one h1 and its sections in order, each with an h2, and a skip link', () => {
    renderLanding()
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1)
    expect(screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)).toEqual(SECTIONS)
    expect(screen.getByRole('link', { name: 'Skip to content' })).toHaveAttribute('href', '#main')
    expect(screen.getByRole('link', { name: `${BRAND_NAME}, home` })).toHaveAttribute('href', '/')
  })

  it('offers "Book a free demo" only in the header (tablet and up), the top, the phone bar and the contact section (owner, 2026-11-09)', () => {
    renderLanding()
    // Header, top and contact section; the phone's bottom bar joins once the top has scrolled away.
    expect(screen.getAllByRole('button', { name: 'Book a free demo' })).toHaveLength(3)
    for (const title of SECTIONS) {
      if (title === 'Less paperwork starts with one call') continue
      const section = screen.getByRole('heading', { level: 2, name: title }).closest('section') as HTMLElement
      expect(within(section).queryByRole('button', { name: 'Book a free demo' }), title).not.toBeInTheDocument()
    }
  })

  it('keeps a spot for the demo video, and hides WhatsApp until a number is set', () => {
    renderLanding()
    expect(screen.getByRole('heading', { level: 2, name: 'See it in 2 minutes' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Demo video coming soon' })).toBeDisabled()
    expect(screen.queryByRole('link', { name: 'Chat with us on WhatsApp' })).not.toBeInTheDocument()
  })
})

describe('Homepage: the key screens', () => {
  it('shows exactly three: the dashboard, a parent’s phone and a fee receipt, each labelled sample', () => {
    renderLanding()
    const section = screen.getByRole('heading', { name: 'The real app, not a mock-up' }).closest('section') as HTMLElement
    const cards = within(section).getAllByRole('listitem')
    expect(cards).toHaveLength(3)
    expect(KEY_SHOTS.map((s) => s.key)).toEqual(['dashboard', 'parent', 'receipt'])
    for (const [i, shot] of KEY_SHOTS.entries()) {
      const card = cards[i]!
      const img = within(card).getByRole('img', { name: shot.alt })
      expect(img).toHaveAttribute('src', shot.src)
      expect(img).toHaveAttribute('loading', 'lazy')
      expect(img).toHaveAttribute('width', String(shot.width))
      expect(img).toHaveAttribute('height', String(shot.height))
      expect(within(card).getByText('Sample data')).toBeInTheDocument()
      expect(within(card).getByText(shot.caption)).toBeInTheDocument()
    }
  })

  it('opens a card full size, still labelled sample', async () => {
    renderLanding()
    await userEvent.click(screen.getByRole('button', { name: /A printed fee receipt/ }))
    const dialog = await screen.findByRole('dialog', { name: 'A printed fee receipt' })
    expect(within(dialog).getByRole('img', { name: KEY_SHOTS[2]!.alt })).toBeInTheDocument()
    expect(within(dialog).getByText('Sample data')).toBeInTheDocument()
  })
})

describe('Homepage: Principal, Teacher, Parent', () => {
  it('switches the picture and the words with each tab, by click and by arrow keys', async () => {
    renderLanding()
    const tabs = screen.getAllByRole('tab')
    expect(tabs.map((t) => t.textContent)).toEqual(['Principal', 'Teacher', 'Parent'])
    expect(tabs[0]).toHaveAttribute('aria-selected', 'true')
    const panel = () => screen.getByRole('tabpanel')
    expect(within(panel()).getByRole('heading', { name: SHOWCASE[0]!.heading })).toBeInTheDocument()

    await userEvent.click(tabs[1]!)
    expect(within(panel()).getByRole('heading', { name: SHOWCASE[1]!.heading })).toBeInTheDocument()
    expect(within(panel()).getByRole('img', { name: SHOWCASE[1]!.shot.alt })).toBeInTheDocument()

    await userEvent.keyboard('{ArrowRight}')
    expect(screen.getByRole('tab', { name: 'Parent' })).toHaveFocus()
    expect(within(panel()).getByRole('heading', { name: SHOWCASE[2]!.heading })).toBeInTheDocument()
    await userEvent.keyboard('{ArrowRight}')
    expect(screen.getByRole('tab', { name: 'Principal' })).toHaveAttribute('aria-selected', 'true')
    expect(panel()).toHaveAttribute('aria-labelledby', 'tab-principal')
  })

  it('moves on with a swipe to the left, back with a swipe to the right, and ignores a small one', () => {
    renderLanding()
    const swipe = (from: number, to: number) => {
      fireEvent.touchStart(screen.getByRole('tabpanel'), { touches: [{ clientX: from }] })
      fireEvent.touchEnd(screen.getByRole('tabpanel'), { changedTouches: [{ clientX: to }] })
    }
    const selected = () => screen.getAllByRole('tab').find((t) => t.getAttribute('aria-selected') === 'true')?.textContent
    swipe(300, 100)
    expect(selected()).toBe('Teacher')
    swipe(300, 280)
    expect(selected()).toBe('Teacher')
    swipe(100, 300)
    expect(selected()).toBe('Principal')
  })
})

describe('Homepage: signing in', () => {
  it('has four large doors, Principal and Staff to the staff sign-in, Parent and Student to the family one', () => {
    renderLanding()
    const section = screen.getByRole('heading', { name: 'Sign in to your portal' }).closest('section') as HTMLElement
    for (const portal of PORTALS) {
      const link = within(section).getByRole('link', { name: `Sign in as ${portal.title}` })
      expect(link).toHaveAttribute('href', `${portal.door}?as=${portal.key}`)
      expect(link).toHaveAccessibleDescription(portal.blurb)
    }
  })

  it('signs anyone in from the top bar, through the same four doors', async () => {
    const router = renderLanding()
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(screen.getAllByRole('menuitem').map((i) => i.textContent)).toEqual(PORTALS.map((p) => `${p.title} sign-in`))
    await userEvent.click(screen.getByRole('menuitem', { name: 'Parent sign-in' }))
    expect(router.state.location.pathname).toBe('/portal/login')
    expect(router.state.location.search).toBe('?as=parent')
  })
})

describe('Homepage: features and the rest, honestly labelled', () => {
  it('lists every feature, built or planned, with what is not ready marked as such', () => {
    renderLanding()
    for (const group of FEATURE_GROUPS) {
      const card = screen.getByRole('heading', { level: 3, name: group.title }).closest('section') as HTMLElement
      for (const feature of group.features) {
        const row = within(card).getByText(feature.title).closest('li') as HTMLElement
        if (feature.status === 'now') {
          expect(within(row).queryByText(/In testing|Coming next/)).not.toBeInTheDocument()
        } else {
          expect(within(row).getByText(AVAILABILITY_LABEL[feature.status])).toBeInTheDocument()
        }
      }
    }
    const status = (title: string) => (screen.getByText(title).closest('li') as HTMLElement).textContent
    expect(status('Online payment by UPI')).toContain('In testing')
    expect(status('SMS and WhatsApp alerts')).toContain('In testing')
  })

  it('shows the steps, the security facts, every question, and the office and parent drawings', async () => {
    renderLanding()
    for (const step of STEPS) expect(screen.getByRole('heading', { level: 3, name: new RegExp(step.title) })).toBeInTheDocument()
    for (const fact of SECURITY_FACTS) expect(screen.getByRole('heading', { level: 3, name: fact.title })).toBeInTheDocument()
    for (const item of FAQ) expect(screen.getByText(item.q)).toBeInTheDocument()
    expect(screen.getByRole('img', { name: PHOTOS.setupTogether.alt })).toBeInTheDocument()
    await userEvent.click(screen.getByText('How much does it cost?'))
    expect(screen.getByText(/We share pricing on the demo call/)).toBeVisible()
  })

  it('makes no testimonial, customer, award, AI or backup claims, and uses no photo', () => {
    renderLanding()
    const text = document.body.textContent ?? ''
    expect(text).not.toMatch(/testimonial|trusted by|our customers|award|rated \d|\bAI\b|artificial intelligence|machine learning/i)
    expect(text).not.toMatch(/\d[\d,]*\+?\s*(schools|users|teachers|parents|students|customers)\b/i)
    expect(text).not.toMatch(/backup/i)
    expect(text).not.toMatch(/Unsplash|Photo:/)
    // Our own WebP photos only, each with alt text (2026-11-09).
    for (const img of document.querySelectorAll('img[src*="/photos/"]')) {
      expect(img.getAttribute('src')).toMatch(/^\/landing\/photos\/[a-z-]+-\d+\.webp$/)
    }
  })

  it('About is factual, the contact details say they are placeholders, and the drafts are linked', () => {
    renderLanding()
    expect(screen.queryByText('Placeholder text, to be replaced with our own story')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: 'About EasyFlowSchool' })).toBeInTheDocument()
    expect(screen.getByText('Placeholder details, to be replaced')).toBeInTheDocument()
    const footer = screen.getByRole('navigation', { name: 'Legal and contact' })
    expect(within(footer).getByRole('link', { name: 'Privacy notice (draft)' })).toHaveAttribute('href', '/privacy')
    expect(within(footer).getByRole('link', { name: 'Terms of use (draft)' })).toHaveAttribute('href', '/terms')
  })

  it('gives every picture a description, and every image a size so nothing jumps', () => {
    renderLanding()
    for (const img of document.querySelectorAll('img')) {
      expect(img.getAttribute('alt'), img.getAttribute('src') ?? '').toBeTruthy()
      expect(img.getAttribute('width')).toBeTruthy()
      expect(img.getAttribute('height')).toBeTruthy()
    }
    for (const svg of document.querySelectorAll('svg[role="img"]')) {
      expect(svg.querySelector('title')?.textContent?.length ?? 0).toBeGreaterThan(40)
    }
  })
})

describe('Book a free demo', () => {
  async function openForm() {
    renderLanding()
    await userEvent.click(screen.getAllByRole('button', { name: 'Book a free demo' })[0]!)
    return screen.findByRole('dialog')
  }

  async function fill() {
    await userEvent.type(screen.getByLabelText('Your name'), 'Meena Rao')
    await userEvent.type(screen.getByLabelText('School name'), 'Green Valley School')
    await userEvent.type(screen.getByLabelText('City'), 'Bengaluru')
    await userEvent.type(screen.getByLabelText('Phone'), '+91 98450 12345')
    await userEvent.type(screen.getByLabelText('Email'), 'meena@example.com')
  }

  it('will not send without the consent tick, and sends nothing to the server', async () => {
    await openForm()
    await fill()
    await userEvent.click(screen.getByRole('button', { name: 'Request a demo' }))
    expect(await screen.findByText(/tick the box/i)).toBeInTheDocument()
    expect(api.bookDemo).not.toHaveBeenCalled()
  })

  it('sends the form and replaces it with the server’s thank-you', async () => {
    api.bookDemo.mockResolvedValue({ message: 'Thank you. We will call you within one working day.' })
    await openForm()
    await fill()
    await userEvent.click(screen.getByRole('checkbox'))
    await userEvent.click(screen.getByRole('button', { name: 'Request a demo' }))
    expect(await screen.findByText(/within one working day/)).toBeInTheDocument()
    expect(api.bookDemo.mock.calls[0]?.[0]).toEqual({
      fullName: 'Meena Rao',
      schoolName: 'Green Valley School',
      city: 'Bengaluru',
      phone: '+91 98450 12345',
      email: 'meena@example.com',
      consent: true,
    })
  })

  it('shows the server’s refusal when it is rate limited', async () => {
    api.bookDemo.mockRejectedValue(new ApiError(429, 'RATE_LIMIT_EXCEEDED', 'Too many requests. Please wait a minute.'))
    await openForm()
    await fill()
    await userEvent.click(screen.getByRole('checkbox'))
    await userEvent.click(screen.getByRole('button', { name: 'Request a demo' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Please wait a minute')
  })

  it('hides the spam trap from people: off-screen, out of the tab order, and silent to screen readers', async () => {
    await openForm()
    const trap = screen.getByTestId('demo-trap')
    expect(trap).toHaveAttribute('aria-hidden', 'true')
    expect(trap.querySelector('input')).toHaveAttribute('tabindex', '-1')
    // From the email field, Tab goes straight to the consent tick.
    screen.getByLabelText('Email').focus()
    await userEvent.tab()
    expect(screen.getByRole('checkbox')).toHaveFocus()
  })

  it('sends the trap only when something is in it, as a bot would leave it', async () => {
    api.bookDemo.mockResolvedValue({ message: 'Thank you.' })
    await openForm()
    await fill()
    await userEvent.type(screen.getByTestId('demo-trap').querySelector('input')!, 'http://spam.example')
    await userEvent.click(screen.getByRole('checkbox'))
    await userEvent.click(screen.getByRole('button', { name: 'Request a demo' }))
    await screen.findByText('Thank you.')
    expect(api.bookDemo.mock.calls[0]?.[0]).toMatchObject({ website: 'http://spam.example' })
  })

  it('refuses an address that is not one', async () => {
    await openForm()
    await userEvent.type(screen.getByLabelText('Email'), 'not-an-email')
    await userEvent.click(screen.getByRole('button', { name: 'Request a demo' }))
    expect(await screen.findByText('Enter a valid email address')).toBeInTheDocument()
    expect(api.bookDemo).not.toHaveBeenCalled()
  })

  it('real photos load late except the first, all with alt text, credited as illustration only', () => {
    renderLanding()
    for (const photo of [PHOTOS.setupTogether, PHOTOS.principal]) {
      const img = screen.getByRole('img', { name: photo.alt })
      expect(img).toHaveAttribute('loading', 'lazy')
      expect(img).toHaveAttribute('width', String(photo.width))
      expect(img.getAttribute('srcset')).toContain('.webp')
    }
    const footer = screen.getByRole('contentinfo')
    expect(within(footer).getByText(new RegExp(PHOTO_CREDITS[0]!))).toHaveTextContent('Photos are for illustration.')
    // The Super Admin lock is still a lock with no words.
    expect(within(footer).getByRole('link', { name: 'Platform sign-in' })).toHaveTextContent('')
  })
})
