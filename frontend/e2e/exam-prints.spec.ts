import { expect, test, type APIRequestContext } from '@playwright/test'

/**
 * STEP 2F-a: the exam printouts, from the exams and results screens.
 *
 * Grade 5 A: Ravi (roll 1), Asha (roll 2), Kiran (roll 3). Two papers in the
 * Half-Yearly; Kiran misses Mathematics. After publishing: the date sheet,
 * admit cards, a marksheet with "Absent" and attendance, and the tabulation
 * sheet with its position holders. Then the school switches positions on, and
 * the marksheet shows Ravi first. Kiran's result is Incomplete: no pass, fail
 * or position until the missed paper is entered.
 */

const API = 'http://localhost:8080/api/v1'
const run = Date.now().toString(36)
const admin = { email: `exam+${run}@e2e.test`, password: 'ExamPrints-Pass-2026' }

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

test('date sheet, admit cards, marksheet and tabulation sheet', async ({ page, request }) => {
  const now = new Date()
  const daysAgo = (n: number) => iso(new Date(now.getFullYear(), now.getMonth(), now.getDate() - n))

  await call(request, 'post', '/auth/register-school', undefined, {
    schoolName: `Exam School ${run}`, subdomain: `exam-${run}`,
    adminFirstName: 'Meena', adminLastName: 'Rao', adminEmail: admin.email, password: admin.password,
  })
  const { accessToken: token } = await call<{ accessToken: string }>(request, 'post', '/auth/login', undefined, admin)

  const grade = await call<{ id: string }>(request, 'post', '/academics/classes', token, { name: 'Grade 5', numericLevel: 5 })
  const section = await call<{ id: string }>(request, 'post', `/academics/classes/${grade.id}/sections`, token, { name: 'A', capacity: 40 })
  const subject = async (name: string, code: string) => {
    const s = await call<{ id: string }>(request, 'post', '/academics/subjects', token, { name, code, subjectType: 'CORE' })
    await call(request, 'post', `/academics/classes/${grade.id}/subjects`, token, { subjectId: s.id, maxMarks: 100, passingMarks: 40, elective: false })
    return s
  }
  const maths = await subject('Mathematics', 'MATH')
  const science = await subject('Science', 'SCI')

  const admit = (firstName: string, roll: string, phone: string) => call<{ id: string }>(request, 'post', '/students', token, {
    firstName, lastName: 'Rao', dateOfBirth: '2015-06-01', gender: 'FEMALE', admissionDate: daysAgo(30),
    sectionId: section.id, rollNumber: roll,
    guardians: [{ firstName: 'Lata', lastName: 'Rao', phone, relationship: 'MOTHER', primary: true, emergencyContact: true, canPickup: true }],
  })
  const ravi = await admit('Ravi', '1', '+919845000401')
  const asha = await admit('Asha', '2', '+919845000402')
  const kiran = await admit('Kiran', '3', '+919845000403')

  const exam = await call<{ id: string }>(request, 'post', '/exams', token, {
    name: 'Half-Yearly', examType: 'MIDTERM', weightage: '100.00', startDate: daysAgo(5), endDate: daysAgo(1),
  })
  const paper = (subjectId: string, date: string, startTime?: string, room?: string) =>
    call<{ id: string }>(request, 'post', `/exams/${exam.id}/schedules`, token, {
      classId: grade.id, subjectId, examDate: date, startTime, endTime: startTime ? '12:30' : undefined,
      maxMarks: '100.00', passingMarks: '40.00', room,
    })
  const mathsPaper = await paper(maths.id, daysAgo(3), '09:30', 'Hall A')
  const sciencePaper = await paper(science.id, daysAgo(5))
  const marks = (scheduleId: string, entries: unknown[]) =>
    call(request, 'post', `/results/marks?sectionId=${section.id}`, token, { scheduleId, marks: entries })
  await marks(mathsPaper.id, [
    { studentId: ravi.id, marksObtained: '90', absent: false },
    { studentId: asha.id, marksObtained: '90', absent: false },
    { studentId: kiran.id, absent: true, remarks: 'Fever' },
  ])
  await marks(sciencePaper.id, [
    { studentId: ravi.id, marksObtained: '80', absent: false },
    { studentId: asha.id, marksObtained: '70', absent: false },
    { studentId: kiran.id, marksObtained: '50', absent: false },
  ])
  await call(request, 'post', '/attendance/mark', token, {
    // Two days ago, or three if that was a Sunday (not a working day): inside the exam window either way.
    sectionId: section.id, date: new Date(now.getFullYear(), now.getMonth(), now.getDate() - 2).getDay() === 0 ? daysAgo(3) : daysAgo(2),
    override: true,
    records: [ravi, asha, kiran].map((s) => ({ studentId: s.id, status: 'PRESENT' })),
  })
  await call(request, 'post', `/exams/${exam.id}/publish`, token)

  // ------------------------------------------------------------ the screens
  const errors: string[] = []
  page.on('pageerror', (e) => errors.push(e.message))
  await page.goto('/login')
  await page.getByLabel('Email').fill(admin.email)
  await page.getByLabel('Password').fill(admin.password)
  await page.getByRole('button', { name: /sign in/i }).click()
  await expect(page).not.toHaveURL(/\/login/)

  await page.goto('/exams')
  await page.getByRole('button', { name: 'Papers' }).click()

  // Date sheet.
  const [dateSheet] = await Promise.all([
    page.context().waitForEvent('page'),
    page.getByRole('link', { name: /Date sheet/ }).click(),
  ])
  const mathsRow = dateSheet.getByRole('region', { name: 'Grade 5' }).getByRole('row', { name: /Mathematics/ })
  await expect(mathsRow).toContainText('09:30–12:30')
  await expect(mathsRow).toContainText('Hall A')
  await dateSheet.close()

  // Admit cards for Grade 5.
  await page.getByLabel('Admit cards for class').selectOption({ label: 'Grade 5' })
  const [cards] = await Promise.all([
    page.context().waitForEvent('page'),
    page.getByRole('link', { name: /^Admit cards$/ }).click(),
  ])
  await expect(cards.getByRole('region', { name: /^Admit card for/ })).toHaveCount(3)
  await expect(cards.getByRole('region', { name: 'Admit card for Kiran Rao' })).toContainText('Mathematics')
  await cards.close()

  // Results, then the marksheets and the tabulation sheet.
  await page.goto(`/exams/results?examId=${exam.id}&sectionId=${section.id}`)
  const [sheets] = await Promise.all([
    page.context().waitForEvent('page'),
    page.getByRole('link', { name: /^Marksheets$/ }).click(),
  ])
  const kiranSheet = sheets.getByRole('region', { name: 'Marksheet for Kiran Rao' })
  await expect(kiranSheet.getByRole('row', { name: /Mathematics/ })).toContainText('Absent')
  // Only one day is in the register, so it counts against the recorded day,
  // and the missed paper makes the result Incomplete.
  await expect(kiranSheet).toContainText('1 present of 1 recorded days')
  await expect(kiranSheet).toContainText('Incomplete')
  await expect(kiranSheet).not.toContainText('Position in section')
  await sheets.close()

  const [tab] = await Promise.all([
    page.context().waitForEvent('page'),
    page.getByRole('link', { name: /Tabulation sheet/ }).click(),
  ])
  await expect(tab.getByRole('listitem').first()).toHaveText(/^1st Ravi Rao/)
  await expect(tab.getByRole('row', { name: /Kiran Rao/ })).toContainText('AB')
  await expect(tab.getByRole('row', { name: /Kiran Rao/ })).toContainText('Incomplete')
  await expect(tab.getByRole('listitem')).toHaveCount(2)
  await tab.close()

  // The school chooses to print positions.
  await page.goto('/exams')
  await page.getByRole('checkbox', { name: /Show each student's position on marksheets/ }).check()
  await expect(page.getByRole('checkbox', { name: /Show each student's position/ })).toBeChecked()
  await page.goto(`/print/marksheets/${exam.id}?sectionId=${section.id}&studentId=${ravi.id}`)
  await expect(page.getByRole('region', { name: 'Marksheet for Ravi Rao' })).toContainText('1 of 3')

  expect(errors).toEqual([])
})
