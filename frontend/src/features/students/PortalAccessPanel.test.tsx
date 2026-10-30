import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { ReactNode } from 'react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/api/client'
import * as accountsApi from '@/api/endpoints/portalAccounts'
import * as studentsApi from '@/api/endpoints/students'
import type { PortalAccountsResponse, PortalAccountView, StudentDetail } from '@/api/types'
import { ConfirmProvider } from '@/components/ui/ConfirmProvider'
import { ToastProvider } from '@/components/ui/ToastProvider'
import { PortalAccessPanel } from './PortalAccessPanel'
import { StudentDetailPage } from './StudentDetailPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { roles: ['SCHOOL_ADMIN'], permissions: auth.permissions },
    can: (permission: string) => auth.permissions.includes(permission),
    hasRole: () => false,
  }),
}))

vi.mock('@/api/endpoints/portalAccounts', () => ({
  fetchPortalAccounts: vi.fn(),
  createGuardianAccount: vi.fn(),
  createStudentAccount: vi.fn(),
  setPortalAccess: vi.fn(),
  revokePortalAccount: vi.fn(),
  reinstatePortalAccount: vi.fn(),
  resetPortalPassword: vi.fn(),
}))

vi.mock('@/api/endpoints/students', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@/api/endpoints/students')>()),
  fetchStudent: vi.fn(),
}))

const api = vi.mocked(accountsApi)

function login(overrides: Partial<PortalAccountView> = {}): PortalAccountView {
  return {
    email: 'someone@school.test',
    enabled: true,
    mustChangePassword: false,
    alsoStaff: false,
    lastLoginAt: null,
    ...overrides,
  }
}

function accounts(overrides: Partial<PortalAccountsResponse> = {}): PortalAccountsResponse {
  return {
    studentId: 'student-1',
    studentName: 'Ayesha Khan',
    studentStatus: 'ACTIVE',
    account: null,
    guardians: [
      {
        guardianId: 'mother',
        fullName: 'Sara Khan',
        relationship: 'MOTHER',
        portalAccess: true,
        account: login({ email: 'sara@home.test' }),
      },
      {
        guardianId: 'father',
        fullName: 'Omar Khan',
        relationship: 'FATHER',
        portalAccess: false,
        account: null,
      },
    ],
    ...overrides,
  }
}

function providers(children: ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return (
    <QueryClientProvider client={client}>
      <ToastProvider>
        <ConfirmProvider>{children}</ConfirmProvider>
      </ToastProvider>
    </QueryClientProvider>
  )
}

function renderPanel() {
  return render(providers(<PortalAccessPanel studentId="student-1" />))
}

/** The list item for one person, found by their name. */
function row(name: string) {
  const item = screen.getByText(name).closest('li')
  if (!item) throw new Error(`no row for ${name}`)
  return within(item)
}

beforeEach(() => {
  vi.clearAllMocks()
  auth.permissions = ['student:read', 'student:update', 'portal:manage']
})

