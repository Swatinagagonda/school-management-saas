import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/** Menu groups fold on a long menu: open this one, as a person would, unless it is open already. */
async function openMenuGroup(page: Page, group: string) {
  const heading = page.getByRole('button', { name: group, exact: true }).locator('visible=true').first()
  if ((await heading.getAttribute('aria-expanded')) === 'false') await heading.click()
}

/**
 * STEP 2E-b: staff salary, the real flow.
 *
 * Two staff with last month on the register -- one there every day, one
 * absent a day. The accountant's path: open Staff salary, generate last
 * month, add a festival bonus, issue and pay one slip, issue the rest at
 * once, and print. The paid slip must turn up in expenses.
 *
 * Each basic salary is 1,000 a day for the month's length, so one absent day
 * costs exactly 1,000 whether the month has 28, 30 or 31 days.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `pay+${run}@e2e.test`, password: 'Salary-Pass-2026' }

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
const rupees = (n: number) => `₹${n.toLocaleString('en-IN')}.00`

test('generate last month, add a bonus, issue, pay and print', async ({ page, request }) => {
  const today = new Date()
  const last = new Date(today.getFullYear(), today.getMonth() - 1, 1)
  const period = `${last.getFullYear()}-${pad(last.getMonth() + 1)}`
  const daysInMonth = new Date(last.getFullYear(), last.getMonth() + 1, 0).getDate()
  const monthName = last.toLocaleDateString('en-IN', { month: 'long', year: 'numeric' })
  const basic = daysInMonth * 1000

  // ------------------------------------------------------------ the school
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Salary School ${run}`, subdomain: `salary-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  const hire = (firstName: string, phone: string) => call<{ id: string }>(request, 'post', '/staff', token, {
    firstName, lastName: 'Kumar', gender: 'FEMALE', phone, designation: 'Teacher', staffType: 'TEACHING',
    joiningDate: '2024-06-01', basicSalary: `${basic}.00`,
  })
  const priya = await hire('Priya', '+919000000101')
  const ravi = await hire('Ravi', '+919000000102')

  // Every working day of last month on the register; Ravi absent on the first one.
  const settings = await call<{ workingDays: string[] }>(request, 'get', '/attendance/settings', token)
  const WEEKDAYS = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY']
  let firstWorkingDay = true
  for (let d = 1; d <= daysInMonth; d++) {
    const date = new Date(last.getFullYear(), last.getMonth(), d)
    if (!settings.workingDays.includes(WEEKDAYS[date.getDay()]!)) continue
    const iso = `${period}-${pad(d)}`
    await call(request, 'put', '/staff-attendance/day', token, {
      date: iso,
      entries: [
        { staffId: priya.id, status: 'PRESENT' },
        { staffId: ravi.id, status: firstWorkingDay ? 'ABSENT' : 'PRESENT' },
      ],
    })
    firstWorkingDay = false
  }

  // ------------------------------------------------------------ the screen
  page.on('pageerror', (e) => console.log('[pageerror]', e.message))
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  await openMenuGroup(page, 'Staff')
  await page.getByRole('link', { name: 'Salary & loans' }).first().click()
  await page.getByRole('navigation', { name: 'Salary & loans sections' }).getByRole('link', { name: 'Staff salary' }).click()
  await expect(page).toHaveURL(/\/payroll$/)
  await page.getByLabel('Month', { exact: true }).fill(period)
  await page.getByRole('button', { name: `Generate salary for ${monthName}` }).click()
  await expect(page.getByText('2 new, 0 worked out again.')).toBeVisible()

  const ravisRow = page.getByRole('button', { name: new RegExp(`Ravi Kumar, Draft, net pay ${rupees(basic - 1000)}`) })
  await expect(ravisRow).toBeVisible()

  // Priya: a festival bonus, issue, pay in cash.
  await page.getByRole('button', { name: /Priya Kumar, Draft/ }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByText('Offs and holidays')).toBeVisible()
  await dialog.getByLabel('What for').fill('Festival bonus')
  await dialog.getByLabel('Amount').fill('2000')
  await dialog.getByRole('button', { name: 'Add' }).click()
  await expect(dialog.getByRole('cell', { name: rupees(basic + 2000) })).toBeVisible()
  await dialog.getByRole('button', { name: 'Issue slip' }).click()
  await dialog.getByRole('button', { name: 'Mark paid' }).click()
  await dialog.getByLabel('Paid by').selectOption('CASH')
  await dialog.getByRole('button', { name: 'Record payment' }).click()
  await expect(dialog.getByText(/^Paid on /)).toBeVisible()
  await page.keyboard.press('Escape')

  // The rest at once.
  await page.getByRole('button', { name: 'Issue all 1 draft' }).click()
  await expect(page.getByRole('button', { name: /Ravi Kumar, Issued/ })).toBeVisible()

  // Print: both slips, net pay in words.
  const [printout] = await Promise.all([
    page.context().waitForEvent('page'),
    page.getByRole('link', { name: 'Print issued slips' }).click(),
  ])
  await expect(printout.getByRole('region', { name: /Salary slip SAL-/ })).toHaveCount(2)
  await expect(printout.getByText(/^Rupees .* Only$/).first()).toBeVisible()
  await expect(printout.getByText(/^Paid on /)).toBeVisible()

  // The paid slip is in expenses, under Staff salaries.
  const expenses = await call<{ content: { category: string; amount: string }[] }>(request, 'get', '/finance/expenses', token)
  expect(expenses.content).toEqual([expect.objectContaining({ category: 'Staff salaries', amount: `${basic + 2000}.00` })])
})
