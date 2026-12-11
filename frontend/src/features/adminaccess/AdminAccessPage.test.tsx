import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import type { AdminAccessAdmin, AdminAccessPage as PageData } from '@/api/endpoints/adminAccess'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { AdminAccessPage } from './AdminAccessPage'
import { noCampusWarning, splitName, summary } from './adminAccessText'

const api = vi.hoisted(() => ({ load: vi.fn(), save: vi.fn(), add: vi.fn(), signIn: vi.fn(), uploadPhoto: vi.fn(), resetPassword: vi.fn() }))
vi.mock('@/api/endpoints/adminAccess', () => ({ adminAccessApi: api }))
// These pages load slowly on a busy machine: a roomier limit than the default 5 seconds.
vi.setConfig({ testTimeout: 20_000 })
const toast = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => toast }))

const GROUPS: PageData['groups'] = [
  { id: 'GENERAL', label: 'General', choice: true, switches: [
    { id: 'DASHBOARD_FULL', label: 'Full school figures', description: 'The school\'s income and expenses.' },
    { id: 'DASHBOARD_SELF', label: 'Self collection', description: 'Only the fees this admin collected.' },
  ] },
  { id: 'FEES', label: 'Fees & money', choice: false, switches: [
    { id: 'FEES_VIEW', label: 'View fees', description: 'Fee bills.' },
    { id: 'FEES_COLLECT', label: 'Collect fees', description: 'Take fee payments.' },
  ] },
  { id: 'STAFF', label: 'Staff', choice: false, switches: [{ id: 'STAFF_RECORDS', label: 'Staff records', description: 'Staff.' }] },
  { id: 'SCHOOL', label: 'School', choice: false, switches: [{ id: 'AI', label: 'AI', description: 'AI settings.' }] },
]
const MEENA: AdminAccessAdmin = { id: 'a-1', name: 'Meena Rao', email: 'meena@school.test', phone: '9876543210', active: true, features: [], everything: false, photoUrl: null, campusId: null, campusName: null }
const RAVI: AdminAccessAdmin = {
  id: 'a-2', name: 'Ravi Kumar', email: 'ravi@school.test', phone: null, active: false, everything: true,
  features: ['FEES_VIEW', 'FEES_COLLECT', 'STAFF_RECORDS', 'AI'], photoUrl: null, campusId: null, campusName: null,
}

function page(admins: AdminAccessAdmin[]): PageData {
  return { admins, groups: GROUPS, campuses: [], wholeSchool: ['AI'], noCampus: { students: 0, staff: 0 } }
}

/** A school with branches (2026-12-01): two campuses, and some people with none. */
function branches(admins: AdminAccessAdmin[]): PageData {
  return {
    ...page(admins),
    campuses: [{ id: 'c-north', name: 'North' }, { id: 'c-south', name: 'South' }],
    noCampus: { students: 3, staff: 1 },
  }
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
  api.load.mockResolvedValue(page([MEENA, RAVI]))
})

