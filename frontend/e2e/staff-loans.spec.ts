import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/** Menu groups fold on a long menu: open this one, as a person would, unless it is open already. */
async function openMenuGroup(page: Page, group: string) {
  const heading = page.getByRole('button', { name: group, exact: true }).locator('visible=true').first()
  if ((await heading.getAttribute('aria-expanded')) === 'false') await heading.click()
}

/**
 * STEP 2E-c: a staff loan, the real flow.
 *
 * A school admin records a ₹6,000 loan over two months (₹3,000 a month),
 * approves it, and takes ₹1,000 back by hand -- printing that receipt
 * straight away. Then two months of salary: the first deducts ₹3,000, the
 * second the ₹2,000 left, and the loan reads "Repaid". The money handed over
 * is in expenses under "Staff loans".
 *
 * The two months are the two before this one, so they can be generated.
 * Nothing is marked on the register, so each month pays the full basic.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `loan+${run}@e2e.test`, password: 'Loans-Pass-2026' }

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

function monthsAgo(n: number) {
  const today = new Date()
  const d = new Date(today.getFullYear(), today.getMonth() - n, 1)
  return {
    period: `${d.getFullYear()}-${pad(d.getMonth() + 1)}`,
    name: d.toLocaleDateString('en-IN', { month: 'long', year: 'numeric' }),
  }
}

test('record, approve, repay by hand with a receipt, and repay the rest from salary', async ({ page, request }) => {
  const first = monthsAgo(2)
  const second = monthsAgo(1)

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Loan School ${run}`, subdomain: `loan-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const priya = await call<{ id: string }>(request, 'post', '/staff', token, {
    firstName: 'Priya', lastName: 'Nair', gender: 'FEMALE', phone: '+919000000201', designation: 'Teacher',
    staffType: 'TEACHING', joiningDate: '2024-06-01', basicSalary: '30000.00',
  })

  page.on('pageerror', (e) => console.log('[pageerror]', e.message))
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // ------------------------------------------------------------ the loan
  await openMenuGroup(page, 'Staff')
  await page.getByRole('link', { name: 'Salary & loans' }).first().click()
  await page.getByRole('navigation', { name: 'Salary & loans sections' }).getByRole('link', { name: 'Staff loans' }).click()
  await expect(page).toHaveURL(/\/payroll\/loans$/)
  await page.getByRole('button', { name: 'New loan' }).click()
  let dialog = page.getByRole('dialog')
  await dialog.getByLabel('Staff member').selectOption(priya.id)
  await dialog.getByLabel('Amount').fill('6000')
  await dialog.getByLabel('First month to deduct').fill(first.period)
  await dialog.getByLabel('Number of months').fill('2')
  await dialog.getByLabel('Reason').fill('Medical expenses')
  await dialog.getByRole('button', { name: 'Record request' }).click()

  await page.getByRole('button', { name: /Priya Nair, LN-.*, Waiting for approval/ }).click()
  dialog = page.getByRole('dialog')
  await dialog.getByRole('button', { name: 'Approve' }).click()
  await dialog.getByRole('button', { name: 'Approve and hand over ₹6,000.00' }).click()
  await expect(dialog.getByText('Being repaid')).toBeVisible()

  // ₹1,000 back by hand, and its receipt printed straight away.
  await dialog.getByRole('button', { name: 'Record repayment by hand' }).click()
  await dialog.getByLabel('Amount').fill('1000')
  await dialog.getByRole('button', { name: 'Record repayment' }).click()
  const bar = dialog.getByRole('status').filter({ hasText: 'Repayment recorded' })
  await expect(bar).toContainText(/Receipt LR-\d{4}-000001/)
  const [receipt] = await Promise.all([
    page.context().waitForEvent('page'),
    bar.getByRole('link', { name: 'Print receipt' }).click(),
  ])
  const staffCopy = receipt.getByRole('region', { name: 'Staff copy' })
  await expect(staffCopy.getByText('Loan repayment receipt')).toBeVisible()
  await expect(staffCopy.getByText('Rupees One Thousand Only')).toBeVisible()
  await expect(staffCopy.getByText(/^LN-\d{4}-\d{6}$/)).toBeVisible()
  await expect(staffCopy.getByText('Priya Nair')).toBeVisible()
  await expect(staffCopy.getByText('Meena Rao')).toBeVisible()
  await expect(staffCopy.getByText('₹5,000.00')).toBeVisible()
  await expect(receipt.getByRole('region', { name: 'School copy' })).toBeVisible()
  await receipt.close()
  await page.keyboard.press('Escape')

  // ------------------------------------------------------------ two months of salary
  await openMenuGroup(page, 'Staff')
  await page.getByRole('link', { name: 'Salary & loans' }).first().click()
  await page.getByRole('navigation', { name: 'Salary & loans sections' }).getByRole('link', { name: 'Staff salary' }).click()
  for (const [month, net, left] of [[first, '₹27,000.00', '₹2,000.00'], [second, '₹28,000.00', '₹0.00']] as const) {
    await page.getByLabel('Month', { exact: true }).fill(month.period)
    await page.getByRole('button', { name: `Generate salary for ${month.name}` }).click()
    await page.getByRole('button', { name: new RegExp(`Priya Nair, Draft, net pay ${net}`) }).click()
    dialog = page.getByRole('dialog')
    await expect(dialog.getByText(`${left} left on the loan after this month`)).toBeVisible()
    await dialog.getByRole('button', { name: 'Issue slip' }).click()
    await expect(dialog.getByText('Issued', { exact: true })).toBeVisible()
    await page.keyboard.press('Escape')
  }

  // ------------------------------------------------------------ repaid
  await openMenuGroup(page, 'Staff')
  await page.getByRole('link', { name: 'Salary & loans' }).first().click()
  await page.getByRole('navigation', { name: 'Salary & loans sections' }).getByRole('link', { name: 'Staff loans' }).click()
  await page.getByRole('button', { name: 'Repaid', exact: true }).click()
  await page.getByRole('button', { name: /Priya Nair, LN-.*, Repaid, ₹0.00 left/ }).click()
  dialog = page.getByRole('dialog')
  await expect(dialog.getByRole('cell', { name: /^Salary SAL-/ })).toHaveCount(2)
  await expect(dialog.getByRole('link', { name: /^Print receipt LR-/ })).toHaveCount(1)

  const expenses = await call<{ content: { category: string; amount: string }[] }>(request, 'get', '/finance/expenses', token)
  expect(expenses.content).toEqual([expect.objectContaining({ category: 'Staff loans', amount: '6000.00' })])
})
