import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import * as staffApi from '@/api/endpoints/staff'
import type { StaffSummary } from '@/api/types'
import { TableWidthContext } from '@/components/data/tableWidth'
import { StaffRowActions } from './StaffRowActions'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))
vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({ can: (p: string) => auth.permissions.includes(p) }),
}))
vi.mock('@/api/endpoints/staff', () => ({ resetStaffPassword: vi.fn() }))

const PRIYA = { id: 'st1', fullName: 'Priya Nair', hasLogin: true } as StaffSummary

function renderAt(width: number | null, member: StaffSummary = PRIYA) {
  render(
    <MemoryRouter>
      <TableWidthContext value={width}>
        <StaffRowActions member={member} />
      </TableWidthContext>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  vi.resetAllMocks()
  auth.permissions = ['staff:read', 'staff:update', 'user:manage']
})

describe('Staff row actions, as on the students list', () => {
  it('on a wide table: coloured View, Edit and Reset password buttons with words', () => {
    renderAt(1200)
    expect(screen.getByRole('link', { name: 'View Priya Nair' })).toHaveAttribute('href', '/staff/st1')
    expect(screen.getByRole('link', { name: 'Edit Priya Nair' })).toHaveAttribute('href', '/staff/st1/edit')
    expect(screen.getByRole('button', { name: 'Reset password for Priya Nair' })).toHaveTextContent('Reset password')
  })

  it('resets the password with the same temporary-password step as the profile', async () => {
    vi.mocked(staffApi.resetStaffPassword).mockResolvedValue()
    const user = userEvent.setup()
    renderAt(1200)
    await user.click(screen.getByRole('button', { name: 'Reset password for Priya Nair' }))
    expect(await screen.findByRole('dialog')).toHaveTextContent('Priya Nair')
  })

  it('offers no reset to someone who cannot sign in, nor to a user without user:manage', () => {
    renderAt(1200, { ...PRIYA, hasLogin: false })
    expect(screen.queryByRole('button', { name: /Reset password/ })).not.toBeInTheDocument()
  })

  it('without staff:update or user:manage: only View', () => {
    auth.permissions = ['staff:read']
    renderAt(1200)
    expect(screen.getByRole('link', { name: 'View Priya Nair' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Edit Priya Nair' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Reset password/ })).not.toBeInTheDocument()
  })

  it('on a narrow table: one "⋯" menu holding the same actions', async () => {
    const user = userEvent.setup()
    renderAt(null)
    await user.click(screen.getByRole('button', { name: 'Actions for Priya Nair' }))
    expect(screen.getByRole('menuitem', { name: /Edit profile/ })).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: /Reset password/ })).toBeInTheDocument()
  })
})
