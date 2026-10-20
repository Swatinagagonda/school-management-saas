import { expect, test, type APIRequestContext } from '@playwright/test'

/**
 * STEP 2B-c: an admission enquiry, from a walk-in to an admitted student.
 *
 * Lata Iyer walks in asking about Grade 5 for her daughter Meera. The office
 * records it, calls her back, books a visit, and admits Meera from the
 * enquiry: the admission form arrives filled in, the office adds only the
 * section and the admission date, and the enquiry and the student end up
 * pointing at each other.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `enq+${run}@e2e.test`, password: 'Enquiry-Admin-2026' }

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
const iso = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

test('record an enquiry, follow it up, and admit from it without typing anything twice', async ({ page, request }) => {
  const now = new Date()
  const today = iso(now)
  const tomorrow = iso(new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1))

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Enquiry School ${run}`, subdomain: `enq-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: 'Grade 5', numericLevel: 5 })
  await call(request, 'post', `/academics/classes/${grade.id}/sections`, token, { name: 'A', capacity: 40 })

  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.setViewportSize({ width: 1366, height: 900 })
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  // ------------------------------------------------- recorded from "+ New"
  await page.getByRole('button', { name: 'New' }).click()
  await page.getByRole('menuitem', { name: /New enquiry/ }).click()
  const form = page.getByRole('dialog', { name: 'New enquiry' })
  const child = form.getByRole('group', { name: 'The child' })
  const parent = form.getByRole('group', { name: 'The parent' })
  await child.getByLabel(/First name/).fill('Meera')
  await child.getByLabel(/Last name/).fill('Iyer')
  await child.getByLabel('Date of birth').fill('2015-06-15')
  await child.getByLabel('Gender').selectOption('Female')
  await child.getByLabel('Class wanted').selectOption('Grade 5')
  await parent.getByLabel(/First name/).fill('Lata')
  await parent.getByLabel(/Last name/).fill('Iyer')
  await parent.getByLabel('Relationship').selectOption('Mother')
  await parent.getByLabel(/Phone/).fill('+91 98450 11111')
  await form.getByLabel('Notes').fill('Elder sister in Grade 7')
  await form.getByRole('button', { name: 'Record enquiry' }).click()

  // The new enquiry opens straight away, numbered by the server.
  const dialog = page.getByRole('dialog', { name: 'Meera Iyer' })
  await expect(dialog).toContainText(/ENQ-\d{4}-000001/)
  await expect(dialog).toContainText('Elder sister in Grade 7')

  // ------------------------------------------------------------ followed up
  await dialog.getByRole('button', { name: 'Mark contacted' }).click()
  await expect(dialog.getByText('Contacted', { exact: true })).toBeVisible()
  await dialog.getByRole('button', { name: 'Book a visit' }).click()
  await dialog.getByLabel('Day of the visit').fill(tomorrow)
  await dialog.getByLabel('Time (optional)').fill('10:30')
  await dialog.getByRole('button', { name: 'Book visit' }).click()
  await expect(dialog).toContainText(/Visit on .* at 10:30/)
  await expect(page.getByRole('button', { name: /Meera Iyer, ENQ-.*, Visit booked/ })).toBeVisible()

  // ----------------------------------------------------------------- admit
  await dialog.getByRole('link', { name: 'Admit' }).click()
  await expect(page).toHaveURL(/\/students\/new\?enquiry=/)
  await expect(page.getByText(/Filled in from enquiry ENQ-/)).toBeVisible()
  // Nothing typed twice.
  await expect(page.locator('input[name="firstName"]')).toHaveValue('Meera')
  await expect(page.locator('input[name="lastName"]')).toHaveValue('Iyer')
  await expect(page.locator('input[name="dateOfBirth"]')).toHaveValue('2015-06-15')
  await expect(page.getByLabel('Class', { exact: true })).toHaveValue(grade.id)
  await expect(page.locator('input[name="guardians.0.firstName"]')).toHaveValue('Lata')
  await expect(page.locator('input[name="guardians.0.phone"]')).toHaveValue('+91 98450 11111')

  // Only what the enquiry could not know.
  await page.getByLabel('Section', { exact: true }).selectOption('A')
  await page.locator('input[name="admissionDate"]').fill(today)
  await page.getByRole('button', { name: 'Admit student' }).click()

  await expect(page).toHaveURL(/\/students\/[0-9a-f-]{36}$/)
  const studentId = page.url().split('/').pop()!
  await expect(page.getByRole('heading', { name: 'Meera Iyer' })).toBeVisible()
  const guardians = page.getByRole('heading', { name: 'Guardians' }).locator('xpath=ancestor::div[contains(@class, "rounded-xl")][1]')
  await expect(guardians.getByText('Lata Iyer', { exact: true })).toBeVisible()

  // ------------------------------------------------- the two point at each other
  await page.goto('/enquiries')
  await page.getByRole('button', { name: /^Admitted \(1\)/ }).click()
  await page.getByRole('button', { name: /Meera Iyer, ENQ-.*, Admitted/ }).click()
  const admitted = page.getByRole('dialog', { name: 'Meera Iyer' })
  const link = admitted.getByRole('link', { name: /Admitted as / })
  await expect(link).toHaveAttribute('href', `/students/${studentId}`)
  await expect(admitted.getByRole('button', { name: 'Mark contacted' })).toHaveCount(0)

  const list = await call<{ content: { id: string; status: string; studentId: string }[] }>(request, 'get', '/enquiries', token)
  expect(list.content).toHaveLength(1)
  expect(list.content[0]).toMatchObject({ status: 'ADMITTED', studentId })

  // Inside the app: a plain background, no artwork.
  await expect(page.locator('[data-illustration]:visible')).toHaveCount(0)
  expect(errors).toEqual([])
})
