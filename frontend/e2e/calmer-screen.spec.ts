/// <reference lib="dom" />
import { AxeBuilder } from '@axe-core/playwright'
import { expect, test, type APIRequestContext, type Locator, type Page } from '@playwright/test'

/**
 * Step B, a calmer screen: the top bar keeps search, the year, the bell,
 * "+ New" and the account menu; the theme is a menu beside the bell (2026-11-01),
 * where it works from the keyboard and is remembered; the page title says
 * where you are on a phone; text stays readable in light and dark.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `calm+${run}@e2e.test`, password: 'Calm-Screen-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'post', path: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, { data })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  return (await response.json()) as T
}

const theme = (page: Page) => page.evaluate(() => document.documentElement.getAttribute('data-theme'))

/** The contrast of an element's text against what is painted behind it, measured on the page. */
function contrast(locator: Locator) {
  return locator.evaluate((el) => {
    const canvas = document.createElement('canvas').getContext('2d', { willReadFrequently: true })!
    const rgba = (css: string) => {
      canvas.clearRect(0, 0, 1, 1)
      canvas.fillStyle = css
      canvas.fillRect(0, 0, 1, 1)
      return Array.from(canvas.getImageData(0, 0, 1, 1).data)
    }
    let node: Element | null = el
    let back = [0, 0, 0, 0]
    while (node && back[3] === 0) {
      back = rgba(getComputedStyle(node).backgroundColor)
      node = node.parentElement
    }
    const fore = rgba(getComputedStyle(el).color)
    const lum = ([r, g, b]: number[]) => {
      const f = (c: number) => ((c /= 255) <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4)
      return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b)
    }
    const [a, b] = [lum(fore), lum(back)].sort((x, y) => y - x)
    return (a + 0.05) / (b + 0.05)
  })
}

