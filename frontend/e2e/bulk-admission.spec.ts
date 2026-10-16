import { expect, test, type APIRequestContext } from '@playwright/test'
import writeXlsxFile from 'write-excel-file/node'

/**
 * STEP 2B-b: admitting a section from an Excel file.
 *
 * Grade 5 A already has Riya Menon, whose mother Anita is on file. The office
 * downloads the sample, fills in four children -- Meera and her brother Arjun
 * (one mother, her phone typed once as text and once as an Excel number),
 * Riya's brother Rohan, and Kabir with an impossible date of birth -- checks
 * the file, sees the mistake by row and column, fixes it, checks again, keeps
 * Anita as the same mother, and admits all four.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `bulk+${run}@e2e.test`, password: 'Bulk-Admit-2026' }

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

const HEADERS = ['First name *', 'Last name *', 'Gender *', 'Date of birth *', 'Roll no.',
  'Parent 1 relationship *', 'Parent 1 first name *', 'Parent 1 last name *', 'Parent 1 phone *']

/** A workbook of these children; a phone given as a number is stored as an Excel number. */
function workbook(children: (string | number)[][]): Promise<Buffer> {
  return writeXlsxFile([HEADERS, ...children]).toBuffer()
}

test('the office admits a section from an Excel file, after fixing what the preview shows', async ({ page, request }) => {
  const now = new Date()
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Bulk School ${run}`, subdomain: `bulk-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)
  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, token, { name: 'A', capacity: 40 })
  const riya = await call<{ guardians: { id: string }[] }>(request, 'post', '/students', token, {
    firstName: 'Riya', lastName: 'Menon', dateOfBirth: '2012-03-01', gender: 'FEMALE', admissionDate: today, sectionId: section.id,
    guardians: [{ firstName: 'Anita', lastName: 'Menon', phone: '+91 98450 99999', relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const anita = riya.guardians[0]!.id

  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))

  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  await page.goto('/students')
  await page.getByRole('button', { name: 'Admit from Excel' }).click()
  await expect(page).toHaveURL(/\/students\/bulk$/)

  // The sample file.
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download sample file' }).click(),
  ])
  expect(download.suggestedFilename()).toBe('bulk-admission-sample.xlsx')

  // A file with a mistake.
  const children = (kabirBorn: string) => [
    ['Meera', 'Iyer', 'F', '15-06-2015', '1', 'Mother', 'Lata', 'Iyer', '98450 11111'],
    ['Arjun', 'Iyer', 'm', '15-06-2014', '2', 'Mother', 'Lata', 'Iyer', 9845011111],
    ['Rohan', 'Menon', 'Male', '10-01-2015', '3', 'Mother', 'Anita', 'Menon', 9845099999],
    ['Kabir', 'Shah', 'M', kabirBorn, '4', 'Father', 'Raj', 'Shah', '+91 98450 33333'],
  ]
  await page.getByLabel('Class and section').selectOption({ label: 'Grade 5 - A (1 of 40)' })
  await page.getByLabel('Excel file (.xlsx)').setInputFiles({
    name: 'grade5a.xlsx', mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    buffer: await workbook(children('31-02-2015')),
  })
  await page.getByRole('button', { name: 'Check the file' }).click()
  await expect(page.getByText('The file has problems. Nothing has been saved.')).toBeVisible()
  await expect(page.getByRole('row', { name: /Kabir Shah/ })).toContainText('Date of birth: "31-02-2015" is not a date')
  await expect(page.getByRole('button', { name: 'Admit 4 students' })).toBeDisabled()

  // Fixed, and checked again.
  await page.getByLabel('Excel file (.xlsx)').setInputFiles({
    name: 'grade5a.xlsx', mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    buffer: await workbook(children('28-02-2015')),
  })
  await page.getByRole('button', { name: 'Check the file' }).click()
  await expect(page.getByText('4 students ready to admit into Grade 5 - A')).toBeVisible()
  // Anita is on file, with Riya: kept as the same mother.
  await expect(page.getByRole('radio', { name: /The same person as Anita Menon/ })).toBeChecked()
  await expect(page.getByText(/parent of Riya Menon/)).toBeVisible()

  await page.getByRole('button', { name: 'Admit 4 students' }).click()
  await expect(page.getByText('Admitted 4 students into Grade 5 - A')).toBeVisible()
  await expect(page.getByRole('link', { name: 'Arjun Iyer' })).toBeVisible()

  // The school's records: siblings share one new mother; Rohan's is Anita.
  const list = await call<{ content: { id: string; fullName: string }[] }>(request, 'get', '/students?page=0&size=10', token)
  const id = (name: string) => list.content.find((s) => s.fullName === name)!.id
  const detail = (name: string) => call<{ guardians: { id: string; phone: string }[] }>(request, 'get', `/students/${id(name)}`, token)
  const [meera, arjun, rohan] = await Promise.all([detail('Meera Iyer'), detail('Arjun Iyer'), detail('Rohan Menon')])
  expect(arjun.guardians[0]!.id).toBe(meera.guardians[0]!.id)
  expect(meera.guardians[0]!.phone).toBe('98450 11111')
  expect(rohan.guardians.map((g) => g.id)).toEqual([anita])
  expect(list.content).toHaveLength(5)

  expect(errors).toEqual([])
})
