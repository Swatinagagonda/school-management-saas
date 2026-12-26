import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as authApi from '@/api/endpoints/auth'
import * as demoApi from '@/api/endpoints/demo'
import { BRAND_NAME } from './brand'
import { AUDIENCES, AVAILABILITY_LABEL, FAQ, FEATURE_GROUPS, SECURITY_FACTS, STEPS, WHY_POINTS, PRIVACY_POINTS } from './content'
import { LandingPage } from './LandingPage'
import { SHOWCASE, TOUR } from './media'
import { PHOTOS } from './photos'
import { PORTALS } from './portals'

vi.mock('@/api/endpoints/demo', () => ({ bookDemo: vi.fn(), fetchPublicPlans: vi.fn() }))
vi.mock('@/api/endpoints/auth', () => ({ demoSignIn: vi.fn() }))
const auth = vi.hoisted(() => ({ acceptSession: vi.fn() }))
vi.mock('@/features/auth/AuthProvider', () => ({ useAuth: () => auth }))

const api = vi.mocked(demoApi)

function renderLanding() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
  const router = createMemoryRouter(
    [
      { path: '/', element: <LandingPage /> },
      { path: '/login', element: <p>Staff door</p> },
      { path: '/portal', element: <p>Parent portal</p> },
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

/** The page's order (owner, 2026-11-09): the menu's order, and repeated people kept apart. */
const SECTIONS = [
  'See it from every side',
  'See it in 2 minutes',
  'Simple for the office, clear for every family',
  'Everyone at school, each with their own view',
  'Everything your school runs, together',
  'Everything a school runs on',
  'From demo to your first day',
  'Built to keep children’s records safe',
  'Children’s data, handled with care',
  'The real app, not a mock-up',
  'One system, three points of view',
  'Sign in to your portal',
  'A plan for every size of school',
  'School management that keeps the office calm',
  'Questions schools ask',
  'Explore first. Talk to us when you’re ready.',
  'Less paperwork starts with one call',
]

const PLANS: demoApi.PublicPlan[] = [
  { code: 'FREE', name: 'Free', maxStudents: 100, maxStaff: 25, maxCampuses: 1, features: ['Online fee payments', 'Parent and student portal'] },
  { code: 'PREMIUM', name: 'Premium', maxStudents: null, maxStaff: null, maxCampuses: 5, features: ['Parent and student portal'] },
]

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(demoApi).fetchPublicPlans.mockResolvedValue(PLANS)
})
afterEach(() => vi.unstubAllGlobals())

