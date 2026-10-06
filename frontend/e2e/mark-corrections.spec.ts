import { expect, test, type APIRequestContext } from '@playwright/test'

/**
 * Correcting a mark on a published exam.
 *
 * Grade 5 A sits Mathematics; Ravi scores 80 and Kiran is absent, so after
 * publishing Kiran is Incomplete with no position. Kiran's mother has a
 * portal login. The admin completes his paper with 95 and a reason: Kiran
 * becomes a Pass and first, the row is tagged Corrected with its history, and
 * his mother finds "Result updated" among her notifications.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `fix+${run}@e2e.test`, password: 'Corrections-Pass-2026' }
const mother = { email: `kiran.mum+${run}@e2e.test`, password: 'Mother-Pass-2026' }

async function call<T>(api: APIRequestContext, method: 'get' | 'post' | 'put', path: string, token?: string, data?: unknown): Promise<T> {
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

test('an admin completes a missed paper on a published exam; the result, the record and the family follow', async ({ page, request }) => {
  const now = new Date()
  const daysAgo = (n: number) => iso(new Date(now.getFullYear(), now.getMonth(), now.getDate() - n))

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Fix School ${run}`, subdomain: `fix-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, token, { name: 'A', capacity: 40 })
  const maths = await call<{ id: string }>(request, 'post', '/academics/subjects', token, { name: 'Mathematics', code: 'MATH', subjectType: 'CORE' })
  await call(request, 'post', `/academics/classes/${grade.id}/subjects`, token, { subjectId: maths.id, maxMarks: 100, passingMarks: 40, elective: false })
  const admit = (firstName: string, roll: string, phone: string) =>
    call<{ id: string; guardians: { id: string }[] }>(request, 'post', '/students', token, {
      firstName, lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'MALE', admissionDate: daysAgo(30),
      sectionId: section.id, rollNumber: roll,
      guardians: [{ firstName: 'Lata', lastName: firstName, phone, relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
    })
  const ravi = await admit('Ravi', '1', '+919845000601')
  const kiran = await admit('Kiran', '2', '+919845000602')
  const kiranMother = kiran.guardians[0]!.id
  await call(request, 'post', `/portal-accounts/guardians/${kiranMother}`, token, {
    email: mother.email, initialPassword: mother.password, linkExistingAccount: false,
  })
  await call(request, 'put', `/portal-accounts/links/${kiran.id}/${kiranMother}`, token, { portalAccess: true })

  const exam = await call<{ id: string }>(request, 'post', '/exams', token, {
    name: 'Half-Yearly', examType: 'MIDTERM', weightage: '100.00', startDate: daysAgo(5), endDate: daysAgo(1),
  })
  const paper = await call<{ id: string }>(request, 'post', `/exams/${exam.id}/schedules`, token, {
    classId: grade.id, subjectId: maths.id, examDate: daysAgo(3), maxMarks: '100.00', passingMarks: '40.00',
  })
  await call(request, 'post', `/results/marks?sectionId=${section.id}`, token, {
    scheduleId: paper.id,
    marks: [
      { studentId: ravi.id, marksObtained: '80', absent: false },
      { studentId: kiran.id, absent: true, remarks: 'Fever' },
    ],
  })
  await call(request, 'post', `/exams/${exam.id}/publish`, token)

  // ------------------------------------------------------------- the screen
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await page.goto(`/exams/results?examId=${exam.id}&sectionId=${section.id}`)

  const kiranRow = page.getByRole('row', { name: /Kiran Rao/ })
  await expect(kiranRow).toContainText('Incomplete')

  await kiranRow.getByRole('button', { name: 'Correct a mark for Kiran Rao' }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByLabel('Paper')).toContainText('Mathematics — now Absent')
  await dialog.getByLabel(/New mark/).fill('95')
  await dialog.getByLabel('Reason').fill('Sat the paper late, with permission')
  await dialog.getByRole('button', { name: 'Save correction' }).click()
  await expect(dialog).toBeHidden()

  // Recomputed: a Pass, and first.
  await expect(kiranRow).toContainText('Pass')
  await expect(kiranRow.getByRole('cell').first()).toHaveText('1')
  await expect(page.getByRole('row', { name: /Ravi Rao/ }).getByRole('cell').first()).toHaveText('2')

  // The record.
  await kiranRow.getByRole('button', { name: 'Corrections for Kiran Rao' }).click()
  const history = page.getByRole('dialog', { name: 'Corrections · Kiran Rao' })
  await expect(history).toContainText('Mathematics: Absent → 95.00')
  await expect(history).toContainText('Sat the paper late, with permission')
  await expect(history).toContainText('Meena Rao')
  await history.getByRole('button', { name: 'Done' }).click()

  // The family: Kiran's mother was told at publication, and again now.
  // She first changes the temporary password the school gave her, as the portal requires.
  const first = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, mother)
  const ownPassword = 'Her-Own-Pass-2026'
  await call(request, 'post', '/auth/change-password', first.accessToken, {
    currentPassword: mother.password, newPassword: ownPassword,
  })
  const { accessToken: motherToken } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined,
    { email: mother.email, password: ownPassword })
  const inbox = await call<{ content: { type: string; title: string; body: string }[] }>(request, 'get', '/notifications', motherToken)
  const types = inbox.content.map((n) => n.type)
  expect(types).toContain('RESULT_PUBLISHED')
  const corrected = inbox.content.find((n) => n.type === 'RESULT_CORRECTED')
  expect(corrected?.title).toBe('Result updated: Half-Yearly')
  expect(corrected?.body).toContain('Mathematics')

  expect(errors).toEqual([])
})
