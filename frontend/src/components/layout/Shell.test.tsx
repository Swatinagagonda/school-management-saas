import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { Menu } from '@/components/ui/Menu'
import { Pagination } from '@/components/ui/Pagination'
import { locate, roleLabel } from './navigation'
import { Sidebar } from './Sidebar'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { schoolName: 'Green Valley', permissions: auth.permissions },
    can: (permission: string) => auth.permissions.includes(permission),
  }),
}))

beforeEach(() => {
  auth.permissions = ['invoice:read', 'fee:collect', 'student:read']
})

function renderSidebar(path: string) {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={[path]}>
        <Sidebar />
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return within(screen.getByRole('navigation', { name: 'Main' }))
}

describe('Sidebar', () => {
  it('marks exactly one item current, even where paths nest', () => {
    const nav = renderSidebar('/fees/invoices')
    // Invoices is a tab of Fee records.
    expect(nav.getByRole('link', { name: 'Fee records' })).toHaveAttribute('aria-current', 'page')
    expect(nav.getByRole('link', { name: 'Fee collection' })).not.toHaveAttribute('aria-current')
  })

  it('keeps a record page under its list', () => {
    const nav = renderSidebar('/students/abc')
    expect(nav.getByRole('link', { name: 'Students' })).toHaveAttribute('aria-current', 'page')
  })

  it('lists only what the caller may open, and always a dashboard', () => {
    const nav = renderSidebar('/')
    expect(nav.getByRole('link', { name: 'Dashboard' })).toHaveAttribute('aria-current', 'page')
    expect(nav.queryByRole('link', { name: 'Teachers & staff' })).not.toBeInTheDocument()
    expect(nav.queryByRole('link', { name: 'Income & expenses' })).not.toBeInTheDocument()
  })
})

describe('navigation helpers', () => {
  it('locates the longest matching entry', () => {
    expect(locate('/attendance/register')?.item.label).toBe('Monthly attendance')
    expect(locate('/attendance/register')?.parent.label).toBe('Attendance')
    expect(locate('/attendance/mark')?.item.label).toBe('Attendance')
    expect(locate('/fees/invoices/abc')).toMatchObject({ group: 'Fees', item: { label: 'Fee bills' }, parent: { label: 'Fee records' } })
    expect(locate('/nowhere')).toBeNull()
  })

  it('turns role codes into words', () => {
    expect(roleLabel(['SCHOOL_ADMIN'])).toBe('School admin')
    expect(roleLabel(['TEACHER', 'PARENT'])).toBe('Teacher · Parent')
  })
})

describe('Menu', () => {
  it('opens on click, moves with the keyboard, and closes on Escape back to its trigger', async () => {
    const onSelect = vi.fn()
    render(
      <MemoryRouter>
        <Menu
          label="Account"
          trigger="Me"
          items={[
            { kind: 'link', label: 'Change password', to: '/change-password' },
            { kind: 'button', label: 'Sign out', onSelect },
          ]}
        />
      </MemoryRouter>,
    )

    const trigger = screen.getByRole('button', { name: 'Account' })
    expect(trigger).toHaveAttribute('aria-expanded', 'false')
    await userEvent.click(trigger)
    expect(trigger).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getByRole('menuitem', { name: 'Change password' })).toHaveFocus()

    await userEvent.keyboard('{ArrowDown}')
    expect(screen.getByRole('menuitem', { name: 'Sign out' })).toHaveFocus()

    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
    expect(trigger).toHaveFocus()

    await userEvent.click(trigger)
    await userEvent.click(screen.getByRole('menuitem', { name: 'Sign out' }))
    expect(onSelect).toHaveBeenCalledTimes(1)
  })

  it('a set of choices: reached with the arrow keys, ticked when chosen, and the menu stays open to show it', async () => {
    const choose = vi.fn()
    function Choices() {
      const [picked, setPicked] = useState('Light')
      return (
        <Menu
          label="Account"
          trigger="Me"
          items={[
            { kind: 'link', label: 'Change password', to: '/change-password' },
            { kind: 'separator' },
            { kind: 'heading', label: 'Appearance' },
            ...['Light', 'Dark'].map((label) => ({
              kind: 'choice' as const, label, checked: picked === label, onSelect: () => { choose(label); setPicked(label) },
            })),
          ]}
        />
      )
    }
    render(<MemoryRouter><Choices /></MemoryRouter>)

    await userEvent.click(screen.getByRole('button', { name: 'Account' }))
    expect(screen.getByRole('menuitemradio', { name: 'Light' })).toHaveAttribute('aria-checked', 'true')
    // The heading is skipped: Change password, then Light, then Dark.
    await userEvent.keyboard('{ArrowDown}{ArrowDown}')
    const dark = screen.getByRole('menuitemradio', { name: 'Dark' })
    expect(dark).toHaveFocus()
    await userEvent.keyboard('{Enter}')
    expect(choose).toHaveBeenCalledWith('Dark')
    expect(dark).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByRole('menuitemradio', { name: 'Light' })).toHaveAttribute('aria-checked', 'false')
    expect(screen.getByRole('menu')).toBeInTheDocument()
    await userEvent.keyboard(' ')
    expect(choose).toHaveBeenCalledTimes(2)
  })
})

describe('Pagination', () => {
  it('says which records are showing and moves between pages', async () => {
    const onChange = vi.fn()
    render(
      <Pagination page={1} totalPages={3} totalElements={42} size={20} first={false} last={false} onChange={onChange} noun="students" />,
    )
    expect(screen.getByText(/Showing/)).toHaveTextContent('Showing 21–40 of 42 students')
    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(onChange).toHaveBeenCalledWith(2)
    await userEvent.click(screen.getByRole('button', { name: 'Previous' }))
    expect(onChange).toHaveBeenCalledWith(0)
  })
})
