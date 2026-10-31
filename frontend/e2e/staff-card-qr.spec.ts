/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * The QR code on a staff ID card: a phone camera opens the verify page --
 * signing in first if need be -- which shows whose card it is and whether it
 * is valid. The office switches the card off and on, or issues a new one, on
 * the staff member's page; a switched-off card cannot check in, and once the
 * admin accepts only new cards the old printed ones are refused. The card's
 * code never stays in the address bar or shows on the page. Staff cards only.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `staffqr+${run}@e2e.test`, password: 'Staff-Qr-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, token?: string, data?: unknown, method: 'post' | 'get' | 'put' = 'post'): Promise<T> {
  const headers: Record<string, string> = token ? { Authorization: `Bearer ${token}` } : {}
  const response = method === 'get' ? await api.get(API + path, { headers }) : await api[method](API + path, { data, headers })
  expect(response.ok(), `${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

async function axe(page: Page, what: string) {
  await page.waitForTimeout(500)
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

async function bothThemes(page: Page, what: string) {
  await axe(page, `${what}, light`)
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'dark'))
  await axe(page, `${what}, dark`)
  await page.evaluate(() => document.documentElement.setAttribute('data-theme', 'light'))
}

test('a staff card QR code: verify page, switch off and on, a new card, and check-in', async ({ page, request }) => {
  test.setTimeout(150_000)
  await call(request, '/auth/register-school', undefined, {
    schoolName: `Staff QR School ${run}`, subdomain: `staffqr-${run}`,
    adminFirstName: 'Swati', adminLastName: 'Office', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, '/auth/login', undefined, admin)
  const ravi = await call<{ id: string }>(request, '/staff', t, {
    firstName: 'Ravi', lastName: 'Kumar', gender: 'MALE', phone: '+919845722001', designation: 'Senior Teacher',
    staffType: 'TEACHING', joiningDate: '2020-06-01',
  })
  // What the printed card's QR code holds: the verify page's link, in capitals.
  const cardLink = async () => (await call<{ staffId: string; qrPayload: string }[]>(request, '/staff/checkin-cards', t, undefined, 'get'))
    .find((c) => c.staffId === ravi.id)!.qrPayload
  const link = await cardLink()
  expect(link).toMatch(/^HTTPS?:\/\/[^/]+\/V\/[0-9A-F]{32}$/)
  const code = link.slice(-32)
  const path = `/V/${code}`
  const scan = (scanned: string) => call<{ outcome: string; message: string }>(request, '/staff-attendance/scan', t, { code: scanned })

  await page.addInitScript(() => { try { localStorage.setItem('efs-theme', 'light') } catch {} })
  await page.setViewportSize({ width: 412, height: 915 })

  // The phone camera opens the link: sign in first, then straight to the answer.
  await page.goto(path)
  await expect(page).toHaveURL(/\/login/)
  expect(page.url().toUpperCase()).not.toContain(code)
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page.getByRole('heading', { name: 'Check a staff ID card' })).toBeVisible()
  await expect(page.getByTestId('card-result')).toHaveText('Valid')
  await expect(page.getByText('Ravi Kumar')).toBeVisible()
  await expect(page.getByText('Senior Teacher')).toBeVisible()
  // The code is out of the address bar, and never on the page.
  await expect(page).toHaveURL(/\/v$/)
  expect((await page.content()).toUpperCase()).not.toContain(code)
  await bothThemes(page, 'the verify page, valid')

  // The office switches the card off, with a reason.
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto(`/staff/${ravi.id}`)
  await expect(page.getByText('Working')).toBeVisible()
  await page.getByRole('button', { name: 'Switch off' }).click()
  const dialog = page.getByRole('dialog', { name: "Switch off Ravi's card?" })
  await dialog.getByLabel('Reason (optional)').fill('Reported lost')
  await dialog.getByRole('button', { name: 'Switch off' }).click()
  await expect(page.getByText('Switched off', { exact: true })).toBeVisible()
  await expect(page.getByText('Reason: Reported lost')).toBeVisible()
  expect((await page.content()).toUpperCase()).not.toContain(code)
  await axe(page, 'the staff page with the ID card panel')

  // Scanned now: not valid, with the reason; and it cannot check in.
  await page.goto(path)
  await expect(page.getByTestId('card-result')).toHaveText('Not valid')
  await expect(page.getByText(/The office switched this card off on .*: Reported lost/)).toBeVisible()
  await bothThemes(page, 'the verify page, not valid')
  expect((await scan(link)).outcome).toBe('CARD_SWITCHED_OFF')

  // Back on, it checks in -- from the new card, and the old printed card while old cards are accepted.
  await page.goto(`/staff/${ravi.id}`)
  await page.getByRole('button', { name: 'Switch on' }).click()
  await expect(page.getByText('Working')).toBeVisible()
  expect((await scan(link)).outcome).toBe('MARKED')
  expect((await scan(`SMSTAFF1:${code.toLowerCase()}`)).outcome).toBe('ALREADY_MARKED')

  // The admin stops the old printed cards.
  await page.goto('/staff/attendance')
  await page.getByRole('checkbox', { name: 'Accept only the new staff ID cards' }).check()
  await page.getByRole('button', { name: 'Save check-in settings' }).click()
  await expect(page.getByText('Check-in settings saved.')).toBeVisible()
  const old = await scan(`SMSTAFF1:${code.toLowerCase()}`)
  expect(old.outcome).toBe('OLD_CARD')
  expect(old.message).toBe('This is an old card. Please use your new ID card.')

  // A new card for a lost one: the old card's code is no longer one of the school's.
  await page.goto(`/staff/${ravi.id}`)
  await page.getByRole('button', { name: 'Issue new card' }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Issue new card' }).click()
  await expect(page.getByText(/New card issued/)).toBeVisible()
  await page.goto(path)
  await expect(page.getByTestId('card-result')).toHaveText('Not valid')
  await expect(page.getByText(/not one of your school's current staff cards/)).toBeVisible()
  await expect(page.getByText('Ravi Kumar')).toHaveCount(0)
  expect(await cardLink()).not.toBe(link)
})