describe('Homepage: the first screen', () => {
  it('opens with the owner’s words, the demo school first and a consultation second (owner, 2026-12-25)', () => {
    renderLanding()
    expect(screen.getByRole('heading', { level: 1, name: 'Less paperwork. More teaching.' })).toBeInTheDocument()
    expect(screen.getByText(/Admissions, attendance, fees, exams and parent communication in one secure system\./)).toBeInTheDocument()
    const hero = screen.getByRole('heading', { level: 1 }).closest('section') as HTMLElement
    const buttons = within(hero).getAllByRole('button')
    expect(buttons[0]).toHaveTextContent('Explore the demo school')
    expect(buttons[1]).toHaveTextContent('Book a consultation')
    expect(within(hero).getByText('School management for Indian schools')).toBeInTheDocument()
    expect(within(hero).getByText('Sample school with invented data. Nothing you do is saved.')).toBeInTheDocument()
  })

  it('sets the words over a full-width school photo with a soft dark veil, loaded first (owner, 2026-11-10)', () => {
    renderLanding()
    const hero = screen.getByRole('heading', { level: 1 }).closest('section') as HTMLElement
    const photo = hero.querySelector('img') as HTMLImageElement
    expect(photo).toHaveAttribute('src', '/landing/photos/school-corridor-1920.webp')
    expect(photo.getAttribute('srcset')).toContain('school-corridor-960.webp 960w')
    expect(photo).toHaveAttribute('alt', '')
    expect(photo).toHaveAttribute('loading', 'eager')
    expect(photo).toHaveAttribute('fetchpriority', 'high')
    expect(photo).toHaveAttribute('sizes', '100vw')
    expect(photo).toHaveClass('efs-img-wait')
    expect(hero.querySelector('[aria-hidden="true"].-z-10')).not.toBeNull()
    expect(hero).toHaveAttribute('data-fixed-colors')
    expect(within(hero).queryByText('Screens from our demo school')).not.toBeInTheDocument()
    expect(within(hero).queryByText('Sample data')).not.toBeInTheDocument()
    expect(within(hero).getByRole('button', { name: 'Book a consultation' }).className).toContain('bg-white/10')
  })

  it('shows "See it from every side": one card per role, each opening the demo school, no made-up numbers', () => {
    renderLanding()
    expect(screen.queryByRole('heading', { name: 'What we offer' })).not.toBeInTheDocument()
    const card = screen.getByRole('heading', { level: 2, name: 'See it from every side' }).closest('aside') as HTMLElement
    for (const role of ['Principal', 'Teacher', 'Parent']) {
      expect(within(card).getByRole('button', { name: `Open the demo school as ${role}` })).toBeInTheDocument()
    }
    expect(card.textContent).not.toMatch(/\d+\+|years|customers|schools trust/i)
  })

  it('a role card opens the demo school straight away, and says the first visit can take a minute', async () => {
    let finish: (value: Awaited<ReturnType<typeof authApi.demoSignIn>>) => void = () => {}
    vi.mocked(authApi).demoSignIn.mockReturnValue(new Promise((resolve) => { finish = resolve }))
    renderLanding()
    const card = screen.getByRole('heading', { level: 2, name: 'See it from every side' }).closest('aside') as HTMLElement
    await userEvent.click(within(card).getByRole('button', { name: 'Open the demo school as Teacher' }))
    expect(vi.mocked(authApi).demoSignIn).toHaveBeenCalledWith('TEACHER')
    expect(within(card).getByRole('status')).toHaveTextContent('Preparing the demo school. This can take up to a minute on first visit.')
    finish({ accessToken: 'a', refreshToken: 'r', tokenType: 'Bearer', expiresIn: 900, user: {} } as never)
  })

  it('invites once more before Contact: explore first, talk to us when ready', () => {
    renderLanding()
    const invite = screen.getByRole('heading', { level: 2, name: 'Explore first. Talk to us when you’re ready.' }).closest('section') as HTMLElement
    expect(within(invite).getByRole('button', { name: 'Explore the demo school' })).toBeInTheDocument()
  })

  it('has a top menu of Features, How it works, Plans, About and Contact, each going to its section', () => {
    renderLanding()
    const bar = screen.getByRole('banner')
    const links = within(within(bar).getAllByRole('navigation', { name: 'Sections' })[0]!).getAllByRole('link')
    expect(links.map((l) => l.textContent)).toEqual(['Features', 'How it works', 'Plans', 'About', 'Contact'])
    for (const link of links) {
      const id = link.getAttribute('href')!.slice(1)
      expect(document.getElementById(id), id).not.toBeNull()
    }
  })

  it('on phones, the menu button opens the sections and closes on a choice or Escape', async () => {
    renderLanding()
    const toggle = screen.getByRole('button', { name: 'Open menu' })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
    await userEvent.click(toggle)
    expect(screen.getByRole('button', { name: 'Close menu' })).toHaveAttribute('aria-expanded', 'true')
    const panel = document.getElementById('section-menu') as HTMLElement
    await userEvent.click(within(panel).getByRole('link', { name: 'About' }))
    expect(document.getElementById('section-menu')).toBeNull()

    await userEvent.click(screen.getByRole('button', { name: 'Open menu' }))
    await userEvent.keyboard('{Escape}')
    expect(document.getElementById('section-menu')).toBeNull()
  })

  it('has one h1 and its sections in order, each with an h2, and a skip link', () => {
    renderLanding()
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1)
    expect(screen.getAllByRole('heading', { level: 2 }).map((h) => h.textContent)).toEqual(SECTIONS)
    expect(screen.getByRole('link', { name: 'Skip to content' })).toHaveAttribute('href', '#main')
    expect(screen.getByRole('link', { name: `${BRAND_NAME}, home` })).toHaveAttribute('href', '/')
  })

  it('offers "Book a consultation" only in the header (tablet and up), the top, the phone bar and the contact section', () => {
    renderLanding()
    // Header, top and contact section; the phone's bottom bar joins once the top has scrolled away.
    expect(screen.getAllByRole('button', { name: 'Book a consultation' })).toHaveLength(3)
    for (const title of SECTIONS) {
      if (title === 'Less paperwork starts with one call' || title === 'See it from every side') continue
      const section = screen.getByRole('heading', { level: 2, name: title }).closest('section') as HTMLElement
      expect(within(section).queryByRole('button', { name: 'Book a consultation' }), title).not.toBeInTheDocument()
    }
  })

  it('keeps a spot for the demo video, and hides WhatsApp until a number is set', () => {
    renderLanding()
    expect(screen.getByRole('heading', { level: 2, name: 'See it in 2 minutes' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Demo video coming soon' })).toBeDisabled()
    expect(screen.queryByRole('link', { name: 'Chat with us on WhatsApp' })).not.toBeInTheDocument()
  })
})

describe('Homepage: see it in action (owner, 2026-11-10)', () => {
  it('shows five large screens from the demo school, each with a title and three points, alternating sides', () => {
    renderLanding()
    const section = screen.getByRole('heading', { level: 2, name: 'The real app, not a mock-up' }).closest('section') as HTMLElement
    expect(TOUR.map((t) => t.key)).toEqual(['dashboard', 'register', 'receipt', 'results', 'parent'])
    const rows = within(section).getAllByRole('heading', { level: 3 }).map((h) => h.closest('li') as HTMLElement)
    expect(rows).toHaveLength(5)
    for (const [i, item] of TOUR.entries()) {
      const row = rows[i]!
      expect(within(row).getByRole('heading', { level: 3 })).toHaveTextContent(item.title)
      expect(item.points).toHaveLength(3)
      for (const point of item.points) expect(within(row).getByText(point)).toBeInTheDocument()
      const img = within(row).getByRole('img', { name: item.alt })
      expect(img).toHaveAttribute('src', item.src)
      expect(img.getAttribute('src')).toMatch(/^\/home\/screens\/demo-/)
      expect(img).toHaveAttribute('loading', 'lazy')
      expect(img.getAttribute('srcset')).toContain('-sm.webp')
      // Every other row puts the picture on the right.
      expect((img.closest('button')!.parentElement as HTMLElement).className.includes('lg:order-2')).toBe(i % 2 === 1)
    }
    expect(within(section).getByText('Screens from our demo school')).toBeInTheDocument()
    expect(within(section).queryByText('Sample data')).not.toBeInTheDocument()
  })

  it('sits on a dark band, between light sections', () => {
    renderLanding()
    const section = screen.getByRole('heading', { level: 2, name: 'The real app, not a mock-up' }).closest('section') as HTMLElement
    expect(section).toHaveClass('efs-dark-band')
    const cards = screen.getByRole('heading', { level: 2, name: 'Everything your school runs, together' }).closest('section') as HTMLElement
    expect(cards).toHaveClass('efs-dark-band')
    const features = screen.getByRole('heading', { level: 2, name: 'Everything a school runs on' }).closest('section') as HTMLElement
    expect(features).not.toHaveClass('efs-dark-band')
  })

  it('opens a screen full size, saying it is from the demo school', async () => {
    renderLanding()
    await userEvent.click(screen.getByRole('button', { name: 'Open “A receipt for every fee” larger' }))
    const dialog = await screen.findByRole('dialog', { name: 'A receipt for every fee' })
    expect(within(dialog).getByRole('img', { name: TOUR[2]!.alt })).toBeInTheDocument()
    expect(within(dialog).getByText('Screen from our demo school')).toBeInTheDocument()
  })

  it('keeps the video box exactly as it was', () => {
    renderLanding()
    expect(screen.getByRole('heading', { level: 2, name: 'See it in 2 minutes' })).toBeInTheDocument()
  })

  it('shows no "Sample data" label anywhere: every screen is from the demo school', () => {
    renderLanding()
    expect(screen.queryByText('Sample data')).not.toBeInTheDocument()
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
    expect(status('Parent alerts')).toContain('In testing')
  })

  it('matches what the app does today (owner, 2026-11-20)', () => {
    renderLanding()
    const status = (title: string) => (screen.getByText(title).closest('li') as HTMLElement).textContent
    // Built and available now.
    for (const title of ['ID cards', 'Documents received', 'Promotion to the next session', 'Former and passed-out students',
      'Report cards', 'Staff joining', 'Staff QR check-in', 'Homework', 'Formal printouts']) {
      expect(status(title), title).not.toMatch(/In testing|Coming next/)
    }
    expect(status('Documents received')).toMatch(/originals given back/)
    expect(status('Staff QR check-in')).toMatch(/For staff only/)
    expect(status('Homework')).toMatch(/parents and students/)
    expect(status('Formal printouts')).toMatch(/letterhead/)
    expect(status('Fee reminders')).toContain('In testing')
    // Kept as planned; the Certificates card is gone.
    expect(status('Stock and inventory')).toContain('Coming next')
    expect(screen.queryByText('Certificates')).not.toBeInTheDocument()
    expect(screen.queryByText('SMS and WhatsApp alerts')).not.toBeInTheDocument()
  })

  it('names the School ID, the demo school and DPDP support, and nothing the app does not have', () => {
    renderLanding()
    expect(screen.getByText(/Each school gets its own School ID\./)).toBeInTheDocument()
    expect(FAQ.find((f) => f.q === 'Can we try it first?')!.a).toMatch(/demo school/)
    expect(PRIVACY_POINTS.join(' ')).toMatch(/Built to support India’s Digital Personal Data Protection Act, 2023 and the DPDP Rules, 2025/)
    const text = document.body.textContent ?? ''
    expect(text).not.toMatch(/\bcompliant\b|compliance/i)
    expect(text).not.toMatch(/artificial intelligence|biometric|barcode|transport|bus route|website builder|card designer/i)
    // A free trial, with no number of days (the length is a Super Admin setting).
    expect(text).not.toMatch(/\d+-day trial/)
  })

  it('shows the steps, the security facts, every question, and the office and parent drawings', async () => {
    renderLanding()
    // "Set up together" is also one of the six reasons, so look inside How it works.
    const how = screen.getByRole('heading', { level: 2, name: 'From demo to your first day' }).closest('section') as HTMLElement
    for (const step of STEPS) expect(within(how).getByRole('heading', { level: 3, name: new RegExp(step.title) })).toBeInTheDocument()
    for (const fact of SECURITY_FACTS) expect(screen.getByRole('heading', { level: 3, name: fact.title })).toBeInTheDocument()
    for (const item of FAQ) expect(screen.getByText(item.q)).toBeInTheDocument()
    // Set up together (owner, 2026-11-13): the meeting photo, not the old pair at a laptop.
    const setup = screen.getByRole('img', { name: PHOTOS.setupMeeting.alt })
    expect(setup.getAttribute('src')).toContain('setup-meeting')
    expect(document.body.innerHTML).not.toContain('setup-laptop')
    expect(FAQ.length).toBeGreaterThanOrEqual(14)
    await userEvent.click(screen.getByText('How much does it cost?'))
    expect(screen.getByText(/Prices are coming soon/)).toBeVisible()
  })

  it('names AI only as the in-testing helpers that the app has (2026-11-28)', () => {
    renderLanding()
    const ai = FEATURE_GROUPS.flatMap((g) => g.features).filter((f) => /\bAI\b/.test(`${f.title} ${f.blurb}`))
    expect(ai).toHaveLength(1)
    expect(ai[0]).toMatchObject({ title: 'AI helpers', status: 'testing' })
    expect(ai[0]!.blurb).toMatch(/stays off until the school switches it on/)
    expect(ai[0]!.blurb).toMatch(/No student records are sent, and a person always checks/)
    const text = document.body.textContent ?? ''
    expect(text.match(/\bAI\b/g)).toHaveLength(1)
  })

  it('makes no testimonial, customer, award, AI-powered or backup claims, and uses no photo', () => {
    renderLanding()
    const text = document.body.textContent ?? ''
    expect(text).not.toMatch(/testimonial|trusted by|our customers|award|rated \d|AI-powered|powered by AI|artificial intelligence|machine learning/i)
    expect(text).not.toMatch(/\d[\d,]*\+?\s*(schools|users|teachers|parents|students|customers)\b/i)
    expect(text).not.toMatch(/backup/i)
    expect(text).not.toMatch(/Unsplash|Photo:/)
    // Our own WebP photos only, each with alt text (2026-11-09).
    for (const img of document.querySelectorAll('img[src*="/photos/"]')) {
      expect(img.getAttribute('src')).toMatch(/^\/landing\/photos\/[a-z-]+-\d+\.webp$/)
    }
  })

  it('About: an opening line, four small cards and the closing line, with no button of its own (owner, 2026-11-20)', () => {
    renderLanding()
    const about = screen.getByRole('heading', { level: 2, name: 'School management that keeps the office calm' }).closest('section') as HTMLElement
    expect(within(about).getByText('About us')).toBeInTheDocument()
    expect(within(about).getByText(/^EasyFlowSchool brings a school’s daily work into one system: admissions, attendance, timetables, homework, exams and report cards/)).toBeInTheDocument()
    expect(within(about).getByText(/It works in the browser on any phone or computer, with nothing to install\.$/)).toBeInTheDocument()
    const cards = within(about).getAllByRole('listitem')
    expect(cards.map((c) => within(c).getByRole('heading', { level: 3 }).textContent)).toEqual([
      'Built for Indian schools', 'Simple for every role', 'Private by design', 'Set up with you',
    ])
    for (const card of cards) expect(card.querySelector('svg')).not.toBeNull()
    expect(within(cards[0]!).getByText(/Rupee amounts, Indian dates, CBSE-style grading/)).toBeInTheDocument()
    expect(within(cards[1]!).getByText(/each see only what their work needs/)).toBeInTheDocument()
    expect(within(cards[2]!).getByText('Each school’s data is kept apart by the database itself.')).toBeInTheDocument()
    expect(within(cards[3]!).getByText('We set up your classes, fees and student list with you.')).toBeInTheDocument()
    // Four in a row on a laptop, two on a tablet, one on a phone.
    expect(cards[0]!.parentElement).toHaveClass('sm:grid-cols-2', 'lg:grid-cols-4')
    expect(within(about).getByText(/^Some parts are still being built\. .* book a free demo\.$/)).toBeInTheDocument()
    // No customer numbers, founding year or claims about the team.
    expect(about.textContent).not.toMatch(/\d{2,}\+? (schools|students|customers)|founded|since \d{4}|our team|years of experience/i)
    // The four-place rule stands: About has no "Book a consultation" button.
    expect(within(about).queryByRole('button', { name: 'Book a consultation' })).not.toBeInTheDocument()
  })

  it('About is factual, the contact details say they are placeholders, and the drafts are linked', () => {
    renderLanding()
    expect(screen.queryByText('Placeholder text, to be replaced with our own story')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: 'School management that keeps the office calm' })).toBeInTheDocument()
    expect(screen.getByText('Placeholder details, to be replaced')).toBeInTheDocument()
    const footer = screen.getByRole('navigation', { name: 'Legal and contact' })
    expect(within(footer).getByRole('link', { name: 'Privacy notice (draft)' })).toHaveAttribute('href', '/privacy')
    expect(within(footer).getByRole('link', { name: 'Terms of use (draft)' })).toHaveAttribute('href', '/terms')
  })

  it('gives every picture a description, and every image a size so nothing jumps', () => {
    renderLanding()
    for (const img of document.querySelectorAll('img')) {
      // The hero's corridor photo is decoration under the words: an empty alt on purpose.
      // The logo too: the name EasyFlowSchool sits right beside it (2026-11-19).
      if (img.getAttribute('src')?.includes('school-corridor') || img.classList.contains('efs-logo')) expect(img).toHaveAttribute('alt', '')
      else expect(img.getAttribute('alt'), img.getAttribute('src') ?? '').toBeTruthy()
      expect(img.getAttribute('width')).toBeTruthy()
      expect(img.getAttribute('height')).toBeTruthy()
    }
    for (const svg of document.querySelectorAll('svg[role="img"]')) {
      expect(svg.querySelector('title')?.textContent?.length ?? 0).toBeGreaterThan(40)
    }
  })
})

