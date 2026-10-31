import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

/**
 * The students list: sorting by its headers, the row's actions (the "⋯" menu
 * on a narrow table, coloured icons on a medium one, coloured buttons with
 * words on a wide one), and the table staying on screen beside the sidebar.
 *
 * Grade 2 and Grade 10 (which sorts before "Grade 2" as text, but comes after
 * it in the school), and one student not yet placed. Meera's mother has a
 * portal login; her password is reset from the row's Reset password button,
 * then she signs in with the new one.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `list+${run}@e2e.test`, password: 'Students-Pass-2026' }
const mother = { email: `meera.mum+${run}@e2e.test`, password: 'First-Pass-2026' }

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

/** The names in the table, top to bottom. */
async function order(page: Page): Promise<string[]> {
  return page.locator('table tbody tr td:first-child a').allTextContents()
}

test('sort by class and age, open a student from the row, reset a parent password from its More menu, and fit beside the sidebar', async ({ page, request }) => {
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `List School ${run}`, subdomain: `list-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  const section = async (className: string, level: number) => {
    const c = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: className, numericLevel: level })
    return call<{ id: string }>(request, 'post', `/academics/classes/${c.id}/sections`, token, { name: 'A', capacity: 40 })
  }
  const two = await section('Grade 2', 2)
  const ten = await section('Grade 10', 10)

  const admit = (firstName: string, born: string, sectionId: string | null, phone: string) =>
    call<{ id: string; guardians: { id: string }[] }>(request, 'post', '/students', token, {
      firstName, lastName: 'Rao', dateOfBirth: born, gender: 'FEMALE', admissionDate: today, sectionId,
      guardians: [{ firstName: `${firstName}'s`, lastName: 'Mother', phone, relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
    })
  await admit('Arjun', '2010-05-05', ten.id, '+919845000201')
  const meera = await admit('Meera', '2016-06-06', two.id, '+919845000202')
  await admit('Bina', '2018-01-01', null, '+919845000203')
  await call(request, 'post', `/portal-accounts/guardians/${meera.guardians[0]!.id}`, token, {
    email: mother.email, initialPassword: mother.password, linkExistingAccount: false,
  })

  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.setViewportSize({ width: 768, height: 1000 })
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await page.goto('/students')

  // --------------------------------------------------------------- sorting
  await expect.poll(() => order(page)).toEqual(['Arjun Rao', 'Bina Rao', 'Meera Rao'])
  await page.getByRole('button', { name: /^Class/ }).click()
  await expect.poll(() => order(page)).toEqual(['Meera Rao', 'Arjun Rao', 'Bina Rao'])
  await page.getByRole('button', { name: /^Class/ }).click()
  await expect.poll(() => order(page)).toEqual(['Arjun Rao', 'Meera Rao', 'Bina Rao'])
  await page.getByRole('button', { name: /^Age/ }).click()
  await expect.poll(() => order(page)).toEqual(['Bina Rao', 'Meera Rao', 'Arjun Rao'])
  await expect(page.getByRole('columnheader', { name: /Age/ })).toHaveAttribute('aria-sort', 'ascending')

  // ------------------------------------------ a narrow table, at 700 px
  // The status sits under each name (no Status column); Edit and More in
  // their own last column; nothing scrolls sideways.
  await page.setViewportSize({ width: 700, height: 1000 })
  await expect(page.getByRole('columnheader', { name: 'Status' })).toHaveCount(0)
  const meeraRow = page.getByRole('row', { name: /Meera Rao/ })
  const nameCell = meeraRow.getByRole('cell').first()
  await expect(nameCell.getByText('Active')).toBeVisible()
  await expect(page.getByRole('columnheader').last()).toHaveText('Actions')
  await expect(meeraRow.getByRole('cell').last().getByRole('link', { name: 'Edit Meera Rao' })).toBeVisible()
  await expect(meeraRow.getByRole('cell').last().getByRole('button', { name: 'More actions for Meera Rao' })).toBeVisible()
  const overflow = await page.evaluate<{ page: number; table: number }>(`(() => {
    const box = document.querySelector('table').parentElement
    return { page: document.documentElement.scrollWidth - document.documentElement.clientWidth,
             table: box.scrollWidth - box.clientWidth }
  })()`)
  expect(overflow).toEqual({ page: 0, table: 0 })

  // ---------------------------------------- the row's "More" menu
  // The last row's menu opens fully on screen.
  const lastMore = page.getByRole('button', { name: /^More actions for / }).last()
  await lastMore.click()
  const menu = page.getByRole('menu')
  await expect(menu).toBeVisible()
  const box = (await menu.boundingBox())!
  expect(box.x).toBeGreaterThanOrEqual(0)
  expect(box.x + box.width).toBeLessThanOrEqual(700)
  expect(box.y + box.height).toBeLessThanOrEqual(1000)
  await page.keyboard.press('Escape')
  await expect(menu).toBeHidden()

  // Edit on the row goes where it says, and back.
  await page.getByRole('link', { name: 'Edit Arjun Rao' }).click()
  await expect(page).toHaveURL(/\/students\/[0-9a-f-]{36}\/edit$/)
  await page.goBack()
  await expect(page.getByRole('row', { name: /Meera Rao/ })).toBeVisible()

  // A click on an empty part of the row (its class) opens the profile, and back.
  await page.getByRole('row', { name: /Meera Rao/ }).getByText('Grade 2 A').click()
  await expect(page).toHaveURL(/\/students\/[0-9a-f-]{36}$/)
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Meera Rao')
  await page.goBack()
  await expect(page.getByRole('row', { name: /Meera Rao/ })).toBeVisible()

  // ---------------------------- reset from the row's More menu, on a wide table
  await page.setViewportSize({ width: 1600, height: 1000 })
  await page.getByRole('button', { name: 'More actions for Meera Rao' }).click()
  await page.getByRole('menuitem', { name: 'Reset portal password' }).click()
  const dialog = page.getByRole('dialog', { name: 'Reset a portal password' })
  await expect(dialog).toContainText(mother.email)
  await dialog.getByRole('button', { name: "Reset password for Meera's Mother" }).click()
  await page.getByLabel(/Temporary password/).fill('Reset-Pass-2026')
  await page.getByRole('button', { name: 'Reset password' }).click()
  await expect(page.getByRole('dialog', { name: 'Temporary password set' })).toContainText('Reset-Pass-2026')
  await page.getByRole('button', { name: 'Done' }).click()
  // Working in the dialog opened from the row did not open the profile behind it.
  await expect(page).toHaveURL(/\/students$/)

  // The new password works; the old one does not.
  const old = await request.post(`${API}/auth/login`, { data: { email: mother.email, password: mother.password } })
  expect(old.status()).toBe(401)
  const fresh = await request.post(`${API}/auth/login`, { data: { email: mother.email, password: 'Reset-Pass-2026' } })
  expect(fresh.ok()).toBe(true)

  // ------------------------------- the actions and the columns, by width
  // Nothing scrolls sideways at any of these widths, and every row has the
  // same Edit and More whatever the room (Step C: no icons-only or "⋯"
  // layouts). From 1280 up the narrow columns keep their own widths and the
  // leftover goes to Student and Primary guardian, so Age sits beside Class.
  for (const width of [700, 768, 800, 1024, 1280, 1366, 1600]) {
    await page.setViewportSize({ width, height: 1000 })
    const row = page.getByRole('row', { name: /Meera Rao/ })
    const actions = row.getByRole('cell').last()
    await expect(actions.getByRole('link', { name: 'Edit Meera Rao' })).toHaveText('Edit')
    await expect(actions.getByRole('button', { name: 'More actions for Meera Rao' })).toHaveText('More')
    // Only that one set: no hidden copies, and no View (the row opens the profile).
    await expect(actions.getByRole('link')).toHaveCount(1)
    await expect(actions.getByRole('button')).toHaveCount(1)
    const m = await page.evaluate<{ page: number; table: number; cols: Record<string, number>; gap: number }>(`(() => {
      const box = document.querySelector('table').parentElement
      const cols = {}
      for (const th of document.querySelectorAll('thead th')) cols[th.textContent.trim()] = Math.round(th.getBoundingClientRect().width)
      const ths = [...document.querySelectorAll('thead th')]
      const cls = ths.find((t) => t.textContent.trim() === 'Class')
      const age = ths.find((t) => t.textContent.trim() === 'Age')
      const ageText = age.querySelector('button').getBoundingClientRect()
      return { page: document.documentElement.scrollWidth - document.documentElement.clientWidth,
               table: box.scrollWidth - box.clientWidth, cols,
               gap: Math.round(ageText.left - cls.getBoundingClientRect().left) }
    })()`)
    console.log(width, JSON.stringify(m))
    expect({ width, page: m.page, table: m.table }).toEqual({ width, page: 0, table: 0 })
    if (width >= 1280) {
      // Just wide enough for their content (Age: its header).
      expect(m.cols['Admission no.']).toBe(170)
      expect(m.cols['Class']).toBe(110)
      expect(m.cols['Age']).toBeLessThanOrEqual(80)
      // Age's label starts one Class column after Class's, beside it.
      expect(m.gap).toBeLessThanOrEqual(110 + 24)
    }
  }

  // The buttons go where they say.
  await page.getByRole('link', { name: 'Edit Arjun Rao' }).click()
  await expect(page).toHaveURL(/\/students\/[0-9a-f-]{36}\/edit$/)

  expect(errors).toEqual([])
})
