import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * A school admin changes a staff member's sign-in role.
 *
 * Priya is a teacher. The founding admin makes her an office clerk from her
 * Edit profile page; she is signed out, and on signing in again her menu is
 * the clerk's: Enquiries, and no Enter marks. Anil, a second school admin,
 * finds no role dropdown on his own profile.
 *
 * "The last school admin cannot be demoted" is not staged here: the person
 * changing a role is always a school admin themselves, so through the
 * screens there is always another one. StaffLoginRoleTest covers it,
 * including two admins demoting each other at the same moment.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const founder = { email: `roles+${run}@e2e.test`, password: 'Founder-Pass-2026' }
const priya = { email: `priya+${run}@e2e.test`, first: 'First-Pass-2026', own: 'Priya-Own-2026' }
const anil = { email: `anil+${run}@e2e.test`, first: 'First-Pass-2026', own: 'Anil-Own-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, {
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

/**
 * Opens a sidebar group if it is closed; clicking an open one would close it.
 * A group with a single item is shown as a plain link, so it may not be there.
 */
async function openGroup(page: Page, name: string) {
  const nav = page.getByRole('navigation', { name: 'Main' })
  await expect(nav.getByRole('link', { name: 'Dashboard' })).toBeVisible()
  const group = nav.getByRole('button', { name })
  if ((await group.count()) === 0) return
  if ((await group.getAttribute('aria-expanded')) === 'false') await group.click()
}

async function signIn(page: Page, email: string, password: string) {
  await page.goto('/login')
  await page.evaluate(() => localStorage.clear())
  await page.goto('/login')
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

test('a school admin changes a teacher into an office clerk; nobody changes their own role', async ({ page, request }) => {
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Roles School ${run}`, subdomain: `roles-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: founder.email, password: founder.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, founder)

  const hire = async (first: string, login: { email: string; first: string; own: string }, roleCode: string) => {
    const staff = await call<{ id: string }>(request, 'post', '/staff', t, {
      firstName: first, lastName: 'Nair', gender: 'FEMALE', phone: '+919845012399', designation: 'Teacher',
      staffType: 'TEACHING', joiningDate: '2024-06-01', basicSalary: '30000.00',
      login: { email: login.email, initialPassword: login.first, roleCode },
    })
    const first_ = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, { email: login.email, password: login.first })
    await call(request, 'post', '/auth/change-password', first_.accessToken, { currentPassword: login.first, newPassword: login.own })
    return staff
  }
  const priyaStaff = await hire('Priya', priya, 'TEACHER')
  const anilStaff = await hire('Anil', anil, 'SCHOOL_ADMIN')

  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.setViewportSize({ width: 1366, height: 900 })

  // Priya, a teacher: Enter marks (a tab of Exams), no Enquiries.
  await signIn(page, priya.email, priya.own)
  const nav = page.getByRole('navigation', { name: 'Main' })
  await openGroup(page, 'Students')
  await openGroup(page, 'Academics')
  await expect(nav.getByRole('link', { name: 'Enquiries' })).toHaveCount(0)
  await nav.getByRole('link', { name: 'Exams' }).click()
  await expect(page.getByRole('navigation', { name: 'Exams sections' }).getByRole('link', { name: 'Enter marks' })).toBeVisible()

  // ----------------------------------------------- the founder changes her role
  await signIn(page, founder.email, founder.password)
  await page.goto(`/staff/${priyaStaff.id}/edit`)
  const card = page.getByRole('heading', { name: 'Sign-in role' }).locator('xpath=ancestor::div[contains(@class, "rounded-xl")][1]')
  const role = card.getByRole('combobox', { name: 'Role' })
  await expect(role).toHaveValue('TEACHER')
  await role.selectOption({ label: 'Office Clerk' })
  await card.getByRole('button', { name: 'Change role' }).click()
  const confirm = page.getByRole('dialog', { name: /Change Priya Nair's role\?/ })
  await expect(confirm).toContainText('signed out everywhere')
  await confirm.getByRole('button', { name: 'Change role' }).click()
  await expect(page.getByText(/Priya Nair is now Office Clerk/)).toBeVisible()
  await expect(role).toHaveValue('OFFICE_CLERK')

  // ------------------------------------- Priya, signing in again, is a clerk
  await signIn(page, priya.email, priya.own)
  await openGroup(page, 'Students')
  await openGroup(page, 'Academics')
  await expect(nav.getByRole('link', { name: 'Enquiries' })).toBeVisible()
  // No exams at all for a clerk, so no Enter marks.
  await expect(nav.getByRole('link', { name: 'Exams' })).toHaveCount(0)
  await page.goto('/academics/classes')
  await expect(page.getByRole('link', { name: 'Enter marks' })).toHaveCount(0)

  // ------------------------------------------ Anil cannot change his own role
  await signIn(page, anil.email, anil.own)
  await page.goto(`/staff/${anilStaff.id}/edit`)
  await expect(page.getByText('You cannot change your own role. Another school admin can.')).toBeVisible()
  await expect(page.getByRole('combobox', { name: 'Role' })).toHaveCount(0)
  // ...but he can change Priya's.
  await page.goto(`/staff/${priyaStaff.id}/edit`)
  await expect(page.getByRole('combobox', { name: 'Role' })).toHaveValue('OFFICE_CLERK')

  expect(errors).toEqual([])
})