async function axe(page: Page, what: string) {
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  expect(results.violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(', ')}`), what).toEqual([])
}

test('the theme menu beside the bell: keyboard, remembered, readable in light and dark; the phone title says where you are', async ({ page, request }) => {
  test.setTimeout(180_000)
  await call(request, 'post', '/auth/register-school', {
    schoolName: `Calm School ${run}`, subdomain: `calm-${run}`,
    adminFirstName: 'Nisha', adminLastName: 'Pai', adminEmail: admin.email, password: admin.password,
  })
  await page.emulateMedia({ colorScheme: 'light' })
  await page.setViewportSize({ width: 1366, height: 800 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email', { exact: true }).fill(admin.email)
  await page.getByLabel('Password', { exact: true }).fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  await page.goto('/fees/invoices')
  await expect(page.getByRole('heading', { level: 1, name: 'Fee bills' })).toBeVisible()
  await page.waitForLoadState('networkidle')

  // The bar: no three-way theme button (the light-or-dark one beside the bell came back on
  // 2026-10-31, a menu since 2026-11-01; see theme-menu.spec.ts) and no "where am I" text; the title and the tabs say it.
  const bar = page.locator('header').first()
  await expect(bar.getByTestId('theme-toggle')).toHaveCount(0)
  await expect(bar.getByText('Fee bills', { exact: true })).toHaveCount(0)
  await expect(page.getByRole('navigation', { name: 'Fee records sections' })).toBeVisible()
  // On a laptop the line above the title is left out: the tabs and the lit menu link show where you are.
  await expect(page.getByText('Fees · Fee records')).toBeHidden()

  // The account menu: readable in light; no theme in it any more (the theme menu is beside the bell).
  const account = page.getByRole('button', { name: 'Account' })
  await account.click()
  const accountMenu = page.getByRole('menu', { name: 'Account' })
  for (const name of ['Change password', 'Switch account']) expect(await contrast(accountMenu.getByRole('menuitem', { name })), name).toBeGreaterThanOrEqual(4.5)
  await expect(accountMenu.getByRole('menuitemradio')).toHaveCount(0)
  await page.keyboard.press('Escape')

  // Keyboard only: open the theme menu beside the bell, go down to Dark, choose it.
  const themeButton = page.getByRole('button', { name: /^Theme:/ })
  await themeButton.focus()
  await page.keyboard.press('Enter')
  const menu = page.getByRole('menu', { name: /^Theme:/ })
  await expect(menu.getByRole('menuitemradio', { name: 'Match device' })).toHaveAttribute('aria-checked', 'true')
  const dark = menu.getByRole('menuitemradio', { name: 'Dark' })
  for (let i = 0; i < 8 && !(await dark.evaluate((el) => el === document.activeElement)); i++) await page.keyboard.press('ArrowDown')
  await expect(dark).toBeFocused()

  // Light, with the menu open: every choice readable, and the whole page passes the check.
  for (const name of ['Light', 'Dark', 'Match device']) expect(await contrast(menu.getByRole('menuitemradio', { name })), name).toBeGreaterThanOrEqual(4.5)
  expect(await contrast(menu.getByText('Theme', { exact: true })), 'Theme heading').toBeGreaterThanOrEqual(4.5)
  expect(await contrast(page.getByRole('heading', { level: 1 })), 'title').toBeGreaterThanOrEqual(4.5)
  await axe(page, 'light, theme menu open')

  await page.keyboard.press('Enter')
  expect(await theme(page)).toBe('dark')
  await expect(dark).toHaveAttribute('aria-checked', 'true')
  await expect(menu).toBeVisible()
  await page.waitForTimeout(400) // colours settle after the switch

  // Dark, with the menu open: the same.
  for (const name of ['Light', 'Dark', 'Match device']) expect(await contrast(menu.getByRole('menuitemradio', { name })), `dark ${name}`).toBeGreaterThanOrEqual(4.5)
  expect(await contrast(menu.getByText('Theme', { exact: true })), 'dark Theme heading').toBeGreaterThanOrEqual(4.5)
  expect(await contrast(page.getByRole('heading', { level: 1 })), 'dark title').toBeGreaterThanOrEqual(4.5)
  await axe(page, 'dark, theme menu open')

  await page.keyboard.press('Escape')
  await expect(menu).toBeHidden()
  await expect(themeButton).toBeFocused()
  await expect(themeButton).toHaveAccessibleName('Theme: Dark')

  // Remembered after a reload, even on a light device.
  await page.reload({ waitUntil: 'domcontentloaded' })
  expect(await theme(page)).toBe('dark')
  await expect(page.getByRole('button', { name: 'Theme: Dark' })).toBeVisible()

  // A phone, where the menu is hidden: the line above the title says where you are; nothing scrolls sideways.
  await page.setViewportSize({ width: 390, height: 844 })
  await page.goto('/fees/invoices')
  await expect(page.getByRole('heading', { level: 1, name: 'Fee bills' })).toBeVisible()
  await expect(page.getByText('Fees · Fee records')).toBeVisible()
  expect(await contrast(page.getByText('Fees · Fee records')), 'dark phone place').toBeGreaterThanOrEqual(4.5)
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBeLessThanOrEqual(0)
  // And back to light from the phone's menu drawer, which is remembered too.
  await page.getByRole('button', { name: 'Open navigation' }).click()
  await page.getByRole('dialog', { name: 'Navigation' }).getByRole('button', { name: /^Theme:/ }).click()
  await page.getByRole('menuitemradio', { name: 'Light' }).click()
  expect(await theme(page)).toBe('light')
  // Escape closes the theme menu (and may close the drawer with it); close the drawer if it is still open.
  const drawer = page.getByRole('dialog', { name: 'Navigation' })
  if (await drawer.isVisible()) await page.getByRole('button', { name: 'Close navigation' }).click()
  await expect(page.getByText('Fees · Fee records')).toBeVisible()
  expect(await contrast(page.getByText('Fees · Fee records')), 'light phone place').toBeGreaterThanOrEqual(4.5)
  await page.reload({ waitUntil: 'domcontentloaded' })
  expect(await theme(page)).toBe('light')
})
