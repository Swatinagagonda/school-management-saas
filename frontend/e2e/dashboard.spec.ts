import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * STEP 2D-a: the admin dashboard, against a new school with known figures.
 *
 * Grade 5 A has Asha and Ravi, each billed 5,000 this month. The dashboard
 * first shows the dues and an untaken register. Then, from "another phone"
 * (the API), a teacher takes the register and the office records a 3,000
 * payment and a 1,200 expense; going back to the dashboard shows all of it,
 * without reloading the page.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `dash+${run}@e2e.test`, password: 'Dashboard-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post' | 'put', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, {
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

const pad = (n: number) => String(n).padStart(2, '0')

/** The row of a table whose first cell starts with `name`. */
const row = (page: Page, name: RegExp) => page.getByRole('row', { name })

test('the dashboard shows money, people and registers, and follows what happens elsewhere', async ({ page, request }) => {
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  const period = today.slice(0, 7)

  // ------------------------------------------------------------ the school
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Dashboard School ${run}`, subdomain: `dash-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  // The dashboard shows today's register, so today must be a day the school
  // works: this school works all seven, and the test passes on a Sunday too.
  await call(request, 'put', '/attendance/settings', token, {
    workingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'],
    minimumPercentage: '75.00', notifyGuardianOnAbsence: false, allowHolidayOverride: true,
  })

  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, token, { name: 'A', capacity: 40 })
  const admit = (firstName: string, gender: string, phone: string) => call<{ id: string }>(request, 'post', '/students', token, {
    firstName, lastName: 'Rao', dateOfBirth: '2015-06-01', gender, admissionDate: today, sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone, relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const asha = await admit('Asha', 'FEMALE', '+919845000101')
  const ravi = await admit('Ravi', 'MALE', '+919845000102')

  const tuition = await call<{ id: string }>(request, 'post', '/fees/heads', token, {
    name: 'Tuition', code: 'TUITION', headType: 'RECURRING', defaultAmount: '5000.00', refundable: false, displayOrder: 0,
  })
  await call(request, 'post', '/fees/structures', token, {
    name: 'Grade 5 fees', classId: grade.id,
    items: [{ feeHeadId: tuition.id, amount: '5000.00', frequency: 'MONTHLY', dueDayOfMonth: 28 }],
  })
  await call(request, 'post', '/fees/invoices/generate', token, { billingPeriod: period, issueDate: today })

  // ------------------------------------------------------------ first look
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  await expect(page.getByText('1 boy · 1 girl')).toBeVisible()
  await expect(page.getByText('0 with a login')).toBeVisible()
  await expect(page.getByText('0/2')).toBeVisible()

  // Class by class and the money figures are under School figures (Step D); opened once, it stays open
  // on this device, through the visits and the reload below.
  await page.getByRole('button', { name: /School figures/ }).click()

  const grade5 = row(page, /^Grade 5 A/)
  await expect(grade5).toContainText('Not taken')
  await expect(grade5).toContainText('₹10,000.00')
  await expect(page.getByText('2 unpaid fee bills', { exact: true })).toBeVisible()
  await expect(row(page, /^Collected/)).toContainText('₹0.00')

  // ------------------------------------------------- meanwhile, elsewhere
  await call(request, 'post', '/attendance/mark', token, {
    sectionId: section.id, date: today, override: false,
    records: [{ studentId: asha.id, status: 'PRESENT' }, { studentId: ravi.id, status: 'ABSENT' }],
  })
  await call(request, 'post', '/finance/payments', token, { studentId: asha.id, amount: '3000.00', method: 'CASH' })
  await call(request, 'post', '/finance/expenses', token, {
    category: 'Utilities', description: 'Electricity', amount: '1200.00', expenseDate: today, paymentMethod: 'CASH',
  })

  // Away and back through the menu: no reload.
  await page.getByRole('link', { name: 'Students' }).first().click()
  await expect(page).toHaveURL(/\/students/)
  await page.getByRole('link', { name: 'Dashboard' }).first().click()

  await expect(page.getByText('1/2')).toBeVisible()
  // The tile gives the share present; the banner says every register is in.
  const presentToday = page.getByRole('link', { name: /^Present today/ })
  await expect(presentToday).toContainText('50%')
  await expect(presentToday).not.toContainText('not taken')
  await expect(page.getByText('every register taken')).toBeVisible()
  await expect(grade5).not.toContainText('Not taken')
  await expect(grade5).toContainText('₹3,000.00')
  await expect(grade5).toContainText('₹7,000.00')

  const collected = row(page, /^Collected/)
  await expect(collected.getByRole('cell').first()).toHaveText('₹3,000.00')
  await expect(row(page, /^Spent/).getByRole('cell').first()).toHaveText('₹1,200.00')
  await expect(page.getByText('₹1,800.00')).toBeVisible()
  await expect(page.getByText('2 unpaid fee bills', { exact: true })).toBeVisible()

  const totals = page.getByRole('rowheader', { name: 'Total' }).locator('xpath=..')
  await expect(totals).toContainText('₹10,000.00')
  await expect(totals).toContainText('₹7,000.00')

  // The charts' figures, as a screen reader gets them.
  const thisMonth = new Date(now.getFullYear(), now.getMonth(), 1).toLocaleDateString('en-IN', { month: 'long', year: 'numeric' })
  await expect(page.getByRole('table', { name: 'Income and expenses by month' }).getByRole('row', { name: thisMonth }))
    .toHaveText(new RegExp(`${thisMonth}₹3,000.00₹1,200.00`))

  // A phone: nothing wider than the screen.
  await page.setViewportSize({ width: 360, height: 780 })
  await page.reload()
  await expect(grade5).toBeVisible()
  const overflow = await page.evaluate<number>('document.documentElement.scrollWidth - document.documentElement.clientWidth')
  expect(overflow).toBe(0)

  expect(errors).toEqual([])
})
