/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Browser, type Page } from '@playwright/test'

/**
 * Staff leave, end to end: a teacher asks on My leave, the principal decides
 * on the dashboard card, and the day shows "Leave" in staff attendance. The
 * card shows no reason, works at phone width, and passes the accessibility
 * check in light and dark, full and empty.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `leave+${run}@e2e.test`, password: 'Leave-Admin-2026' }
const PASSWORD = 'Own-Pass-2026x'
const REASON = 'Fever, doctor said rest'

async function call<T>(api: APIRequestContext, method: 'get' | 'post', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

/** A member of staff with a login of their own, first password already changed. */
async function hire(api: APIRequestContext, t: string, key: string, first: string, role: string, phone: string) {
  const email = `${key}+${run}@e2e.test`
  await call(api, 'post', '/staff', t, {
    firstName: first, lastName: 'Rao', gender: 'FEMALE', phone, designation: role === 'PRINCIPAL' ? 'Principal' : 'Teacher',
    staffType: 'TEACHING', joiningDate: '2024-06-01', basicSalary: '30000.00',
    login: { email, initialPassword: 'First-Pass-2026', roleCode: role },
  })
  const firstLogin = await call<{ accessToken: string }>(api, 'post', '/auth/login', undefined, { email, password: 'First-Pass-2026' })
  await call(api, 'post', '/auth/change-password', firstLogin.accessToken, { currentPassword: 'First-Pass-2026', newPassword: PASSWORD })
  const { accessToken } = await call<{ accessToken: string }>(api, 'post', '/auth/login', undefined, { email, password: PASSWORD })
  return { email, token: accessToken }
}

/** The last working day before today: yesterday, or Saturday when today is Monday. */
function lastWorkingDay(): string {
  const d = new Date()
  do d.setDate(d.getDate() - 1)
  while (d.getDay() === 0)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

async function signIn(page: Page, email: string) {
  await page.goto('/login?as=staff')
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill(PASSWORD)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

async function axe(page: Page, what: string) {
  await page.waitForLoadState('networkidle')
  await page.waitForTimeout(700)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

/** The principal's dashboard in a mode and width, with its leave card. */
async function dashboard(browser: Browser, email: string, mode: 'light' | 'dark', width = 1366) {
  const context = await browser.newContext({ viewport: { width, height: 900 } })
  await context.addInitScript((m) => { try { localStorage.setItem('efs-theme', m) } catch {} }, mode)
  const page = await context.newPage()
  await signIn(page, email)
  await expect(page.getByTestId('leave-card')).toBeVisible()
  return { context, page, card: page.getByTestId('leave-card') }
}

test('a teacher asks, the principal approves on the dashboard, and the day shows Leave', async ({ browser, page, request }) => {
  test.setTimeout(240_000)
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Leave School ${run}`, subdomain: `leave-${run}`,
    adminFirstName: 'Anita', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const usha = await hire(request, t, 'usha', 'Usha', 'PRINCIPAL', '+919845200001')
  const kavitha = await hire(request, t, 'kavitha', 'Kavitha', 'TEACHER', '+919845200002')
  const meera = await hire(request, t, 'meera', 'Meera', 'TEACHER', '+919845200003')
  const day = lastWorkingDay()

  // Meera is already off that day, approved: Kavitha's row will say so.
  const meeras = await call<{ summary: { id: string } }>(request, 'post', '/leave', meera.token,
    { leaveType: 'SICK', fromDate: day, toDate: day, halfDay: false, reason: 'Migraine' })
  await call(request, 'post', `/leave/requests/${meeras.summary.id}/approve`, usha.token)

  // ---- Kavitha asks on My leave.
  await page.setViewportSize({ width: 1366, height: 900 })
  await signIn(page, kavitha.email)
  await page.getByRole('link', { name: 'My leave' }).click()
  await expect(page.getByRole('heading', { name: 'My leave' })).toBeVisible()
  await page.getByLabel('Type').selectOption('SICK')
  await page.getByLabel('From', { exact: true }).fill(day)
  await page.getByLabel('To', { exact: true }).fill(day)
  await expect(page.getByTestId('leave-preview')).toContainText('1 day of leave')
  await page.getByLabel(/^Reason/).fill(REASON)
  await page.getByRole('button', { name: 'Ask for leave' }).click()
  await expect(page.getByText('Waiting', { exact: true })).toBeVisible()
  await axe(page, 'My leave')

  // ---- The principal: the card, full, in light, dark and on a phone.
  for (const mode of ['light', 'dark'] as const) {
    const { context, page: p, card } = await dashboard(browser, usha.email, mode)
    await expect(card.getByTestId('leave-row')).toHaveCount(1)
    await expect(card).toContainText('Kavitha Rao')
    await expect(card).toContainText('1 day · Sick')
    await expect(card).toContainText('1 other teacher on leave')
    await expect(card).not.toContainText(REASON)
    await axe(p, `dashboard with a request, ${mode}`)
    await context.close()
  }
  {
    const { context, page: p, card } = await dashboard(browser, usha.email, 'light', 360)
    await expect(card.getByRole('button', { name: 'Approve leave for Kavitha Rao' })).toBeVisible()
    expect(await p.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
    await context.close()
  }

  // ---- The principal decides on the card.
  const { context, page: p, card } = await dashboard(browser, usha.email, 'light')
  // The reason is in the detail only.
  await card.getByRole('button', { name: 'Kavitha Rao: open the request' }).click()
  const detail = p.getByRole('dialog', { name: 'Leave for Kavitha Rao' })
  await expect(detail).toContainText(REASON)
  await p.keyboard.press('Escape')

  await card.getByRole('button', { name: 'Approve leave for Kavitha Rao' }).click()
  await expect(card.getByTestId('leave-row')).toHaveCount(0)
  await expect(card).toContainText('No leave requests waiting.')
  await expect(p.getByTestId('menu-count')).toHaveCount(0)
  await expect(p.getByTestId('group-count')).toHaveCount(0)
  await axe(p, 'dashboard with nothing waiting, light')

  // ---- Staff attendance shows the day as Leave, from the request.
  await p.goto('/staff/attendance')
  await p.getByLabel('Date').fill(day)
  const kavithaRow = p.locator('li', { hasText: 'Kavitha Rao' })
  await expect(kavithaRow.getByLabel('Attendance for Kavitha Rao')).toHaveValue('LEAVE')
  await expect(kavithaRow.getByText('Leave request')).toBeVisible()
  await context.close()

  // ---- Kavitha sees it approved.
  await page.reload()
  await expect(page.getByText('Approved', { exact: true })).toBeVisible()

  // ---- In dark, nothing waiting.
  const dark = await dashboard(browser, usha.email, 'dark')
  await expect(dark.card).toContainText('No leave requests waiting.')
  await axe(dark.page, 'dashboard with nothing waiting, dark')
  await dark.context.close()
})
