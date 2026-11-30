import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { IdCardsPrintPage } from './IdCardsPrintPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/features/students/IdCards', () => ({
  SectionIdCardsDialog: () => <p>Choosing a class and section</p>,
  IdCardPreviewDialog: ({ target }: { target: { kind: string } }) => <p>Preview of {target.kind}</p>,
}))

function renderPage() {
  render(<MemoryRouter><IdCardsPrintPage /></MemoryRouter>)
}

beforeEach(() => {
  auth.permissions = ['id_card:bulk', 'staff:read']
})

describe('ID cards › Print (2026-11-30)', () => {
  it('prints a class and section of student cards, and every staff card', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.click(screen.getByRole('button', { name: 'Choose class and section' }))
    expect(screen.getByText('Choosing a class and section')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Staff ID cards' }))
    expect(screen.getByText('Preview of allStaff')).toBeInTheDocument()
  })

  it('shows no staff cards to someone who cannot read the staff list', () => {
    auth.permissions = ['id_card:bulk']
    renderPage()

    expect(screen.getByRole('button', { name: 'Choose class and section' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Staff ID cards' })).not.toBeInTheDocument()
  })
})