describe('Portal access status', () => {
  it('shows each login and whether each guardian can see the student', async () => {
    api.fetchPortalAccounts.mockResolvedValue(
      accounts({ account: login({ email: 'ayesha@school.test', mustChangePassword: true }) }),
    )

    renderPanel()

    await screen.findByText('Sara Khan')
    expect(api.fetchPortalAccounts).toHaveBeenCalledWith('student-1')

    expect(row('Ayesha Khan').getByText('Awaiting first sign-in')).toBeInTheDocument()
    expect(row('Ayesha Khan').getByText('ayesha@school.test')).toBeInTheDocument()

    expect(row('Sara Khan').getByText('Active')).toBeInTheDocument()
    expect(row('Sara Khan').getByRole('switch', { name: 'Sara Khan can see Ayesha Khan' }))
      .toHaveAttribute('aria-checked', 'true')

    expect(row('Omar Khan').getByText('No login')).toBeInTheDocument()
    expect(row('Omar Khan').getByRole('switch')).toHaveAttribute('aria-checked', 'false')
    expect(row('Omar Khan').getByRole('button', { name: 'Create portal login for Omar Khan' })).toBeInTheDocument()
  })

  it('marks a revoked login and offers to reinstate it', async () => {
    api.fetchPortalAccounts.mockResolvedValue(
      accounts({ account: login({ email: 'ayesha@school.test', enabled: false }) }),
    )
    api.reinstatePortalAccount.mockResolvedValue(login())

    renderPanel()

    await screen.findByText('Revoked')
    await userEvent.click(screen.getByRole('button', { name: 'Reinstate portal login for Ayesha Khan' }))

    await waitFor(() =>
      expect(api.reinstatePortalAccount).toHaveBeenCalledWith({ kind: 'student', id: 'student-1' }),
    )
    expect(await screen.findByText("Ayesha Khan's portal login reinstated.")).toBeInTheDocument()
    expect(api.fetchPortalAccounts).toHaveBeenCalledTimes(2)
  })

  it('offers no student login for someone who is not a current student', async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts({ studentStatus: 'GRADUATED' }))

    renderPanel()

    await screen.findByText(/Only a current student can use the portal/)
    expect(screen.queryByRole('button', { name: 'Create portal login for Ayesha Khan' })).not.toBeInTheDocument()
  })

  it("shows the server's refusal to load, with a retry", async () => {
    api.fetchPortalAccounts.mockRejectedValue(new ApiError(403, 'ACCESS_DENIED', 'You do not have permission'))

    renderPanel()

    expect(await screen.findByText('Could not load portal access')).toBeInTheDocument()
    expect(screen.getByText('You do not have permission')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})

describe('Switching access per child', () => {
  it('turns one guardian off for this student and shows the result', async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    api.setPortalAccess.mockResolvedValue(
      accounts({
        guardians: accounts().guardians.map((g) => (g.guardianId === 'mother' ? { ...g, portalAccess: false } : g)),
      }),
    )

    renderPanel()

    const toggle = await screen.findByRole('switch', { name: 'Sara Khan can see Ayesha Khan' })
    await userEvent.click(toggle)

    expect(api.setPortalAccess).toHaveBeenCalledWith('student-1', 'mother', false)
    await waitFor(() => expect(toggle).toHaveAttribute('aria-checked', 'false'))
    expect(await screen.findByText('Sara Khan can no longer see this student.')).toBeInTheDocument()
  })

  it('explains that access waits for a login', async () => {
    api.fetchPortalAccounts.mockResolvedValue(
      accounts({
        guardians: [{ guardianId: 'father', fullName: 'Omar Khan', relationship: 'FATHER', portalAccess: true, account: null }],
      }),
    )

    renderPanel()

    expect(await screen.findByText('Takes effect once they have a portal login.')).toBeInTheDocument()
  })
})

