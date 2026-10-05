import { expect, test, type APIRequestContext } from '@playwright/test'

/**
 * STEP 2D-c: the day-end cash on the daily collection sheet.
 *
 * Today Meena (the head) takes 4,000 in cash and 1,500 by UPI, records a 600
 * cash expense, hands over a 6,000 staff loan in cash (recorded as a cash
 * expense) and takes back 1,000 of it in cash. Her cash for the day is
 * 4,000 + 1,000 - 6,600 = -1,600: the UPI is not cash, and a minus means she
 * paid out more cash than she took. The screen and the printed sheet both say
 * so, with the dating note.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `cash+${run}@e2e.test`, password: 'DayCash-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, {
    data,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

const pad = (n: number) => String(n).padStart(2, '0')

test("each person's cash for the day, on screen and on the printed sheet", async ({ page, request }) => {
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  const nextMonth = new Date(now.getFullYear(), now.getMonth() + 1, 1)

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Cash School ${run}`, subdomain: `cash-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  // A student with this month's fee to pay.
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, token, { name: 'A', capacity: 40 })
  const asha = await call<{ id: string }>(request, 'post', '/students', token, {
    firstName: 'Asha', lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: today, sectionId: section.id,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone: '+919845000301', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const tuition = await call<{ id: string }>(request, 'post', '/fees/heads', token, {
    name: 'Tuition', code: 'TUITION', headType: 'RECURRING', defaultAmount: '10000.00', refundable: false, displayOrder: 0,
  })
  await call(request, 'post', '/fees/structures', token, {
    name: 'Grade 5 fees', classId: grade.id, items: [{ feeHeadId: tuition.id, amount: '10000.00', frequency: 'MONTHLY', dueDayOfMonth: 28 }],
  })
  await call(request, 'post', '/fees/invoices/generate', token, { billingPeriod: today.slice(0, 7), issueDate: today })

  await call(request, 'post', '/finance/payments', token, { studentId: asha.id, amount: '4000.00', method: 'CASH' })
  await call(request, 'post', '/finance/payments', token, { studentId: asha.id, amount: '1500.00', method: 'ONLINE', referenceNumber: 'UPI-7781' })
  await call(request, 'post', '/finance/expenses', token, {
    category: 'Stationery', description: 'Chalk and registers', amount: '600.00', expenseDate: today, paymentMethod: 'CASH',
  })

  // A staff loan, handed over before today, repaid in part today in cash.
  const priya = await call<{ id: string }>(request, 'post', '/staff', token, {
    firstName: 'Priya', lastName: 'Nair', gender: 'FEMALE', phone: '+919845012345', designation: 'Teacher',
    staffType: 'TEACHING', joiningDate: '2024-06-01', basicSalary: '30000.00',
  })
  const loan = await call<{ id: string }>(request, 'post', '/payroll/loans', token, {
    staffId: priya.id, amount: '6000', instalment: '3000',
    startPeriod: `${nextMonth.getFullYear()}-${pad(nextMonth.getMonth() + 1)}`, reason: 'Medical',
  })
  await call(request, 'post', `/payroll/loans/${loan.id}/approve`, token, { disbursedOn: today, method: 'CASH' })
  await call(request, 'post', `/payroll/loans/${loan.id}/repayments`, token, { amount: '1000', paidOn: today, method: 'CASH' })

  // ------------------------------------------------------------ the screen
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await page.goto('/fees/daily')

  await expect(page.getByText(/dated this day\. Anything entered later with this date appears here too\./)).toBeVisible()
  const cash = page.getByRole('table', { name: 'Cash for the day, to hand over' })
  await expect(page.getByText(/not the total in the drawer/)).toBeVisible()
  // Fees 4,000 in cash (not the UPI), loan 1,000 back, paid out 600 + 6,000.
  const meena = cash.getByRole('row', { name: /Meena Rao/ })
  await expect(meena).toContainText('₹4,000.00')
  await expect(meena).toContainText('₹1,000.00')
  await expect(meena).toContainText('₹6,600.00')
  await expect(meena).toContainText('-₹1,600.00')
  await expect(page.getByText('Chalk and registers', { exact: false })).toBeVisible()
  await expect(page.getByText('Priya Nair', { exact: true })).toBeVisible()

  // ------------------------------------------------------ the printed sheet
  const [sheet] = await Promise.all([
    page.context().waitForEvent('page'),
    page.getByRole('link', { name: /Print sheet/ }).click(),
  ])
  await expect(sheet.getByText('Cash for the day, to hand over')).toBeVisible()
  await expect(sheet.getByText(/dated this day/)).toBeVisible()
  await expect(sheet.getByRole('row', { name: /Meena Rao/ }).filter({ hasText: '-₹1,600.00' })).toBeVisible()
  await expect(sheet.getByRole('columnheader', { name: 'Signature' })).toHaveCount(1)
  await sheet.close()

  // A phone: nothing wider than the screen.
  await page.setViewportSize({ width: 360, height: 780 })
  await expect.poll(() => page.evaluate<number>('document.documentElement.scrollWidth - document.documentElement.clientWidth'))
    .toBe(0)

  expect(errors).toEqual([])
})
