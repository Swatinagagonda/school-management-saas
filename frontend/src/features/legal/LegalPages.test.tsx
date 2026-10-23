import { render, screen, within } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { PrivacyPage, TermsPage } from './LegalPages'

function renderAt(path: '/privacy' | '/terms') {
  const router = createMemoryRouter(
    [
      { path: '/', element: <p>Home</p> },
      { path: '/privacy', element: <PrivacyPage /> },
      { path: '/terms', element: <TermsPage /> },
    ],
    { initialEntries: [path] },
  )
  render(<RouterProvider router={router} />)
}

describe('Privacy notice (draft)', () => {
  it('says plainly that it is a draft for a lawyer to review, and is titled as a draft', () => {
    renderAt('/privacy')
    expect(screen.getByRole('note')).toHaveTextContent('Draft, to be reviewed by a lawyer.')
    expect(screen.getByRole('heading', { level: 1, name: 'Privacy notice' })).toBeInTheDocument()
    expect(document.title).toBe('Privacy notice (draft) · EasyFlowSchool')
  })

  it('covers children’s data under the DPDP Act: under 18, parental consent, no tracking or advertising', () => {
    renderAt('/privacy')
    expect(screen.getByText(/Digital Personal Data Protection Act, 2023/)).toBeInTheDocument()
    const section = screen.getByRole('heading', { name: 'Children’s data' }).closest('section') as HTMLElement
    expect(section).toHaveTextContent('DPDP Act treats everyone under 18 as a child')
    expect(section).toHaveTextContent('verifiable consent of a parent or lawful guardian')
    expect(section).toHaveTextContent('track or monitor children’s behaviour')
    expect(section).toHaveTextContent('show advertising')
  })

  it('names the school as Data Fiduciary and us as its Data Processor, and lists the rights and where to complain', () => {
    renderAt('/privacy')
    expect(screen.getByRole('heading', { name: 'Who is responsible' }).closest('section')).toHaveTextContent(
      /school.*Data Fiduciary.*Data Processor/s,
    )
    const rights = screen.getByRole('heading', { name: 'Your rights' }).closest('section') as HTMLElement
    for (const right of ['corrected', 'erased', 'withdraw consent', 'Data Protection Board of India']) {
      expect(rights).toHaveTextContent(right)
    }
  })

  it('leaves undecided facts in brackets rather than inventing them, backups included', () => {
    renderAt('/privacy')
    expect(screen.getByText(/\[Backups: describe once automated backups and a tested restore are in place\.\]/)).toBeInTheDocument()
    expect(screen.getByText(/\[Hosting provider and the country where data is stored\]/)).toBeInTheDocument()
  })

  it('links home and to the terms', () => {
    renderAt('/privacy')
    const nav = screen.getByRole('navigation', { name: 'Legal' })
    expect(within(nav).getByRole('link', { name: 'Home' })).toHaveAttribute('href', '/')
    expect(within(nav).getByRole('link', { name: 'Terms of use' })).toHaveAttribute('href', '/terms')
  })
})

describe('Terms of use (draft)', () => {
  it('is marked as a draft, and covers accounts, the school’s duties and acceptable use', () => {
    renderAt('/terms')
    expect(screen.getByRole('note')).toHaveTextContent('Draft, to be reviewed by a lawyer.')
    expect(screen.getByRole('heading', { level: 1, name: 'Terms of use' })).toBeInTheDocument()
    for (const heading of ['Accounts', 'The school’s responsibilities', 'Acceptable use', 'The school’s data', 'Law and disputes']) {
      expect(screen.getByRole('heading', { level: 2, name: heading })).toBeInTheDocument()
    }
    expect(screen.getByRole('link', { name: 'privacy notice' })).toHaveAttribute('href', '/privacy')
  })
})
