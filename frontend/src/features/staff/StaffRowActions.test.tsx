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
  it('Edit as a button with its word, and Reset password in More; no View (the row opens the profile)', async () => {
    const user = userEvent.setup()
    renderAt(1200)
    const edit = screen.getByRole('link', { name: 'Edit Priya Nair' })
    expect(edit).toHaveAttribute('href', '/staff/st1/edit')
    expect(edit).toHaveTextContent('Edit')
    expect(screen.queryByRole('link', { name: /^View/ })).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'More actions for Priya Nair' }))
    expect(screen.getAllByRole('menuitem').map((item) => item.textContent)).toEqual(['Reset password'])
  })

  it('resets the password with the same temporary-password step as the profile', async () => {
    vi.mocked(staffApi.resetStaffPassword).mockResolvedValue()
    const user = userEvent.setup()
    renderAt(1200)
    await user.click(screen.getByRole('button', { name: 'More actions for Priya Nair' }))
    await user.click(screen.getByRole('menuitem', { name: 'Reset password' }))
    expect(await screen.findByRole('dialog')).toHaveTextContent('Priya Nair')
  })

  it('offers no reset to someone who cannot sign in: just Edit, and no empty More', () => {
    renderAt(1200, { ...PRIYA, hasLogin: false })
    expect(screen.getByRole('link', { name: 'Edit Priya Nair' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /More actions/ })).not.toBeInTheDocument()
  })

  it('without staff:update or user:manage: nothing on the row (the row still opens the profile)', () => {
    auth.permissions = ['staff:read']
    renderAt(1200)
    expect(screen.queryByRole('link')).not.toBeInTheDocument()
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('the same at every table width', () => {
    for (const width of [null, 600, 1600]) {
      const { unmount } = render(
        <MemoryRouter>
          <TableWidthContext value={width}><StaffRowActions member={PRIYA} /></TableWidthContext>
        </MemoryRouter>,
      )
      expect(screen.getByRole('link', { name: 'Edit Priya Nair' })).toHaveTextContent('Edit')
      expect(screen.getByRole('button', { name: 'More actions for Priya Nair' })).toHaveTextContent('More')
      unmount()
    }
  })
})