describe('Admin access, like the video (2026-12-01)', () => {
  it('shows count boxes and a table of the admins with their sign-in and access', async () => {
    renderPage()
    const meena = (await screen.findByText('Meena Rao', {}, { timeout: 5000 })).closest('tr') as HTMLElement
    expect(within(meena).getByText('meena@school.test')).toBeInTheDocument()
    expect(within(meena).getByText('9876543210')).toBeInTheDocument()
    expect(within(meena).getByText('Only the basics')).toBeInTheDocument()
    expect(within(meena).getByRole('switch', { name: 'Sign-in for Meena Rao' })).toBeChecked()
    const ravi = screen.getByText('Ravi Kumar').closest('tr') as HTMLElement
    expect(within(ravi).getByText('Everything')).toBeInTheDocument()
    expect(within(ravi).getByRole('switch', { name: 'Sign-in for Ravi Kumar' })).not.toBeChecked()
    expect(screen.getByText('Admins').parentElement?.parentElement?.textContent).toContain('2')
    expect(screen.getByText('Can sign in').parentElement?.parentElement?.textContent).toContain('1')
  })

  it('the Permissions pop-up shows the switches in groups and saves what is chosen', async () => {
    const user = userEvent.setup()
    api.save.mockResolvedValue({ ...MEENA, features: ['FEES_COLLECT', 'AI'] })
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Permissions of Meena Rao' }, { timeout: 5000 }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText('Fees & money')).toBeInTheDocument()
    expect(within(dialog).getByText('School')).toBeInTheDocument()
    expect(within(dialog).getByText(/Always on: the dashboard/)).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Save' })).toBeDisabled()

    await user.click(within(dialog).getByRole('switch', { name: 'Collect fees' }))
    await user.click(within(dialog).getByRole('switch', { name: 'AI' }))
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))

    expect(api.save).toHaveBeenCalledWith('a-1', ['FEES_COLLECT', 'AI'], null)
    expect(toast.success).toHaveBeenCalledWith("Meena Rao's access is saved. It applies from their next page load.")
  })

  it('Dashboard details: one dropdown, No money figures for a new admin; choosing Self collection is sent alone', async () => {
    const user = userEvent.setup()
    api.save.mockResolvedValue({ ...MEENA, features: ['DASHBOARD_SELF'] })
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Permissions of Meena Rao' }, { timeout: 5000 }))
    const dialog = await screen.findByRole('dialog')
    const details = within(dialog).getByRole('combobox', { name: 'Dashboard details' })
    expect(details).toHaveValue('')
    expect(within(details).getAllByRole('option').map((o) => o.textContent))
      .toEqual(['No money figures', 'Full school figures', 'Self collection'])
    // Not two switches: the choices are not shown as switches.
    expect(within(dialog).queryByRole('switch', { name: 'Self collection' })).toBeNull()

    await user.selectOptions(details, 'DASHBOARD_FULL')
    await user.selectOptions(details, 'DASHBOARD_SELF')
    expect(within(dialog).getByText('Only the fees this admin collected.')).toBeInTheDocument()
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(api.save).toHaveBeenCalledWith('a-1', ['DASHBOARD_SELF'], null)
  })

  it('taking something away asks first, and nothing is sent if the principal says no', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Permissions of Ravi Kumar' }, { timeout: 5000 }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('switch', { name: 'AI' }))
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(await screen.findByText(/will no longer be able to use: AI/)).toBeInTheDocument()
    await user.click(screen.getAllByRole('button', { name: 'Cancel' }).at(-1)!)
    expect(api.save).not.toHaveBeenCalled()
  })

  it('switching sign-in off asks first, then sends it; on is sent straight away', async () => {
    const user = userEvent.setup()
    api.signIn.mockImplementation(async (id: string, on: boolean) => ({ ...(id === 'a-1' ? MEENA : RAVI), active: on }))
    renderPage()
    await user.click(await screen.findByRole('switch', { name: 'Sign-in for Meena Rao' }, { timeout: 5000 }))
    expect(await screen.findByText('Switch off sign-in for Meena Rao?')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Switch off' }))
    expect(api.signIn).toHaveBeenCalledWith('a-1', false)

    await user.click(screen.getByRole('switch', { name: 'Sign-in for Ravi Kumar' }))
    expect(api.signIn).toHaveBeenCalledWith('a-2', true)
    expect(toast.success).toHaveBeenCalledWith('Ravi Kumar can sign in now.')
  })

  it('Add admin: the form is sent, then their Permissions open; passwords must match', async () => {
    const user = userEvent.setup()
    const bilal: AdminAccessAdmin = { id: 'a-3', name: 'Bilal Office', email: 'office@school.test', phone: null, active: false, features: [], everything: false, photoUrl: null, campusId: null, campusName: null }
    api.add.mockResolvedValue(bilal)
    renderPage()
    await screen.findByText('Meena Rao', {}, { timeout: 5000 })
    await user.click(screen.getByRole('button', { name: 'Add admin' }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^Name/), 'Bilal Office')
    await user.type(within(dialog).getByLabelText(/^Email/), 'office@school.test')
    await user.type(within(dialog).getByLabelText(/^Password/), 'FirstPassword123')
    await user.type(within(dialog).getByLabelText(/Confirm password/), 'Different12345')
    await user.click(within(dialog).getByRole('button', { name: 'Add admin' }))
    expect(within(dialog).getByText('The two passwords are not the same.')).toBeInTheDocument()
    expect(api.add).not.toHaveBeenCalled()

    await user.clear(within(dialog).getByLabelText(/Confirm password/))
    await user.type(within(dialog).getByLabelText(/Confirm password/), 'FirstPassword123')
    await user.click(within(dialog).getByRole('button', { name: 'Add admin' }))
    expect(api.add).toHaveBeenCalledWith({ firstName: 'Bilal', lastName: 'Office', email: 'office@school.test', phone: '', password: 'FirstPassword123', campusId: null })
    // One campus only: no "Admin of" to choose.
    expect(screen.queryByText('Admin of')).toBeNull()
    expect(await screen.findByRole('dialog', { name: /Permissions of Bilal Office/ })).toBeInTheDocument()
    expect(screen.getByText(/Bilal Office cannot sign in yet/)).toBeInTheDocument()
  })

  it('Photo (optional): sent after the admin is added; a wrong kind of file is refused before anything is sent', async () => {
    const user = userEvent.setup({ applyAccept: false })
    const bilal: AdminAccessAdmin = { id: 'a-3', name: 'Bilal', email: 'b@school.test', phone: null, active: false, features: [], everything: false, photoUrl: null, campusId: null, campusName: null }
    api.add.mockResolvedValue(bilal)
    api.uploadPhoto.mockResolvedValue({ ...bilal, photoUrl: '/admin-access/a-3/photo?v=1' })
    renderPage()
    await screen.findByText('Meena Rao', {}, { timeout: 5000 })
    await user.click(screen.getByRole('button', { name: 'Add admin' }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^Name/), 'Bilal')
    await user.type(within(dialog).getByLabelText(/^Email/), 'b@school.test')
    await user.type(within(dialog).getByLabelText(/^Password/), 'FirstPassword123')
    await user.type(within(dialog).getByLabelText(/Confirm password/), 'FirstPassword123')

    await user.upload(within(dialog).getByLabelText(/^Photo/), new File(['x'], 'notes.pdf', { type: 'application/pdf' }))
    await user.click(within(dialog).getByRole('button', { name: 'Add admin' }))
    expect(within(dialog).getByText('The photo must be a PNG, JPEG or WebP, up to 2 MB.')).toBeInTheDocument()
    expect(api.add).not.toHaveBeenCalled()

    const picture = new File(['png'], 'bilal.png', { type: 'image/png' })
    await user.upload(within(dialog).getByLabelText(/^Photo/), picture)
    await user.click(within(dialog).getByRole('button', { name: 'Add admin' }))
    expect(api.add).toHaveBeenCalled()
    expect(api.uploadPhoto).toHaveBeenCalledWith('a-3', picture)
  })

  it('Admin of (branches): a column, a choice in Permissions; Settings and AI go off and grey; the no-campus warning', async () => {
    const user = userEvent.setup()
    api.load.mockResolvedValue(branches([MEENA, { ...RAVI, campusId: 'c-north', campusName: 'North' }]))
    api.save.mockResolvedValue({ ...RAVI, campusId: 'c-south', campusName: 'South' })
    renderPage()
    const ravi = (await screen.findByText('Ravi Kumar', {}, { timeout: 5000 })).closest('tr') as HTMLElement
    expect(within(ravi).getByText('North')).toBeInTheDocument()
    expect(within(screen.getByText('Meena Rao').closest('tr') as HTMLElement).getByText('All campuses')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Permissions of Meena Rao' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('switch', { name: 'AI' }))
    expect(within(dialog).getByRole('switch', { name: 'AI' })).toBeChecked()
    await user.selectOptions(within(dialog).getByRole('combobox', { name: 'Admin of' }), 'c-south')
    expect(within(dialog).getByRole('switch', { name: 'AI' })).not.toBeChecked()
    expect(within(dialog).getByRole('switch', { name: 'AI' })).toBeDisabled()
    expect(within(dialog).getByText(/3 students and 1 staff member have no campus/)).toBeInTheDocument()

    api.save.mockResolvedValue({ ...MEENA, campusId: 'c-south', campusName: 'South' })
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(api.save).toHaveBeenCalledWith('a-1', [], 'c-south')
  })

  it('Add admin with branches: Admin of is sent with the new admin', async () => {
    const user = userEvent.setup()
    api.load.mockResolvedValue(branches([MEENA]))
    api.add.mockResolvedValue({ ...MEENA, id: 'a-9', name: 'Branch Admin', campusId: 'c-north', campusName: 'North' })
    renderPage()
    await screen.findByText('Meena Rao', {}, { timeout: 5000 })
    await user.click(screen.getByRole('button', { name: 'Add admin' }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^Name/), 'Branch Admin')
    await user.type(within(dialog).getByLabelText(/^Email/), 'branch@school.test')
    await user.selectOptions(within(dialog).getByLabelText(/^Admin of/), 'c-north')
    expect(within(dialog).getByText(/3 students and 1 staff member have no campus/)).toBeInTheDocument()
    await user.type(within(dialog).getByLabelText(/^Password/), 'FirstPassword123')
    await user.type(within(dialog).getByLabelText(/Confirm password/), 'FirstPassword123')
    await user.click(within(dialog).getByRole('button', { name: 'Add admin' }))
    expect(api.add).toHaveBeenCalledWith(expect.objectContaining({ campusId: 'c-north' }))
  })

  it('the lock button resets a password: both must match, then it is sent and said plainly', async () => {
    const user = userEvent.setup()
    api.resetPassword.mockResolvedValue(MEENA)
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Reset password of Meena Rao' }, { timeout: 5000 }))
    const dialog = await screen.findByRole('dialog', { name: /Reset password of Meena Rao/ })
    await user.type(within(dialog).getByLabelText(/^New password/), 'BrandNewPass123')
    await user.type(within(dialog).getByLabelText(/Confirm password/), 'Different12345')
    await user.click(within(dialog).getByRole('button', { name: 'Reset password' }))
    expect(within(dialog).getByText('The two passwords are not the same.')).toBeInTheDocument()
    expect(api.resetPassword).not.toHaveBeenCalled()

    await user.clear(within(dialog).getByLabelText(/Confirm password/))
    await user.type(within(dialog).getByLabelText(/Confirm password/), 'BrandNewPass123')
    await user.click(within(dialog).getByRole('button', { name: 'Reset password' }))
    expect(api.resetPassword).toHaveBeenCalledWith('a-1', 'BrandNewPass123')
    expect(toast.success).toHaveBeenCalledWith("Meena Rao's password is reset. They change it at their next sign-in.")
  })

  it('the no-campus warning counts people in plain words', () => {
    expect(noCampusWarning({ students: 1, staff: 2 })).toMatch(/^1 student and 2 staff have no campus/)
  })

  it('a refusal from the server is shown in plain words', async () => {
    const user = userEvent.setup()
    api.save.mockRejectedValue(new ApiError(403, 'ACCESS_DENIED' as never, 'You do not have permission to do this.'))
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Permissions of Meena Rao' }, { timeout: 5000 }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('switch', { name: 'AI' }))
    await user.click(within(dialog).getByRole('button', { name: 'Save' }))
    expect(await within(dialog).findByText('You do not have permission to do this.')).toBeInTheDocument()
  })

  it('one Name field: the last word is the last name; one word is a first name only', () => {
    expect(splitName('  Bilal   Office ')).toEqual({ firstName: 'Bilal', lastName: 'Office' })
    expect(splitName('Mohammed Bilal Khan')).toEqual({ firstName: 'Mohammed Bilal', lastName: 'Khan' })
    expect(splitName('Bilal')).toEqual({ firstName: 'Bilal', lastName: '' })
  })

  it('summary says what an admin has in a few words', () => {
    expect(summary(MEENA, 20)).toBe('Only the basics')
    expect(summary({ ...MEENA, features: ['AI', 'FEES_VIEW'] }, 20)).toBe('2 of 20 permissions')
    expect(summary(RAVI, 20)).toBe('Everything')
  })
})

/* Owner, 2026-12-07: a red star on boxes that must be filled, and an eye on password boxes. */
describe('Add admin: required marks and the password eye', () => {
  it('stars on the boxes that must be filled, none on the optional ones, and the eye shows and hides the password', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByText('Meena Rao', {}, { timeout: 5000 })
    await user.click(screen.getByRole('button', { name: 'Add admin' }))
    const dialog = await screen.findByRole('dialog')
    for (const label of ['Name', 'Email', 'Type', 'Password', 'Confirm password']) {
      expect(within(dialog).getByText(label, { selector: 'span' }).textContent).toBe(`${label} *`)
    }
    expect(within(dialog).getByText('Phone', { selector: 'span' }).textContent).toBe('Phone (optional)')
    const password = within(dialog).getByLabelText(/^Password/, { selector: 'input' })
    expect(password).toHaveAttribute('type', 'password')
    await user.click(within(dialog).getByRole('button', { name: 'Show password' }))
    expect(password).toHaveAttribute('type', 'text')
    await user.click(within(dialog).getByRole('button', { name: 'Hide password' }))
    expect(password).toHaveAttribute('type', 'password')
  })
})

