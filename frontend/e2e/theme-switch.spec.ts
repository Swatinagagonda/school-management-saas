/// <reference lib="dom" />
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * The light-or-dark button beside the bell (owner, 2026-10-31): one click
 * each way; from "Match device" (the default) the first click goes to the
 * opposite of what the screen shows; Match device itself is in the account
 * menu, which always agrees with the button; the choice survives a reload;
 * the keyboard works; and the top bar still fits.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `switch+${run}@e2e.test`, password: 'Theme-Switch-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, data: unknown): Promise<T> {
  const response = await api.post(API + path, { data })
  expect(response.ok(), `POST ${path}: ${await response.text()}`).toBe(true)
  return (await response.json()) as T
}

const theme = (page: Page) => page.evaluate(() => document.documentElement.getAttribute('data-theme'))
const stored = (page: Page) => page.evaluate(() => localStorage.getItem('efs-theme'))

async function menuChoice(page: Page) {
  await page.getByRole('button', { name: 'Account' }).click()
  const checked = await page.getByRole('menuitemradio', { checked: true }).textContent()
  await page.keyboard.press('Escape')
  return checked
}

test('light or dark in one click beside the bell; Match device stays in the account menu', async ({ page, request }) => {
  test.setTimeout(120_000)
  await call(request, '/auth/register-school', {
    schoolName: `Switch School ${run}`, subdomain: `switch-${run}`,
    adminFirstName: 'Asha', adminLastName: 'Kini', adminEmail: admin.email, password: admin.password,
  })
  // A dark device, and no choice made: Match device, so the screen is dark.
  await page.emulateMedia({ colorScheme: 'dark' })
  await page.setViewportSize({ width: 1366, height: 800 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email', { exact: true }).fill(admin.email)
  await page.getByLabel('Password', { exact: true }).fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  expect(await theme(page)).toBe('dark')
  expect(await menuChoice(page)).toBe('Match device')

  // Beside the bell.
  const bar = page.locator('header').first()
  const button = bar.getByTestId('theme-switch')
  const bell = bar.getByRole('link', { name: /notifications/i }).first()
  await expect(button).toBeVisible()
  const [b, n] = [(await button.boundingBox())!, (await bell.boundingBox())!]
  expect(Math.abs(b.y + b.height / 2 - (n.y + n.height / 2))).toBeLessThan(6)
  expect(Math.abs(n.x - (b.x + b.width))).toBeLessThan(24)

  // From Match device on a dark screen, the first click goes light; the menu agrees.
  await expect(button).toHaveAccessibleName('Switch to light mode')
  await button.click()
  expect(await theme(page)).toBe('light')
  expect(await stored(page)).toBe('light')
  await expect(page.getByRole('status').filter({ hasText: 'Light mode on' })).toBeAttached()
  expect(await menuChoice(page)).toBe('Light')

  // One click back to dark, from the keyboard.
  await button.focus()
  await page.keyboard.press('Enter')
  expect(await theme(page)).toBe('dark')
  expect(await menuChoice(page)).toBe('Dark')
  // The button only ever goes between the two: never to Match device.
  await button.click()
  await button.click()
  expect(await stored(page)).toBe('dark')

  // Remembered after a reload, even on a light device.
  await page.emulateMedia({ colorScheme: 'light' })
  await page.reload()
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  expect(await theme(page)).toBe('dark')

  // Match device from the account menu: the button follows it at once.
  await page.getByRole('button', { name: 'Account' }).click()
  await page.getByRole('menuitemradio', { name: 'Match device' }).click()
  await page.keyboard.press('Escape')
  expect(await theme(page)).toBe('light')
  expect(await stored(page)).toBeNull()
  await expect(button).toHaveAccessibleName('Switch to dark mode')
  // ...and from there, on a light screen, the first click goes dark.
  await button.click()
  expect(await theme(page)).toBe('dark')

  // The bar still fits, the account menu on screen, from a tablet up.
  for (const width of [640, 768, 1024, 1280, 1366]) {
    await page.setViewportSize({ width, height: 800 })
    await expect(button, `${width}px`).toBeVisible()
    // Polled: crossing the laptop width, the sidebar's room slides away over 200 ms, and a reading
    // taken mid-slide had the whole bar 35 px to the right.
    const account = page.getByRole('button', { name: 'Account' })
    await expect.poll(async () => { const b = (await account.boundingBox())!; return b.x + b.width }, { message: `${width}px` })
      .toBeLessThanOrEqual(width)
    expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth), `${width}px`).toBeLessThanOrEqual(0)
  }
  // On a phone the bar is full: the button is in the menu drawer instead.
  await page.setViewportSize({ width: 390, height: 844 })
  await expect(button).toBeHidden()
})
