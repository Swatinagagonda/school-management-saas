/// <reference lib="dom" />
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * The theme menu beside the bell (owner, 2026-11-01): a sun/moon button that
 * opens Light, Dark and Match device with the current one ticked; Match device
 * is the default; the account menu has no theme any more; the phone's menu
 * drawer has the same menu; the keyboard works; the choice survives a reload;
 * and the top bar still fits.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `thememenu+${run}@e2e.test`, password: 'Theme-Menu-Pass-2026' }

async function call<T>(api: APIRequestContext, path: string, data: unknown): Promise<T> {
  const response = await api.post(API + path, { data })
  expect(response.ok(), `POST ${path}: ${await response.text()}`).toBe(true)
  return (await response.json()) as T
}

const theme = (page: Page) => page.evaluate(() => document.documentElement.getAttribute('data-theme'))
const stored = (page: Page) => page.evaluate(() => localStorage.getItem('efs-theme'))

test('Light, Dark or Match device from the sun/moon menu beside the bell, and from the phone drawer', async ({ page, request }) => {
  test.setTimeout(120_000)
  await call(request, '/auth/register-school', {
    schoolName: `Theme Menu School ${run}`, subdomain: `thememenu-${run}`,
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

  // Beside the bell, named for the current choice.
  const bar = page.locator('header').first()
  const button = bar.getByRole('button', { name: /^Theme:/ })
  await expect(button).toHaveAccessibleName('Theme: Match device')
  const bell = bar.getByRole('link', { name: /notifications/i }).first()
  const [b, n] = [(await button.boundingBox())!, (await bell.boundingBox())!]
  expect(Math.abs(b.y + b.height / 2 - (n.y + n.height / 2))).toBeLessThan(6)
  expect(Math.abs(n.x - (b.x + b.width))).toBeLessThan(24)

  // The account menu has no theme any more.
  await bar.getByRole('button', { name: 'Account' }).click()
  await expect(page.getByRole('menu', { name: 'Account' }).getByRole('menuitemradio')).toHaveCount(0)
  await expect(page.getByRole('menu', { name: 'Account' })).not.toContainText('Appearance')
  await page.keyboard.press('Escape')

  // Three choices, the current one ticked; Light by mouse.
  await button.click()
  const menu = page.getByRole('menu', { name: /^Theme:/ })
  await expect(menu.getByRole('menuitemradio')).toHaveText(['Light', 'Dark', 'Match device'])
  await expect(menu.getByRole('menuitemradio', { name: 'Match device' })).toHaveAttribute('aria-checked', 'true')
  await menu.getByRole('menuitemradio', { name: 'Light' }).click()
  expect(await theme(page)).toBe('light')
  expect(await stored(page)).toBe('light')
  await expect(menu.getByRole('menuitemradio', { name: 'Light' })).toHaveAttribute('aria-checked', 'true')
  await page.keyboard.press('Escape')
  await expect(button).toHaveAccessibleName('Theme: Light')

  // Dark from the keyboard alone.
  await button.focus()
  await page.keyboard.press('Enter')
  await expect(menu.getByRole('menuitemradio', { name: 'Light' })).toBeFocused()
  await page.keyboard.press('ArrowDown')
  await page.keyboard.press('Enter')
  expect(await theme(page)).toBe('dark')
  await page.keyboard.press('Escape')
  await expect(button).toBeFocused()

  // Remembered after a reload, even on a light device.
  await page.emulateMedia({ colorScheme: 'light' })
  await page.reload()
  await expect(page.getByRole('heading', { level: 1 }).first()).toBeVisible()
  expect(await theme(page)).toBe('dark')
  await expect(button).toHaveAccessibleName('Theme: Dark')

  // Back to Match device: the stored choice goes, and the (light) device rules again.
  await button.click()
  await menu.getByRole('menuitemradio', { name: 'Match device' }).click()
  await page.keyboard.press('Escape')
  expect(await stored(page)).toBeNull()
  expect(await theme(page)).toBe('light')

  // The bar still fits, the account menu on screen, from a tablet up. Polled: crossing the laptop
  // width, the sidebar's room slides away over 200 ms.
  for (const width of [640, 768, 1024, 1280, 1366]) {
    await page.setViewportSize({ width, height: 800 })
    await expect(button, `${width}px`).toBeVisible()
    const account = page.getByRole('button', { name: 'Account' })
    await expect.poll(async () => { const box = (await account.boundingBox())!; return box.x + box.width }, { message: `${width}px` })
      .toBeLessThanOrEqual(width)
  }

  // A phone: no theme button in the full top bar; the same menu in the menu drawer.
  await page.setViewportSize({ width: 390, height: 844 })
  await expect(button).toBeHidden()
  await page.getByRole('button', { name: 'Open navigation' }).click()
  const drawer = page.getByRole('dialog', { name: 'Navigation' })
  await drawer.getByRole('button', { name: 'Theme: Match device' }).click()
  const phoneMenu = page.getByRole('menu', { name: /^Theme:/ })
  await expect(phoneMenu).toBeVisible()
  // Opens fully on screen, even from the bottom of the drawer.
  const box = (await phoneMenu.boundingBox())!
  expect(box.y).toBeGreaterThanOrEqual(0)
  expect(box.y + box.height).toBeLessThanOrEqual(844)
  await phoneMenu.getByRole('menuitemradio', { name: 'Dark' }).click()
  expect(await theme(page)).toBe('dark')
  expect(await stored(page)).toBe('dark')
})
