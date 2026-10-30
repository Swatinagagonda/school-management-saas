/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Browser, type Page } from '@playwright/test'

/**
 * Student leave, end to end: a parent asks in the portal, the class teacher
 * approves on their dashboard card, and the register shows the child as
 * Excused -- a day already taken changed, a day not yet taken pre-filled.
 * A class with no class teacher goes to the principal instead. The card
 * shows no reason, fits a phone, and passes the accessibility check in
 * light and dark, full and empty.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `kids+${run}@e2e.test`, password: 'Kids-Leave-2026' }
const PASSWORD = 'Own-Pass-2026x'
const REASON = 'High fever, doctor advised rest'

async function call<T>(api: APIRequestContext, method: 'get' | 'post' | 'put', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

/** Signs in with a first password, replaces it, and signs in again. */
async function ready(api: APIRequestContext, email: string) {
  const first = await call<{ accessToken: string }>(api, 'post', '/auth/login', undefined, { email, password: 'First-Pass-2026' })
  await call(api, 'post', '/auth/change-password', first.accessToken, { currentPassword: 'First-Pass-2026', newPassword: PASSWORD })
  return (await call<{ accessToken: string }>(api, 'post', '/auth/login', undefined, { email, password: PASSWORD })).accessToken
}

async function hire(api: APIRequestContext, t: string, key: string, first: string, role: string, phone: string) {
  const email = `${key}+${run}@e2e.test`
  const staff = await call<{ id: string }>(api, 'post', '/staff', t, {
    firstName: first, lastName: 'Rao', gender: 'FEMALE', phone, designation: role === 'PRINCIPAL' ? 'Principal' : 'Class teacher',
    staffType: 'TEACHING', joiningDate: '2024-06-01', basicSalary: '30000.00',
    login: { email, initialPassword: 'First-Pass-2026', roleCode: role },
  })
  return { email, staffId: staff.id, token: await ready(api, email) }
}

async function family(api: APIRequestContext, t: string, child: { id: string; guardians: { id: string }[] }, key: string) {
  const email = `${key}+${run}@e2e.test`
  const guardian = child.guardians[0]!.id
  await call(api, 'post', `/portal-accounts/guardians/${guardian}`, t, { email, initialPassword: 'First-Pass-2026', linkExistingAccount: false })
  await call(api, 'put', `/portal-accounts/links/${child.id}/${guardian}`, t, { portalAccess: true })
  return { email, token: await ready(api, email) }
}

/** The last two school days before today, latest first (Sunday skipped). */
function lastTwoSchoolDays(): [string, string] {
  const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
  const d = new Date()
  const back = () => { do d.setDate(d.getDate() - 1); while (d.getDay() === 0); return iso(d) }
  const first = back()
  return [first, back()]
}