describe('Book a consultation', () => {
  async function openForm() {
    renderLanding()
    await userEvent.click(screen.getAllByRole('button', { name: 'Book a consultation' })[0]!)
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

  it('real photos load late, all with alt text, and nothing about photos in the footer', () => {
    renderLanding()
    for (const photo of [PHOTOS.setupMeeting]) {
      const img = screen.getByRole('img', { name: photo.alt })
      expect(img).toHaveAttribute('loading', 'lazy')
      expect(img).toHaveAttribute('width', String(photo.width))
      expect(img.getAttribute('srcset')).toContain('.webp')
    }
    const footer = screen.getByRole('contentinfo')
    // Nothing about the photos (owner, 2026-11-09). The line about the screens and drawings stays.
    expect(footer).not.toHaveTextContent(/Pexels|photo/i)
    // The Super Admin lock is still a lock with no words.
    expect(within(footer).getByRole('link', { name: 'Platform sign-in' })).toHaveTextContent('')
  })
})

describe('Homepage: why, who, the feature cards and plans (owner, 2026-11-09)', () => {
  it('gives six true reasons schools choose it, including paying monthly or yearly', () => {
    renderLanding()
    const section = screen.getByRole('heading', { level: 2, name: 'Simple for the office, clear for every family' }).closest('section') as HTMLElement
    for (const point of WHY_POINTS) expect(within(section).getByRole('heading', { level: 3, name: point.title })).toBeInTheDocument()
    expect(within(section).getByRole('heading', { level: 3, name: 'Pay monthly or yearly' })).toBeInTheDocument()
  })

  it('shows who it is for, each card with its own drawing of that person at the work it describes (owner, 2026-11-13)', () => {
    renderLanding()
    const section = screen.getByRole('heading', { level: 2, name: 'Everyone at school, each with their own view' }).closest('section') as HTMLElement
    for (const who of AUDIENCES) expect(within(section).getByRole('heading', { level: 3, name: who.title })).toBeInTheDocument()
    const imgs = within(section).getAllByRole('img')
    expect(imgs).toHaveLength(4)
    expect(imgs.map((img) => img.getAttribute('src'))).toEqual([
      '/landing/art/who-owners.svg',
      '/landing/art/who-office.svg',
      '/landing/art/who-teachers.svg',
      '/landing/art/who-parents.svg',
    ])
    for (const img of imgs) {
      // Says what it shows, loads late, keeps its 4:3 space with a soft tint until then.
      expect(img.getAttribute('alt')).toMatch(/^Drawing: /)
      expect(img).toHaveAttribute('loading', 'lazy')
      expect(img).toHaveAttribute('width', '320')
      expect(img).toHaveAttribute('height', '240')
      expect(img).toHaveClass('efs-img-wait')
    }
    expect(within(section).getByRole('img', { name: /teacher .* register on a phone/ })).toBeInTheDocument()
    expect(within(section).getByRole('img', { name: /receipt prints/ })).toBeInTheDocument()
    // No photos left in these cards.
    expect(section.innerHTML).not.toMatch(/\.webp|teacher-reading|office-staff|teacher-phone|office-desk|parent-phone|principal-/)
  })

  it('replaces the school drawing with eight colourful cards on dark navy, each with its own colour and icon', () => {
    renderLanding()
    const section = screen.getByRole('heading', { level: 2, name: 'Everything your school runs, together' }).closest('section') as HTMLElement
    const cards = within(section).getAllByRole('heading', { level: 3 }).map((h) => h.closest('li') as HTMLElement)
    expect(cards).toHaveLength(8)
    const colours = cards.map((c) => c.className.match(/border-t-([a-z]+)-400/)?.[1])
    expect(new Set(colours).size).toBe(8)
    for (const card of cards) expect(card.querySelector('svg')).not.toBeNull()
  })

  it('shows the real plans with their limits, "Price coming soon", and a way to ask', async () => {
    renderLanding()
    const section = screen.getByRole('heading', { level: 2, name: 'A plan for every size of school' }).closest('section') as HTMLElement
    expect(await within(section).findByRole('heading', { level: 3, name: 'Free' })).toBeInTheDocument()
    expect(within(section).getAllByText('Price coming soon')).toHaveLength(2)
    expect(within(section).getByText('Up to 100 students')).toBeInTheDocument()
    expect(within(section).getByText('No set limit on students')).toBeInTheDocument()
    expect(within(section).queryByText(/₹/)).not.toBeInTheDocument()
    await userEvent.click(within(section).getByRole('button', { name: 'Ask about Premium' }))
    expect(await screen.findByLabelText('Your name')).toBeInTheDocument()
  })

  it('if the plans cannot be loaded, says so plainly and offers the demo', async () => {
    vi.mocked(demoApi).fetchPublicPlans.mockRejectedValue(new Error('down'))
    renderLanding()
    expect(await screen.findByText(/The plans could not be loaded just now/)).toBeInTheDocument()
  })

  it('keeps the sign-in cards free of pictures', () => {
    renderLanding()
    const signIn = screen.getByRole('heading', { level: 2, name: 'Sign in to your portal' }).closest('section') as HTMLElement
    expect(signIn.querySelector('img')).toBeNull()
  })
})

describe('Homepage: buttons and motion (owner, 2026-11-09)', () => {
  it('gives the main button its gradient, glow and moving arrow, and the plan buttons a lift and an arrow', async () => {
    renderLanding()
    const hero = screen.getByRole('heading', { level: 1 }).closest('section') as HTMLElement
    const main = within(hero).getByRole('button', { name: 'Explore the demo school' })
    expect(main).toHaveClass('efs-btn-main')
    expect(within(hero).getByRole('button', { name: 'Book a consultation' })).toHaveClass('efs-btn-lift')
    // The sparkle comes first; the moving arrow is the last icon.
    expect([...main.querySelectorAll('svg')].at(-1)).toHaveClass('efs-arrow')
    const ask = await screen.findByRole('button', { name: 'Ask about Free' })
    expect(ask).toHaveClass('efs-btn-lift')
    expect(ask.querySelector('svg')).toHaveClass('efs-arrow')
  })

  it('marks the cards to rise one after another as their section scrolls in', async () => {
    renderLanding()
    const cards = screen.getByRole('heading', { level: 2, name: 'Everything your school runs, together' }).closest('section') as HTMLElement
    const items = [...cards.querySelectorAll<HTMLElement>('[data-rise]')]
    expect(items).toHaveLength(8)
    expect(items.map((el) => el.style.getPropertyValue('--rise-i'))).toEqual(['0', '1', '2', '3', '4', '5', '6', '7'])
    for (const name of ['Simple for the office, clear for every family', 'Everyone at school, each with their own view', 'From demo to your first day']) {
      const section = screen.getByRole('heading', { level: 2, name }).closest('section') as HTMLElement
      expect(section.querySelectorAll('[data-rise]').length, name).toBeGreaterThan(0)
    }
  })

  it('with reduced motion asked for, arms nothing to hide or move', () => {
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: query.includes('reduce'), media: query, addEventListener: () => {}, removeEventListener: () => {},
    }))
    renderLanding()
    expect(document.querySelectorAll('.reveal-armed')).toHaveLength(0)
  })

  it('turns every button and card motion off in the reduced-motion styles', () => {
    // Read from disk: tests run with css: false, so a ?raw import of CSS comes back empty (2026-11-13).
    const css = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf-8')
    const reduced = css.slice(css.lastIndexOf('@media (prefers-reduced-motion: reduce)'))
    for (const rule of ['.efs-btn-main .efs-arrow', '.reveal-shown [data-rise]', '.efs-btn-main:hover', '.efs-btn-lift:hover']) {
      expect(reduced, rule).toContain(rule)
    }
  })
})

