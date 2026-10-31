/// <reference lib="dom" />
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * The page title is never covered: on the pages with the most buttons beside
 * their title, at 700 to 1280 px, no button or link sits over the title's
 * icon, words or description, and the title gets the width its words need.
 * When there is no room beside it, the buttons wrap onto their own row.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `title+${run}@e2e.test`, password: 'Title-Room-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'post', path: string, token?: string, data?: unknown): Promise<T> {
  const response = await api[method](API + path, { data, headers: token ? { Authorization: `Bearer ${token}` } : {} })
  expect(response.ok(), `${method.toUpperCase()} ${path}: ${await response.text()}`).toBe(true)
  const text = await response.text()
  return (text ? JSON.parse(text) : null) as T
}

/** What covers the title, and whether the title is narrower than its words need. */
function titleRoom(page: Page) {
  return page.evaluate(() => {
    const area = document.querySelector('main [data-page-title]')!
    const h1 = area.querySelector('h1')!
    const painted: DOMRect[] = [area.getBoundingClientRect()]
    for (const el of area.querySelectorAll('h1, p, span[aria-hidden="true"]')) {
      const range = document.createRange()
      range.selectNodeContents(el)
      painted.push(...range.getClientRects(), el.getBoundingClientRect())
    }
    const hit = (a: DOMRect, b: DOMRect) => a.left < b.right - 1 && b.left < a.right - 1 && a.top < b.bottom - 1 && b.top < a.bottom - 1
    const covering = [...document.querySelectorAll<HTMLElement>('main a, main button')]
      .filter((el) => !area.contains(el) && el.offsetParent !== null)
      .filter((el) => painted.some((p) => p.width > 0 && hit(el.getBoundingClientRect(), p)))
      .map((el) => (el.getAttribute('aria-label') || el.textContent || '').trim())
    const probe = document.createElement('span')
    probe.style.cssText = 'position:absolute;visibility:hidden;white-space:nowrap'
    probe.style.font = getComputedStyle(h1).font
    probe.textContent = h1.textContent
    document.body.append(probe)
    const natural = probe.getBoundingClientRect().width
    probe.remove()
    const room = document.querySelector('main')!.clientWidth - 64
    return {
      covering,
      squeezed: h1.clientWidth + 1 < Math.min(natural, room) || h1.scrollWidth > h1.clientWidth + 1,
      pageScrollsSideways: document.documentElement.scrollWidth > document.documentElement.clientWidth,
    }
  })
}

test('no button covers the page title, from 700 to 1280 px, on the pages with the most buttons', async ({ page, request }) => {
  test.setTimeout(240_000)
  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Title School ${run}`, subdomain: `title-${run}`,
    adminFirstName: 'Kavya', adminLastName: 'Menon', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: t } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', t, { name: 'Grade 4', numericLevel: 4 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, t, { name: 'B', capacity: 40 })
  // A long name, so the title needs its room.
  const student = await call<{ id: string }>(request, 'post', '/students', t, {
    firstName: 'Venkata Subrahmanya', lastName: 'Lakshminarayanan', dateOfBirth: '2016-03-01', gender: 'MALE',
    admissionDate: '2026-06-01', sectionId: section.id,
    guardians: [{ firstName: 'Radha', lastName: 'Lakshminarayanan', phone: '+919845000611', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const staff = await call<{ id: string }>(request, 'post', '/staff', t, {
    firstName: 'Meenakshi', lastName: 'Sundararajan', gender: 'FEMALE', phone: '+919845012611', designation: 'Teacher',
    staffType: 'TEACHING', joiningDate: '2024-06-01', basicSalary: '30000.00',
  })

  await page.setViewportSize({ width: 1280, height: 900 })
  await page.goto('/login?as=staff')
  await page.getByLabel('Email', { exact: true }).fill(admin.email)
  await page.getByLabel('Password', { exact: true }).fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  const pages = ['/students', `/students/${student.id}`, '/staff', `/staff/${staff.id}`, '/fees/invoices', '/exams', '/notices/manage']
  const problems: string[] = []
  for (const width of [700, 768, 900, 1024, 1280]) {
    await page.setViewportSize({ width, height: 900 })
    for (const path of pages) {
      await page.goto(path)
      // Attached, not visible: a title squeezed to nothing is what this test is here to catch.
      await expect(page.locator('main [data-page-title] h1')).toBeAttached()
      await page.waitForLoadState('networkidle')
      const r = await titleRoom(page)
      const where = `${width}px ${path.replace(/[0-9a-f-]{36}/, ':id')}`
      if (r.covering.length) problems.push(`${where}: covered by ${r.covering.join(', ')}`)
      if (r.squeezed) problems.push(`${where}: title squeezed`)
      if (r.pageScrollsSideways) problems.push(`${where}: the page scrolls sideways`)
    }
  }
  expect(problems).toEqual([])

  // Where there is no room beside the title, the buttons wrap below it, all still there and usable.
  await page.setViewportSize({ width: 1024, height: 900 })
  await page.goto(`/students/${student.id}`)
  const title = page.getByRole('heading', { level: 1, name: 'Venkata Subrahmanya Lakshminarayanan' })
  await expect(title).toBeVisible()
  const titleBox = (await title.boundingBox())!
  for (const name of ['Print admission form', 'Admission receipt (PDF)', 'ID card', 'Edit', 'Archive']) {
    const button = page.getByRole('main').getByRole('button', { name, exact: true }).or(page.getByRole('main').getByRole('link', { name, exact: true })).first()
    await expect(button, name).toBeVisible()
    expect((await button.boundingBox())!.y, `${name} sits below the title`).toBeGreaterThan(titleBox.y + titleBox.height)
  }
})
