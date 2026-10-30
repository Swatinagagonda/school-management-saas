import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import * as academicsApi from '@/api/endpoints/academics'
import * as reportsApi from '@/api/endpoints/reports'
import * as pdfsApi from '@/api/endpoints/studentPdfs'
import * as portalApi from '@/api/endpoints/portalAccounts'
import * as studentsApi from '@/api/endpoints/students'
import type { PageResponse, PortalAccountsResponse, StudentSummary } from '@/api/types'
import { StudentsListPage } from './StudentsListPage'

const auth = vi.hoisted(() => ({ permissions: [] as string[] }))

vi.mock('@/features/auth/AuthProvider', () => ({
  useAuth: () => ({
    user: { id: 'u-1', permissions: auth.permissions },
    can: (p: string) => auth.permissions.includes(p),
  }),
}))
vi.mock('@/api/endpoints/students', () => ({ fetchStudents: vi.fn() }))
vi.mock('@/api/endpoints/academics', () => ({ fetchClasses: vi.fn() }))
vi.mock('@/api/endpoints/schoolAdmin', () => ({ fetchCampuses: vi.fn() }))
vi.mock('@/components/ui/ToastProvider', () => ({ useToast: () => ({ error: vi.fn(), success: vi.fn() }) }))
vi.mock('@/api/endpoints/portalAccounts', () => ({ fetchPortalAccounts: vi.fn(), resetPortalPassword: vi.fn() }))
vi.mock('@/api/endpoints/studentPdfs', () => ({
  fetchStudentIdCard: vi.fn(),
  fetchStudentIdCardPreview: vi.fn(),
  fetchSectionIdCards: vi.fn(),
  fetchSectionIdCardsPreview: vi.fn(),
  downloadAdmissionReceipt: vi.fn(),
}))
vi.mock('@/api/endpoints/reports', () => ({ saveBlob: vi.fn() }))

const asha: StudentSummary = {
  id: 'st-1', admissionNumber: 'ADM-2026-0001', firstName: 'Asha', lastName: 'Rao', fullName: 'Asha Rao',
  gender: 'FEMALE', dateOfBirth: '2016-01-01', age: 10, status: 'ACTIVE', campusName: undefined,
  primaryGuardianName: 'Lata Rao', primaryGuardianPhone: '+919845000001', className: 'Grade 5', sectionName: 'A',
  photoUrl: undefined,
}

const page: PageResponse<StudentSummary> = {
  content: [asha], page: 0, size: 25, totalElements: 1, totalPages: 1, first: true, last: true,
}

