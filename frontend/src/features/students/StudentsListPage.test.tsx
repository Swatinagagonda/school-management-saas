import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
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

  it('shows the status under the name, and Edit and More in their own last column', async () => {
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

    // The status sits in the name cell; Edit, with its word, and More sit in the last cell.
    const cells = within(row).getAllByRole('cell')
    expect(within(cells[0]!).getByText('Active')).toBeInTheDocument()
    const last = within(cells.at(-1)!)
    expect(last.getByRole('link', { name: 'Edit Asha Rao' })).toHaveTextContent('Edit')
    expect(last.getByRole('button', { name: 'More actions for Asha Rao' })).toHaveTextContent('More')
    // No View button: the row opens the profile, and the name is the link for the keyboard.
    expect(last.queryByRole('link', { name: /^View/ })).not.toBeInTheDocument()
    expect(within(cells[0]!).getByRole('link', { name: 'Asha Rao' })).toHaveAttribute('href', '/students/st-1')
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

  it('Edit on the row, and the ID card and reset in More, for an administrator', async () => {
    const user = userEvent.setup()
    renderPage()
    const cell = within(within(await ashaRow()).getAllByRole('cell').at(-1)!)

    const edit = cell.getByRole('link', { name: 'Edit Asha Rao' })
    expect(edit).toHaveAttribute('href', '/students/st-1/edit')
    expect(edit).toHaveClass('bg-success-50', 'text-success-700')
    await user.click(cell.getByRole('button', { name: 'More actions for Asha Rao' }))
    const menu = screen.getByRole('menu', { name: 'More actions for Asha Rao' })
    expect(within(menu).getAllByRole('menuitem').map((item) => item.textContent)).toEqual(['ID card', 'Reset portal password'])
  })

  it('someone who can only read students: no Edit, and the ID card in More', async () => {
    auth.permissions = ['student:read']
    const user = userEvent.setup()
    renderPage()
    const cell = within(within(await ashaRow()).getAllByRole('cell').at(-1)!)

    expect(cell.queryByRole('link', { name: 'Edit Asha Rao' })).not.toBeInTheDocument()
    await user.click(cell.getByRole('button', { name: 'More actions for Asha Rao' }))
    expect(screen.getAllByRole('menuitem').map((item) => item.textContent)).toEqual(['ID card'])
  })

  it('the same Edit and More at every table width: no icons-only or "⋯" layouts any more', async () => {
    for (const px of [0, 714, 1174, 1600]) {
      vi.restoreAllMocks()
      vi.mocked(studentsApi.fetchStudents).mockResolvedValue(page)
      vi.mocked(academicsApi.fetchClasses).mockResolvedValue([])
      tableWidth(px)
      const view = render(
        <QueryClientProvider client={new QueryClient()}>
          <MemoryRouter><StudentsListPage /></MemoryRouter>
        </QueryClientProvider>,
      )
      const cell = within(within(await ashaRow()).getAllByRole('cell').at(-1)!)
      expect(cell.getAllByRole('link').map((l) => l.textContent), `${px}px`).toEqual(['Edit'])
      expect(cell.getAllByRole('button').map((b) => b.textContent), `${px}px`).toEqual(['More'])
      view.unmount()
    }
  })

  it('a click anywhere on the row opens the profile; Edit and More still do only their own thing', async () => {
    const user = userEvent.setup()
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter initialEntries={['/students']}>
          <Routes>
            <Route path="/students" element={<StudentsListPage />} />
            <Route path="/students/:id" element={<p>Profile page</p>} />
            <Route path="/students/:id/edit" element={<p>Edit page</p>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )
    const row = await ashaRow()
    expect(row).toHaveClass('cursor-pointer')

    // More opens its menu and stays on the list.
    await user.click(within(row).getByRole('button', { name: 'More actions for Asha Rao' }))
    expect(screen.getByRole('menu')).toBeInTheDocument()
    await user.keyboard('{Escape}')
    expect(screen.queryByText('Profile page')).not.toBeInTheDocument()

    // The class cell, an empty part of the row: the profile.
    await user.click(within(row).getByText('Grade 5 A'))
    expect(await screen.findByText('Profile page')).toBeInTheDocument()
  })

  it('Edit on the row goes to the edit form, not the profile', async () => {
    const user = userEvent.setup()
    render(
      <QueryClientProvider client={new QueryClient()}>
        <MemoryRouter initialEntries={['/students']}>
          <Routes>
            <Route path="/students" element={<StudentsListPage />} />
            <Route path="/students/:id" element={<p>Profile page</p>} />
            <Route path="/students/:id/edit" element={<p>Edit page</p>} />
          </Routes>
        </MemoryRouter>
      </QueryClientProvider>,
    )
    await user.click(within(await ashaRow()).getByRole('link', { name: 'Edit Asha Rao' }))
    expect(await screen.findByText('Edit page')).toBeInTheDocument()
    expect(screen.queryByText('Profile page')).not.toBeInTheDocument()
  })

  it("resets a parent's portal password from the row's More menu, and stays on the list", async () => {
    vi.mocked(portalApi.fetchPortalAccounts).mockResolvedValue(accounts)
    vi.mocked(portalApi.resetPortalPassword).mockResolvedValue(undefined)
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'More actions for Asha Rao' }))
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

  it('says so when nobody has a portal login yet', async () => {
    vi.mocked(portalApi.fetchPortalAccounts).mockResolvedValue({
      ...accounts,
      account: null,
      guardians: [{ ...accounts.guardians[1]! }],
    })
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'More actions for Asha Rao' }))
    await user.click(screen.getByRole('menuitem', { name: /Reset portal password/ }))

    expect(await screen.findByText('No portal logins yet')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: "student's profile" })).toHaveAttribute('href', '/students/st-1')
  })

  it('the row\'s ID card opens the preview, with Download PDF', async () => {
    vi.mocked(pdfsApi.fetchStudentIdCardPreview).mockResolvedValue({ image: 'data:image/png;base64,AAAA', cards: 1, pages: 1, logo: 'OK' })
    const pdf = new Blob(['%PDF'])
    vi.mocked(pdfsApi.fetchStudentIdCard).mockResolvedValue({ blob: pdf, fileName: 'id-card-ADM-1.pdf' })
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'More actions for Asha Rao' }))
    await user.click(screen.getByRole('menuitem', { name: /ID card/ }))

    const dialog = within(await screen.findByRole('dialog', { name: 'ID card for Asha Rao' }))
    expect(await dialog.findByRole('img', { name: 'ID card for Asha Rao' })).toBeInTheDocument()
    expect(pdfsApi.fetchStudentIdCardPreview).toHaveBeenCalledWith('st-1')
    expect(pdfsApi.fetchStudentIdCard).not.toHaveBeenCalled()
    await user.click(dialog.getByRole('button', { name: 'Download PDF' }))
    await vi.waitFor(() => expect(reportsApi.saveBlob).toHaveBeenCalledWith(pdf, 'id-card-ADM-1.pdf'))
  }, 20_000)

  it('no ID card for a student who has left', async () => {
    vi.mocked(studentsApi.fetchStudents).mockResolvedValue({ ...page, content: [{ ...asha, status: 'WITHDRAWN' }] })
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'More actions for Asha Rao' }))
    expect(screen.getAllByRole('menuitem').map((item) => item.textContent)).toEqual(['Reset portal password'])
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
    // No look picked here: the saved look prints (2026-11-30).
    expect(pdfsApi.fetchSectionIdCardsPreview).toHaveBeenCalledWith('sec-a', undefined, undefined)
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