async function signIn(page: Page, email: string, door: '/login?as=staff' | '/portal/login?as=parent') {
  await page.goto(door)
  // The family page opens on "Phone number"; these accounts have an email.
  if (door.startsWith('/portal')) await page.getByRole('tab', { name: 'Email and password' }).click()
  // Exact names: the panel around them is "Email and password".
  await page.getByLabel('Email', { exact: true }).fill(email)
  await page.getByLabel('Password', { exact: true }).fill(PASSWORD)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

async function axe(page: Page, what: string) {
  await page.waitForLoadState('networkidle')
  await page.waitForTimeout(700)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

async function dashboard(browser: Browser, email: string, mode: 'light' | 'dark', width = 1366) {
  const context = await browser.newContext({ viewport: { width, height: 900 } })
  await context.addInitScript((m) => { try { localStorage.setItem('efs-theme', m) } catch {} }, mode)
  const page = await context.newPage()
  await signIn(page, email, '/login?as=staff')
  const card = page.getByTestId('student-leave-card')
  await expect(card).toBeVisible()
  return { context, page, card }
}

test('a parent asks, the class teacher approves on the dashboard, the register shows Excused; no class teacher goes to the principal', async ({ browser, page, request }) => {
  test.setTimeout(300_000)
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Kids Leave ${run}`, subdomain: `kids-${run}`,
    adminFirstName: 'Anita', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const kavitha = await hire(request, t, 'kavitha', 'Kavitha', 'TEACHER', '+919845300001')
  const usha = await hire(request, t, 'usha', 'Usha', 'PRINCIPAL', '+919845300002')
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', t, { name: 'Grade 5', numericLevel: 5 })
  const a = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, t, { name: 'A', capacity: 40, classTeacherId: kavitha.staffId })
  const b = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, t, { name: 'B', capacity: 40 })
  const admit = (first: string, sectionId: string, phone: string) => call<{ id: string; guardians: { id: string }[] }>(request, 'post', '/students', t, {
    firstName: first, lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: '2026-04-01', sectionId,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone, relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const asha = await admit('Asha', a.id, '+919845300011')
  const ravi = await admit('Ravi', a.id, '+919845300012')
  const tara = await admit('Tara', b.id, '+919845300013')
  const ashaMother = await family(request, t, asha, 'ashamum')
  const taraMother = await family(request, t, tara, 'taramum')

  // The register for the later of two school days was taken: Asha absent, Ravi present.
  const [taken, untaken] = lastTwoSchoolDays()
  await call(request, 'post', '/attendance/mark', t, {
    sectionId: a.id, date: taken, override: false,
    records: [{ studentId: asha.id, status: 'ABSENT' }, { studentId: ravi.id, status: 'PRESENT' }],
  })

  // ---- Asha's mother asks in the portal.
  await page.setViewportSize({ width: 1366, height: 900 })
  await signIn(page, ashaMother.email, '/portal/login?as=parent')
  // From the portal's top menu, next to Children.
  await page.getByRole('navigation', { name: 'Portal' }).getByRole('link', { name: 'Leave' }).first().click()
  await expect(page).toHaveURL(/\/portal\/leave$/)
  await expect(page.getByRole('heading', { name: 'Ask for leave' })).toBeVisible()
  await page.getByLabel('Type').selectOption('SICK')
  await page.getByLabel('From', { exact: true }).fill(untaken)
  await page.getByLabel('To', { exact: true }).fill(taken)
  await expect(page.getByTestId('leave-preview')).toContainText('2 days of school')
  await page.getByLabel(/^Reason/).fill(REASON)
  await page.getByRole('button', { name: 'Ask for leave' }).click()
  await expect(page.getByText('Waiting', { exact: true })).toBeVisible()
  await axe(page, 'parent leave page')

  // ---- Kavitha, the class teacher: the card, full, in light and dark, and on a phone.
  for (const mode of ['light', 'dark'] as const) {
    const { context, page: p, card } = await dashboard(browser, kavitha.email, mode)
    await expect(card.getByTestId('leave-row')).toHaveCount(1)
    await expect(card).toContainText('Asha Rao')
    await expect(card).toContainText('Grade 5 - A')
    await expect(card).toContainText('2 days · Sick')
    await expect(card).not.toContainText(REASON)
    await axe(p, `class teacher dashboard with a request, ${mode}`)
    await context.close()
  }
  {
    const { context, page: p } = await dashboard(browser, kavitha.email, 'light', 360)
    expect(await p.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
    await context.close()
  }
  // The principal is not shown it while the class teacher is here.
  {
    const context = await browser.newContext({ viewport: { width: 1366, height: 900 } })
    const p = await context.newPage()
    await signIn(p, usha.email, '/login?as=staff')
    await expect(p.getByTestId('leave-card')).toBeVisible()
    await expect(p.getByTestId('student-leave-card')).toHaveCount(0)
    await context.close()
  }

  // ---- Kavitha approves on the card.
  const { context, page: p, card } = await dashboard(browser, kavitha.email, 'light')
  await card.getByRole('button', { name: 'Asha Rao: open the request' }).click()
  await expect(p.getByRole('dialog', { name: 'Leave for Asha Rao' })).toContainText(REASON)
  await p.keyboard.press('Escape')
  await card.getByRole('button', { name: 'Approve leave for Asha Rao' }).click()
  await expect(card).toContainText('No leave requests waiting.')
  await expect(p.getByTestId('menu-count')).toHaveCount(0)
  await axe(p, 'class teacher dashboard with nothing waiting, light')

  // ---- The register: the day taken now says Excused; the day not taken opens with Asha Excused.
  await p.goto(`/attendance/mark?sectionId=${a.id}&date=${untaken}`)
  const ashaRow = p.locator('li', { hasText: 'Asha Rao' })
  await expect(ashaRow.getByText('On approved leave')).toBeVisible()
  await expect(ashaRow.getByRole('group', { name: 'Attendance for Asha Rao' }).locator('[aria-pressed="true"]')).toHaveText(/Excused/)
  const roster = await call<{ students: { studentId: string; status: string | null }[] }>(
    request, 'get', `/attendance/roster?sectionId=${a.id}&date=${taken}`, kavitha.token)
  expect(roster.students.find((s) => s.studentId === asha.id)?.status).toBe('EXCUSED')
  expect(roster.students.find((s) => s.studentId === ravi.id)?.status).toBe('PRESENT')
  await context.close()

  // ---- Asha's mother sees it approved, also on Asha's own Leave tab.
  await page.reload()
  await expect(page.getByText('Approved', { exact: true })).toBeVisible()
  await page.goto(`/portal/children/${asha.id}/leave`)
  await expect(page.getByText('Approved', { exact: true })).toBeVisible()

  // ---- The portal's Leave page in dark, and on a phone with the five-item bottom bar.
  {
    const context = await browser.newContext({ viewport: { width: 360, height: 780 } })
    await context.addInitScript(() => { try { localStorage.setItem('efs-theme', 'dark') } catch {} })
    const phone = await context.newPage()
    await signIn(phone, ashaMother.email, '/portal/login?as=parent')
    await phone.goto('/portal/leave')
    await expect(phone.getByRole('heading', { name: 'Ask for leave' })).toBeVisible()
    const bar = phone.getByRole('navigation', { name: 'Portal' }).last()
    await expect(bar.getByRole('link', { name: 'Leave' })).toBeVisible()
    expect(await phone.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
    await axe(phone, 'portal Leave page, dark, phone')
    await context.close()
  }

  // ---- Grade 5 B has no class teacher: Tara's request goes to the principal.
  const monday = new Date(); monday.setDate(monday.getDate() + 7); while (monday.getDay() !== 1) monday.setDate(monday.getDate() + 1)
  const day = `${monday.getFullYear()}-${String(monday.getMonth() + 1).padStart(2, '0')}-${String(monday.getDate()).padStart(2, '0')}`
  await call(request, 'post', `/portal/children/${tara.id}/leave`, taraMother.token,
    { leaveType: 'FAMILY', fromDate: day, toDate: day, halfDay: false, reason: 'Cousin\'s wedding' })
  const principal = await dashboard(browser, usha.email, 'dark')
  await expect(principal.card).toContainText('Tara Rao')
  await expect(principal.card).toContainText('Class teacher away: sent to you')
  await axe(principal.page, 'principal dashboard with a rerouted request, dark')
  await principal.card.getByRole('button', { name: 'Approve leave for Tara Rao' }).click()
  await expect(principal.card).toHaveCount(0)
  await principal.context.close()
})
