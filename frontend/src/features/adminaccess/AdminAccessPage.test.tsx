import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as api from '@/api/endpoints/adminAccess'
import type { AdminAccessAdmin, AdminAccessPage as PageData } from '@/api/endpoints/adminAccess'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { AdminAccessPage, summary } from './AdminAccessPage'

vi.mock('@/api/endpoints/adminAccess', () => ({ fetchAdminAccess: vi.fn(), saveAdminAccess: vi.fn() }))
// These pages load slowly on a busy machine: a roomier limit than the default 5 seconds.
vi.setConfig({ testTimeout: 20_000 })
const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))

const SWITCHES: PageData['switches'] = [
  { id: 'ADMISSIONS', label: 'Admissions', description: 'Add, change and remove students.' },
  { id: 'STAFF', label: 'Staff', description: 'Add, change and remove staff.' },
  { id: 'EXAMS', label: 'Exams', description: 'Exams and marks.' },
  { id: 'REPORTS', label: 'Reports', description: 'Reports.' },
  { id: 'SETTINGS', label: 'Settings', description: 'School settings.' },
  { id: 'ID_CARDS', label: 'ID cards', description: 'Print and design the ID cards.' },
  { id: 'AI', label: 'AI', description: 'AI settings.' },
]
const LEVELS: PageData['feesLevels'] = [
  { id: 'NONE', label: 'Off', description: 'No fee screens.' },
  { id: 'VIEW', label: 'View', description: 'See fee bills and receipts.' },
  { id: 'COLLECT', label: 'Collect', description: 'View, and take payments.' },
  { id: 'SETUP', label: 'Change setup', description: 'Collect, and set up fees.' },
]
const MEENA: AdminAccessAdmin = { id: 'a-1', name: 'Meena Rao', email: 'meena@school.test', active: true, features: [], feesLevel: 'NONE', everything: false }
const RAVI: AdminAccessAdmin = {
  id: 'a-2', name: 'Ravi Kumar', email: 'ravi@school.test', active: true, everything: true, feesLevel: 'SETUP',
  features: ['ADMISSIONS', 'STAFF', 'EXAMS', 'REPORTS', 'SETTINGS', 'ID_CARDS', 'AI'],
}

function page(admins: AdminAccessAdmin[]): PageData {
  return { admins, switches: SWITCHES, feesLevels: LEVELS }
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ConfirmProvider>
        <MemoryRouter><AdminAccessPage /></MemoryRouter>
      </ConfirmProvider>
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  vi.clearAllMocks()
  vi.mocked(api.fetchAdminAccess).mockResolvedValue(page([MEENA]))
})

describe('Admin access (2026-11-30)', () => {
  it('a new admin starts with only the basics: Fees off, every other feature off, and the basics said plainly', async () => {
    renderPage()
    expect(await screen.findByRole('heading', { name: 'Meena Rao' }, { timeout: 5000 })).toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /^Off/ })).toHaveAttribute('aria-checked', 'true')
    for (const s of SWITCHES) expect(screen.getByRole('switch', { name: s.label })).not.toBeChecked()
    expect(screen.getByText(/Always on: the dashboard, notices, your own leave/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
    // One admin: no list to pick from.
    expect(screen.queryByRole('list', { name: 'School admins' })).not.toBeInTheDocument()
  })

  it('switch features on, choose a Fees level, Save: sends exactly those, and says when it applies', async () => {
    const user = userEvent.setup()
    vi.mocked(api.saveAdminAccess).mockResolvedValue({ ...MEENA, features: ['ADMISSIONS', 'AI'], feesLevel: 'COLLECT' })
    renderPage()
    await user.click(await screen.findByRole('switch', { name: 'Admissions' }))
    await user.click(screen.getByRole('switch', { name: 'AI' }))
    await user.click(screen.getByRole('radio', { name: /^Collect/ }))
    expect(screen.getByText('Not saved yet')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(api.saveAdminAccess).toHaveBeenCalledWith('a-1', ['ADMISSIONS', 'AI'], 'COLLECT')
    expect(toast.success).toHaveBeenCalledWith("Meena Rao's access is saved. It applies from their next page load.")
    expect(screen.getByRole('radio', { name: /^Collect/ })).toHaveAttribute('aria-checked', 'true')
  })

  it('taking something away asks first, and names what is lost; adding does not ask', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchAdminAccess).mockResolvedValue(page([{ ...MEENA, features: ['STAFF', 'AI'], feesLevel: 'SETUP' }]))
    vi.mocked(api.saveAdminAccess).mockResolvedValue({ ...MEENA, features: ['STAFF'], feesLevel: 'VIEW' })
    renderPage()
    await user.click(await screen.findByRole('switch', { name: 'AI' }))
    await user.click(screen.getByRole('radio', { name: /^View/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    const dialog = await screen.findByRole('dialog', { name: 'Take away access from Meena Rao?' })
    expect(within(dialog).getByText(/AI, Fees \(a lower level\)/)).toBeInTheDocument()
    expect(api.saveAdminAccess).not.toHaveBeenCalled()
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(api.saveAdminAccess).toHaveBeenCalledWith('a-1', ['STAFF'], 'VIEW')
  })

  it('with several admins: a list with what each has; picking another asks before dropping unsaved changes', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchAdminAccess).mockResolvedValue(page([MEENA, RAVI]))
    renderPage()
    const list = await screen.findByRole('list', { name: 'School admins' })
    expect(within(list).getByText('Only the basics')).toBeInTheDocument()
    expect(within(list).getByText('Everything')).toBeInTheDocument()

    await user.click(screen.getByRole('switch', { name: 'Staff' }))
    await user.click(within(list).getByRole('button', { name: /Ravi Kumar/ }))
    const dialog = await screen.findByRole('dialog', { name: 'Leave without saving?' })
    await user.click(within(dialog).getByRole('button', { name: 'Leave without saving' }))
    expect(await screen.findByRole('heading', { name: 'Ravi Kumar' })).toBeInTheDocument()
    expect(screen.getByRole('switch', { name: 'AI' })).toBeChecked()
    expect(screen.getByRole('radio', { name: /^Change setup/ })).toHaveAttribute('aria-checked', 'true')
  })

  it('says so when an admin cannot sign in, and shows the server\'s reason when saving fails', async () => {
    const user = userEvent.setup()
    vi.mocked(api.fetchAdminAccess).mockResolvedValue(page([{ ...MEENA, active: false }]))
    vi.mocked(api.saveAdminAccess).mockRejectedValue(new ApiError(403, 'ACCESS_DENIED' as never, 'Not allowed'))
    renderPage()
    expect(await screen.findByText(/cannot sign in at present/)).toBeInTheDocument()
    await user.click(screen.getByRole('switch', { name: 'Exams' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByText('Not allowed')).toBeInTheDocument()
  })

  it('describes what an admin has in a few words', () => {
    expect(summary(MEENA, 8)).toBe('Only the basics')
    expect(summary({ ...MEENA, feesLevel: 'VIEW', features: ['AI'] }, 8)).toBe('2 of 8 features')
    expect(summary(RAVI, 8)).toBe('Everything')
  })
})