describe('Creating a login', () => {
  it('creates a new parent login with a generated temporary password', async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    api.createGuardianAccount.mockResolvedValue(login({ email: 'omar@home.test', mustChangePassword: true }))

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Create portal login for Omar Khan' }))
    const dialog = within(await screen.findByRole('dialog', { name: 'Portal login for Omar Khan' }))
    await userEvent.click(dialog.getByLabelText('With an email and a password'))
    await userEvent.type(dialog.getByLabelText(/^Sign-in email/), 'omar@home.test')
    await userEvent.click(dialog.getByRole('button', { name: 'Generate a password' }))
    await userEvent.click(screen.getByRole('button', { name: 'Create login' }))

    await waitFor(() => expect(api.createGuardianAccount).toHaveBeenCalledTimes(1))
    const [guardianId, payload] = api.createGuardianAccount.mock.calls[0] ?? []
    expect(guardianId).toBe('father')
    expect(payload).toEqual({ email: 'omar@home.test', initialPassword: expect.stringMatching(/^[A-Za-z2-9]{14}$/) })
    expect(await screen.findByText(/Portal login created for Omar Khan/)).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it("shares a teacher-parent's existing staff login, with no password", async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    api.createGuardianAccount.mockResolvedValue(login({ email: 'omar@school.test', alsoStaff: true }))

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Create portal login for Omar Khan' }))
    const dialog = within(await screen.findByRole('dialog'))
    await userEvent.click(dialog.getByLabelText(/Their existing staff login/))
    expect(dialog.queryByLabelText(/Temporary password/)).not.toBeInTheDocument()
    await userEvent.type(dialog.getByLabelText(/^Staff login email/), 'omar@school.test')
    await userEvent.click(screen.getByRole('button', { name: 'Create login' }))

    await waitFor(() =>
      expect(api.createGuardianAccount).toHaveBeenCalledWith('father', {
        email: 'omar@school.test',
        linkExistingAccount: true,
      }),
    )
  })

  it('creates a student login', async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    api.createStudentAccount.mockResolvedValue(login({ email: 'ayesha@school.test', mustChangePassword: true }))

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Create portal login for Ayesha Khan' }))
    const dialog = within(await screen.findByRole('dialog'))
    expect(dialog.queryByText('Their existing staff login')).not.toBeInTheDocument()
    await userEvent.click(dialog.getByLabelText('With an email and a password'))
    await userEvent.type(dialog.getByLabelText(/^Sign-in email/), 'ayesha@school.test')
    await userEvent.type(dialog.getByLabelText(/^Temporary password/), 'Temporary-12345')
    await userEvent.click(screen.getByRole('button', { name: 'Create login' }))

    await waitFor(() =>
      expect(api.createStudentAccount).toHaveBeenCalledWith('student-1', {
        email: 'ayesha@school.test',
        initialPassword: 'Temporary-12345',
      }),
    )
  })

  it('checks the form before asking the server', async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Create portal login for Omar Khan' }))
    const dialog = within(await screen.findByRole('dialog'))
    await userEvent.click(dialog.getByLabelText('With an email and a password'))
    await userEvent.type(dialog.getByLabelText(/^Temporary password/), 'short')
    await userEvent.click(screen.getByRole('button', { name: 'Create login' }))

    expect(await dialog.findByText('Email is required')).toBeInTheDocument()
    expect(dialog.getByText('Use at least 10 characters')).toBeInTheDocument()
    expect(api.createGuardianAccount).not.toHaveBeenCalled()
  })

  it("keeps the dialog open with the server's refusal", async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    api.createGuardianAccount.mockRejectedValue(
      new ApiError(409, 'DUPLICATE_RESOURCE', 'An account with this email already exists'),
    )

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Create portal login for Omar Khan' }))
    const dialog = within(await screen.findByRole('dialog'))
    await userEvent.click(dialog.getByLabelText('With an email and a password'))
    await userEvent.type(dialog.getByLabelText(/^Sign-in email/), 'taken@home.test')
    await userEvent.type(dialog.getByLabelText(/^Temporary password/), 'Temporary-12345')
    await userEvent.click(screen.getByRole('button', { name: 'Create login' }))

    expect(await dialog.findByRole('alert')).toHaveTextContent('An account with this email already exists')
    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })
})

describe('A login by phone', () => {
  it('is the first choice: no email, no password, just the request', async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    api.createGuardianAccount.mockResolvedValue(login({ email: null, phoneOnly: '+91 ******1111' }))

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Create portal login for Omar Khan' }))
    const dialog = within(await screen.findByRole('dialog', { name: 'Portal login for Omar Khan' }))
    expect(dialog.getByLabelText(/^With a code sent to their mobile/)).toBeChecked()
    expect(dialog.queryByLabelText(/^Sign-in email/)).not.toBeInTheDocument()
    expect(dialog.queryByLabelText(/^Temporary password/)).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Create login' }))

    await waitFor(() => expect(api.createGuardianAccount).toHaveBeenCalledWith('father', { phoneOnly: true }))
  })

  it('shows the number it signs in with, and offers no password reset', async () => {
    const data = accounts()
    data.guardians[0] = { ...data.guardians[0]!, account: login({ email: null, phoneOnly: '+91 ******1111' }) }
    api.fetchPortalAccounts.mockResolvedValue(data)

    renderPanel()

    const name = data.guardians[0]!.fullName
    expect(await screen.findByText('A code sent to +91 ******1111')).toBeInTheDocument()
    expect(screen.getByText('Signs in with')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: `Reset password for ${name}` })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: `Revoke portal login for ${name}` })).toBeInTheDocument()
  })
})