const accounts: PortalAccountsResponse = {
  studentId: 'st-1',
  studentName: 'Asha Rao',
  studentStatus: 'ACTIVE',
  account: { email: 'asha@school.test', enabled: true, mustChangePassword: false, alsoStaff: false, lastLoginAt: null },
  guardians: [
    {
      guardianId: 'g-1', fullName: 'Lata Rao', relationship: 'MOTHER', portalAccess: true,
      account: { email: 'lata@home.test', enabled: true, mustChangePassword: false, alsoStaff: false, lastLoginAt: null },
    },
    { guardianId: 'g-2', fullName: 'Mohan Rao', relationship: 'FATHER', portalAccess: false, account: null },
  ],
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <StudentsListPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const lastSort = () => vi.mocked(studentsApi.fetchStudents).mock.lastCall![0].sort

/** As if the table's box were this wide (jsdom lays nothing out, so 0 otherwise: the menu). */
function tableWidth(px: number) {
  vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(px)
}
afterEach(() => vi.restoreAllMocks())

/** The student's row in the table. */
const ashaRow = async () => (await screen.findAllByRole('row')).find((r) => within(r).queryByText('Asha Rao'))!

beforeEach(() => {
  vi.clearAllMocks()
  auth.permissions = ['student:read', 'student:update', 'portal:manage', 'academics:read']
  vi.mocked(studentsApi.fetchStudents).mockResolvedValue(page)
  vi.mocked(academicsApi.fetchClasses).mockResolvedValue([])
})

describe('StudentsListPage', () => {
  it('sorts by name first, and by a header once clicked, then the other way', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findAllByText('Asha Rao')

    expect(lastSort()).toBe('name,asc')
    expect(screen.getByRole('columnheader', { name: /Student/ })).toHaveAttribute('aria-sort', 'ascending')

    await user.click(screen.getByRole('button', { name: /^Class/ }))
    expect(lastSort()).toBe('class,asc')
    expect(screen.getByRole('columnheader', { name: /Class/ })).toHaveAttribute('aria-sort', 'ascending')
    expect(screen.getByRole('columnheader', { name: /Student/ })).toHaveAttribute('aria-sort', 'none')

    await user.click(screen.getByRole('button', { name: /^Class/ }))
    expect(lastSort()).toBe('class,desc')

    // Youngest first is the latest date of birth first.
    await user.click(screen.getByRole('button', { name: /^Age/ }))
    expect(lastSort()).toBe('dateOfBirth,desc')
    await user.click(screen.getByRole('button', { name: /^Admission no\./ }))
    expect(lastSort()).toBe('admissionNumber,asc')

    // Status and guardian are not sortable.
    expect(screen.queryByRole('button', { name: /^Status/ })).not.toBeInTheDocument()
  })

  it('shows the status under the name and one Actions icon button in its own last column', async () => {
    renderPage()
    const row = (await screen.findAllByRole('row')).find((r) => within(r).queryByText('Asha Rao'))!

    // No Status column; an Actions column last; the guardian column gives way when the table is narrow...
    expect(screen.queryByRole('columnheader', { name: 'Status' })).not.toBeInTheDocument()
    const headers = screen.getAllByRole('columnheader')
    expect(headers).toHaveLength(6)
    expect(headers.at(-1)).toHaveTextContent('Actions')
    expect(screen.getByRole('columnheader', { name: 'Primary guardian' })).toHaveClass('hidden', '@4xl:table-cell')
    // ...and the parent shows under the name only then.
    expect(within(row).getByText('Lata Rao · +91 98450 00001')).toHaveClass('@4xl:hidden')

    // The status sits in the name cell; the one button sits in the last cell, an icon with a tooltip.
    const cells = within(row).getAllByRole('cell')
    expect(within(cells[0]!).getByText('Active')).toBeInTheDocument()
    expect(within(row).getAllByRole('button', { name: /^Actions for/ })).toHaveLength(1)
    const actions = within(cells.at(-1)!).getByRole('button', { name: 'Actions for Asha Rao' })
    expect(actions).toHaveAttribute('title', 'Actions')
    expect(actions).toHaveTextContent('')
  })

  it('keeps Admission no., Class, Age and Actions narrow, Age beside Class, and the cells light', async () => {
    renderPage()
    await screen.findAllByRole('row')
    const header = (name: RegExp) => screen.getByRole('columnheader', { name })

    // Their own widths on a wide table; Student and Primary guardian take the rest.
    const width = (h: HTMLElement) => h.style.getPropertyValue('--col-w')
    expect(width(header(/Admission no\./))).toBe('170px')
    expect(width(header(/Class/))).toBe('110px')
    expect(width(header(/Age/))).toBe('56px')
    expect(width(header(/Actions/))).toBe('56px')
    expect(width(header(/Student/))).toBe('')
    expect(width(header(/Primary guardian/))).toBe('')
    expect(header(/Class/)).toHaveClass('@4xl:w-(--col-w)')

    // Age is under its header, on the left, not at the far edge.
    expect(header(/Age/)).toHaveClass('text-left')
    const asha = (await screen.findAllByRole('row')).find((r) => within(r).queryByText('Asha Rao'))!
    const ageCell = within(asha).getAllByRole('cell')[3]!
    expect(ageCell).toHaveClass('text-left')
    expect(ageCell).not.toHaveClass('text-right')

    // Slightly less space either side of every cell on a wide table.
    expect(header(/Student/)).toHaveClass('@5xl:px-4!')
    expect(ageCell).toHaveClass('@5xl:px-4!')
  })

  it('offers view, edit, the ID card and reset in the row menu to an administrator', async () => {
    const user = userEvent.setup()
    renderPage()

    const actions = await screen.findByRole('button', { name: 'Actions for Asha Rao' })
    await user.click(actions)
    const menu = screen.getByRole('menu', { name: 'Actions for Asha Rao' })
    expect(within(menu).getByRole('menuitem', { name: /View profile/ })).toHaveAttribute('href', '/students/st-1')
    expect(within(menu).getByRole('menuitem', { name: /Edit/ })).toHaveAttribute('href', '/students/st-1/edit')
    expect(within(menu).getByRole('menuitem', { name: /Reset portal password/ })).toBeInTheDocument()
    expect(within(menu).getByRole('menuitem', { name: /ID card/ })).toBeInTheDocument()
  })

  it('offers View profile and the ID card to someone who can only read students', async () => {
    auth.permissions = ['student:read']
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Actions for Asha Rao' }))
    expect(screen.getAllByRole('menuitem').map((item) => item.textContent)).toEqual(['View profile', 'ID card'])
  })

  it("resets a parent's portal password from the row", async () => {
    vi.mocked(portalApi.fetchPortalAccounts).mockResolvedValue(accounts)
    vi.mocked(portalApi.resetPortalPassword).mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Actions for Asha Rao' }))
    await user.click(screen.getByRole('menuitem', { name: /Reset portal password/ }))

    const dialog = await screen.findByRole('dialog', { name: 'Reset a portal password' })
    // The student's and the mother's logins; the father has none.
    expect(within(dialog).getByText('asha@school.test')).toBeInTheDocument()
    expect(within(dialog).getByText('lata@home.test')).toBeInTheDocument()
    expect(within(dialog).queryByText(/Mohan/)).not.toBeInTheDocument()

    await user.click(within(dialog).getByRole('button', { name: 'Reset password for Lata Rao' }))
    const reset = await screen.findByRole('dialog')
    await user.type(within(reset).getByLabelText(/Temporary password/), 'Temporary-Pass-2026')
    await user.click(within(reset).getByRole('button', { name: /Reset password/ }))

    expect(portalApi.resetPortalPassword).toHaveBeenCalledWith({ kind: 'guardian', id: 'g-1' }, 'Temporary-Pass-2026')
  })

  it('shows View, Edit, ID card and Reset password as coloured buttons with words on a wide table, and nothing else', async () => {
    tableWidth(1175)
    vi.mocked(portalApi.fetchPortalAccounts).mockResolvedValue(accounts)
    const user = userEvent.setup()
    renderPage()
    const row = await ashaRow()
    const cell = within(row).getAllByRole('cell').at(-1)!

    const view = within(cell).getByRole('link', { name: 'View Asha Rao' })
    const edit = within(cell).getByRole('link', { name: 'Edit Asha Rao' })
    const reset = within(cell).getByRole('button', { name: 'Reset portal password for Asha Rao' })
    expect(view).toHaveTextContent('View')
    expect(view).toHaveAttribute('href', '/students/st-1')
    expect(view).toHaveClass('bg-brand-50', 'text-brand-700')
    expect(edit).toHaveTextContent('Edit')
    expect(edit).toHaveAttribute('href', '/students/st-1/edit')
    expect(edit).toHaveClass('bg-success-50', 'text-success-700')
    expect(reset).toHaveTextContent('Reset password')
    expect(reset).toHaveClass('bg-warning-50', 'text-warning-700')
    expect(within(cell).getByRole('button', { name: 'ID card for Asha Rao' })).toHaveTextContent('ID card')
    // One set only: no menu, and no hidden icon copies.
    expect(within(cell).queryByRole('button', { name: /^Actions for/ })).not.toBeInTheDocument()
    expect(within(cell).getAllByRole('link')).toHaveLength(2)
    expect(within(cell).getAllByRole('button')).toHaveLength(2)

    // Reset opens the same dialog as the menu did.
    await user.click(reset)
    expect(await screen.findByRole('dialog', { name: 'Reset a portal password' })).toHaveTextContent('lata@home.test')
  })

  it('shows them as small coloured icons with tooltips on a medium table', async () => {
    tableWidth(1174)
    renderPage()
    const cell = within(await ashaRow()).getAllByRole('cell').at(-1)!

    const view = within(cell).getByRole('link', { name: 'View Asha Rao' })
    expect(view).toHaveAttribute('title', 'View')
    expect(view).toHaveTextContent('')
    expect(view.querySelector('svg')).not.toBeNull()
    expect(within(cell).getByRole('link', { name: 'Edit Asha Rao' })).toHaveAttribute('title', 'Edit')
    const reset = within(cell).getByRole('button', { name: 'Reset portal password for Asha Rao' })
    expect(reset).toHaveAttribute('title', 'Reset password')
    expect(reset).toHaveClass('bg-warning-50')
    expect(within(cell).getByRole('button', { name: 'ID card for Asha Rao' })).toHaveAttribute('title', 'ID card')
    expect(within(cell).queryByRole('button', { name: /^Actions for/ })).not.toBeInTheDocument()
    expect(within(cell).getAllByRole('link')).toHaveLength(2)
    expect(within(cell).getAllByRole('button')).toHaveLength(2)
  })

  it('keeps the one "⋯" menu on a narrow table', async () => {
    tableWidth(714)
    renderPage()
    const cell = within(await ashaRow()).getAllByRole('cell').at(-1)!
    expect(within(cell).getByRole('button', { name: 'Actions for Asha Rao' })).toBeInTheDocument()
    expect(within(cell).queryByRole('link')).not.toBeInTheDocument()
    expect(within(cell).getAllByRole('button')).toHaveLength(1)
  })

  it('shows only View and the ID card as buttons to someone who can only read students', async () => {
    tableWidth(1200)
    auth.permissions = ['student:read']
    renderPage()
    const cell = within(await ashaRow()).getAllByRole('cell').at(-1)!
    expect(within(cell).getByRole('link', { name: 'View Asha Rao' })).toBeInTheDocument()
    expect(within(cell).queryByRole('link', { name: 'Edit Asha Rao' })).not.toBeInTheDocument()
    expect(within(cell).getAllByRole('button').map((b) => b.getAttribute('aria-label'))).toEqual(['ID card for Asha Rao'])
  })

  it('says so when nobody has a portal login yet', async () => {
    vi.mocked(portalApi.fetchPortalAccounts).mockResolvedValue({
      ...accounts,
      account: null,
      guardians: [{ ...accounts.guardians[1]! }],
    })
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Actions for Asha Rao' }))
    await user.click(screen.getByRole('menuitem', { name: /Reset portal password/ }))

    expect(await screen.findByText('No portal logins yet')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: "student's profile" })).toHaveAttribute('href', '/students/st-1')
  })

  it('the row\'s ID card opens the preview, with Download PDF', async () => {
    vi.mocked(pdfsApi.fetchStudentIdCardPreview).mockResolvedValue({ image: 'data:image/png;base64,AAAA', cards: 1, pages: 1, logo: 'OK' })
    const pdf = new Blob(['%PDF'])
    vi.mocked(pdfsApi.fetchStudentIdCard).mockResolvedValue({ blob: pdf, fileName: 'id-card-ADM-1.pdf' })
    tableWidth(1200)
    const user = userEvent.setup()
    renderPage()
    const cell = within(await ashaRow()).getAllByRole('cell').at(-1)!
    await user.click(within(cell).getByRole('button', { name: 'ID card for Asha Rao' }))

    const dialog = within(await screen.findByRole('dialog', { name: 'ID card for Asha Rao' }))
    expect(await dialog.findByRole('img', { name: 'ID card for Asha Rao' })).toBeInTheDocument()
    expect(pdfsApi.fetchStudentIdCardPreview).toHaveBeenCalledWith('st-1')
    expect(pdfsApi.fetchStudentIdCard).not.toHaveBeenCalled()
    await user.click(dialog.getByRole('button', { name: 'Download PDF' }))
    await vi.waitFor(() => expect(reportsApi.saveBlob).toHaveBeenCalledWith(pdf, 'id-card-ADM-1.pdf'))
  }, 20_000)

  it('no ID card for a student who has left', async () => {
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue({ ...page, content: [{ ...asha, status: 'WITHDRAWN' }] })
    tableWidth(1200)
    renderPage()
    const cell = within(await ashaRow()).getAllByRole('cell').at(-1)!
    expect(within(cell).queryByRole('button', { name: 'ID card for Asha Rao' })).not.toBeInTheDocument()
  })

  it("a whole section's ID cards: the button for the office and the principal, the section chosen, then the PDF", async () => {
    auth.permissions = ['student:read', 'academics:read', 'id_card:bulk']
    vi.mocked(academicsApi.fetchClasses).mockResolvedValue([{
      id: 'c5', name: 'Grade 5', numericLevel: 5, displayOrder: 5, campusId: null, campusName: null, totalStudents: 30,
      sections: [{ id: 'sec-a', name: 'A', displayName: 'Grade 5 - A', classId: 'c5', className: 'Grade 5' } as never],
    }])
    vi.mocked(pdfsApi.fetchSectionIdCardsPreview).mockResolvedValue({ image: 'data:image/png;base64,AAAA', cards: 10, pages: 2, logo: 'OK' })
    vi.mocked(pdfsApi.fetchSectionIdCards).mockResolvedValue({ blob: new Blob(['%PDF']), fileName: 'id-cards-Grade-5-A.pdf' })
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'ID cards' }))
    const choose = within(await screen.findByRole('dialog', { name: 'ID cards for a section' }))
    const show = choose.getByRole('button', { name: 'Show cards' })
    expect(show).toBeDisabled()
    await user.selectOptions(choose.getByLabelText('Class'), 'c5')
    await user.selectOptions(choose.getByLabelText('Section'), 'sec-a')
    await user.click(show)

    const preview = within(await screen.findByRole('dialog', { name: 'ID cards for Grade 5 A' }))
    expect(await preview.findByRole('img', { name: 'First page of the ID cards for Grade 5 A' })).toBeInTheDocument()
    expect(preview.getByText(/10 cards on 2 A4 pages\. Page 1 shown\./)).toBeInTheDocument()
    expect(pdfsApi.fetchSectionIdCardsPreview).toHaveBeenCalledWith('sec-a')
    await user.click(preview.getByRole('button', { name: 'Download PDF' }))
    await vi.waitFor(() => expect(reportsApi.saveBlob).toHaveBeenCalledWith(expect.any(Blob), 'id-cards-Grade-5-A.pdf'))

    // Back to choosing.
    await user.click(preview.getByRole('button', { name: 'Change section' }))
    expect(await screen.findByRole('dialog', { name: 'ID cards for a section' })).toBeInTheDocument()
  }, 20_000)

  it('no section ID cards button for a teacher', async () => {
    auth.permissions = ['student:read', 'academics:read']
    renderPage()
    await ashaRow()
    expect(screen.queryByRole('button', { name: 'ID cards' })).not.toBeInTheDocument()
  })
})
