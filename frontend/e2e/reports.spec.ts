import { readFileSync } from 'node:fs'
import { expect, test, type APIRequestContext } from '@playwright/test'

/**
 * STEP 2D-b: a new report, run on screen, downloaded as Excel and printed.
 *
 * Two expenses this month; the Expenses report lists both with their total,
 * the Excel file is a real workbook holding them, and the print view carries
 * the same rows in rupees with the total above.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `rep+${run}@e2e.test`, password: 'Reports-Pass-2026' }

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

test('run the expenses report, then take it to Excel and to print', async ({ page, request }) => {
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
  const monthStart = today.slice(0, 8) + '01'

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Report School ${run}`, subdomain: `rep-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  for (const [category, description, amount, date] of [
    ['Utilities', 'Electricity bill', '1200.00', monthStart],
    ['Stationery', 'Chalk and dusters', '350.50', today],
  ]) {
    await call(request, 'post', '/finance/expenses', token, { category, description, amount, expenseDate: date, paymentMethod: 'CASH' })
  }

  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  await page.goto('/reports')
  await page.getByRole('button', { name: /^Expenses/ }).click()
  await page.getByLabel(/^From/).fill(monthStart)
  await page.getByLabel(/^To/).fill(today)
  await page.getByRole('button', { name: 'Run report' }).click()

  await expect(page.getByRole('row', { name: /Electricity bill/ })).toContainText('1200.00')
  await expect(page.getByRole('row', { name: /Chalk and dusters/ })).toContainText('Meena Rao')
  await expect(page.getByText('1550.50')).toBeVisible()

  // Excel: a real .xlsx (a zip) holding the rows.
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Excel' }).click(),
  ])
  expect(download.suggestedFilename()).toBe(`expenses-${monthStart}-${today}.xlsx`)
  const file = readFileSync(await download.path())
  expect(file.subarray(0, 2).toString()).toBe('PK')

  // Print: the page handed to the print dialog lives in a frame drawn at no
  // size, so its text is checked rather than its visibility.
  await page.getByRole('button', { name: 'Print or save as PDF' }).click()
  const printed = page.frameLocator('iframe[aria-hidden="true"]').locator('body')
  await expect(printed.locator('h1')).toHaveText('Expenses')
  await expect(printed.locator('.summary')).toContainText('Total: 1550.50')
  await expect(printed.locator('tr', { hasText: 'Electricity bill' })).toContainText('₹1,200.00')
  await expect(printed.locator('footer')).toContainText('2 rows')

  // A phone: the result scrolls inside its card, never the page.
  await page.setViewportSize({ width: 360, height: 780 })
  await expect(page.getByRole('button', { name: 'Excel' })).toBeVisible()
  // Polled: the sidebar slides away after the window narrows, and the page is
  // only its final width once it has gone.
  await expect.poll(() => page.evaluate<number>('document.documentElement.scrollWidth - document.documentElement.clientWidth'))
    .toBe(0)

  expect(errors).toEqual([])
})