describe('Revoking a login', () => {
  it('asks first, then revokes the guardian login', async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    api.revokePortalAccount.mockResolvedValue(login({ enabled: false }))

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Revoke portal login for Sara Khan' }))
    const dialog = within(await screen.findByRole('dialog', { name: "Revoke Sara Khan's portal login?" }))
    await userEvent.click(dialog.getByRole('button', { name: 'Revoke login' }))

    await waitFor(() => expect(api.revokePortalAccount).toHaveBeenCalledWith({ kind: 'guardian', id: 'mother' }))
  })

  it('does nothing when the administrator cancels', async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Revoke portal login for Sara Khan' }))
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Cancel' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(api.revokePortalAccount).not.toHaveBeenCalled()
  })

  it('says a shared staff login keeps its staff access', async () => {
    api.fetchPortalAccounts.mockResolvedValue(
      accounts({
        guardians: [
          { guardianId: 'mother', fullName: 'Sara Khan', relationship: 'MOTHER', portalAccess: true,
            account: login({ alsoStaff: true }) },
        ],
      }),
    )

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Revoke portal login for Sara Khan' }))
    expect(await screen.findByText(/their staff access is kept/)).toBeInTheDocument()
  })
})

describe('Resetting a password', () => {
  it("sets a temporary password for a parent's login", async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    api.resetPortalPassword.mockResolvedValue()

    renderPanel()

    await userEvent.click(await screen.findByRole('button', { name: 'Reset password for Sara Khan' }))
    const dialog = within(await screen.findByRole('dialog', { name: 'Reset password for Sara Khan' }))
    await userEvent.type(dialog.getByLabelText(/^Temporary password/), 'OfficeTemp123456')
    await userEvent.click(screen.getByRole('button', { name: 'Reset password' }))

    expect(await screen.findByRole('dialog', { name: 'Temporary password set' })).toBeInTheDocument()
    expect(api.resetPortalPassword).toHaveBeenCalledWith({ kind: 'guardian', id: 'mother' }, 'OfficeTemp123456')
  })

  it('is not offered for a guardian without a login', async () => {
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    renderPanel()
    await screen.findByText('Omar Khan')
    expect(screen.queryByRole('button', { name: 'Reset password for Omar Khan' })).not.toBeInTheDocument()
  })
})

describe('On the student page', () => {
  function renderStudentPage() {
    vi.mocked(studentsApi).fetchStudent.mockResolvedValue({
      id: 'student-1',
      fullName: 'Ayesha Khan',
      admissionNumber: 'ADM-001',
      age: 11,
      campusName: null,
      status: 'ACTIVE',
      gender: 'FEMALE',
      guardians: [],
      createdAt: '2026-01-01T00:00:00Z',
      updatedAt: '2026-01-01T00:00:00Z',
    } as unknown as StudentDetail)
    api.fetchPortalAccounts.mockResolvedValue(accounts())
    const router = createMemoryRouter([{ path: '/students/:id', element: <StudentDetailPage /> }], {
      initialEntries: ['/students/student-1'],
    })
    render(providers(<RouterProvider router={router} />))
  }

  it('shows the panel to an administrator with portal:manage', async () => {
    renderStudentPage()
    expect(await screen.findByRole('heading', { name: 'Portal access' })).toBeInTheDocument()
  })

  it('hides it, and never asks, without portal:manage', async () => {
    auth.permissions = ['student:read', 'student:update']
    renderStudentPage()
    await screen.findByRole('heading', { name: 'Guardians' })
    expect(screen.queryByRole('heading', { name: 'Portal access' })).not.toBeInTheDocument()
    expect(api.fetchPortalAccounts).not.toHaveBeenCalled()
  })
})