describe('Homepage: try the demo school (owner, 2026-11-09, step c)', () => {
  const session = { accessToken: 'a', refreshToken: 'r', tokenType: 'Bearer', expiresIn: 900, user: {} } as unknown as Awaited<ReturnType<typeof authApi.demoSignIn>>

  it('offers Principal, Teacher and Parent, each saying what it shows, and nothing is saved', async () => {
    renderLanding()
    await userEvent.click(screen.getAllByRole('button', { name: 'Explore the demo school' })[0]!)
    const dialog = await screen.findByRole('dialog', { name: 'Explore the demo school' })
    expect(dialog).toHaveTextContent('Nothing you do is saved.')
    for (const role of ['Principal', 'Teacher', 'Parent']) {
      expect(within(dialog).getByRole('button', { name: `Open the demo school as ${role}` })).toBeInTheDocument()
    }
  })

  it('opens the parent portal as the demo parent', async () => {
    vi.mocked(authApi).demoSignIn.mockResolvedValue(session)
    const router = renderLanding()
    await userEvent.click(screen.getAllByRole('button', { name: 'Explore the demo school' })[0]!)
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Open the demo school as Parent' }))
    expect(vi.mocked(authApi).demoSignIn).toHaveBeenCalledWith('PARENT')
    expect(auth.acceptSession).toHaveBeenCalledWith(session)
    expect(await screen.findByText('Parent portal')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/portal')
  })

  it('opens the school home as the demo principal or teacher', async () => {
    vi.mocked(authApi).demoSignIn.mockResolvedValue(session)
    renderLanding()
    await userEvent.click(screen.getAllByRole('button', { name: 'Explore the demo school' })[0]!)
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Open the demo school as Teacher' }))
    expect(vi.mocked(authApi).demoSignIn).toHaveBeenCalledWith('TEACHER')
    expect(auth.acceptSession).toHaveBeenCalledWith(session)
  })

  it('says plainly when the demo is being prepared, or there were too many tries', async () => {
    vi.mocked(authApi).demoSignIn.mockRejectedValueOnce(new ApiError(503, 'RESOURCE_NOT_FOUND', 'x'))
    renderLanding()
    await userEvent.click(screen.getAllByRole('button', { name: 'Explore the demo school' })[0]!)
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Open the demo school as Principal' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('The demo school is being prepared. Please try again in a few minutes.')
    expect(auth.acceptSession).not.toHaveBeenCalled()

    vi.mocked(authApi).demoSignIn.mockRejectedValueOnce(new ApiError(429, 'RATE_LIMIT_EXCEEDED', 'x'))
    await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Open the demo school as Principal' }))
    expect(await screen.findByText('Too many tries from this connection. Please wait a minute and try again.')).toBeInTheDocument()
  })

  it('on a phone, the bottom bar puts "Explore demo" first and "Consultation" beside it', () => {
    renderLanding()
    const bar = screen.getByTestId('sticky-demo')
    const buttons = within(bar).getAllByRole('button', { hidden: true })
    expect(buttons.map((b) => b.textContent)).toEqual(['Explore demo', 'Consultation'])
    expect(buttons[0]).toHaveClass('efs-btn-main')
  })
})

describe('Homepage: pictures on a slow connection (owner, 2026-11-10)', () => {
  it('gives every picture a soft tint while it loads, and reserves its size, so there is never a blank hole', () => {
    renderLanding()
    const imgs = [...document.querySelectorAll<HTMLImageElement>('main img')]
    expect(imgs.length).toBeGreaterThan(10)
    for (const img of imgs) {
      expect(img.className, img.alt).toContain('efs-img-wait')
      expect(img.getAttribute('width'), img.alt).toBeTruthy()
      expect(img.getAttribute('height'), img.alt).toBeTruthy()
    }
  })

  it('tints the full-size view too', async () => {
    renderLanding()
    await userEvent.click(screen.getByRole('button', { name: 'Open “A receipt for every fee” larger' }))
    const dialog = await screen.findByRole('dialog', { name: 'A receipt for every fee' })
    expect(within(dialog).getByRole('img')).toHaveClass('efs-img-wait')
  })

  it('defines the tint for light and dark', () => {
    const css = readFileSync(resolve(process.cwd(), 'src/index.css'), 'utf-8')
    expect(css).toMatch(/\.efs-img-wait \{\s*background-color: var\(--color-brand-50\)/)
    expect(css).toMatch(/html\[data-theme="dark"\] \.efs-img-wait \{\s*background-color: var\(--color-navy-800\)/)
  })
})
