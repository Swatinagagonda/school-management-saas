import { apiClient } from '../client'
import type { ClassBoard, ClassFees, MoneyFigures, StaffFigures, StudentFigures } from '../types'

/* The dashboard's figures. Each endpoint has its own permission, so the page
   asks only for what the signed-in role may see. */

export async function fetchMoneyFigures(): Promise<MoneyFigures> {
  const { data } = await apiClient.get<MoneyFigures>('/dashboard/money')
  return data
}

export async function fetchStudentFigures(): Promise<StudentFigures> {
  const { data } = await apiClient.get<StudentFigures>('/dashboard/students')
  return data
}

export async function fetchStaffFigures(): Promise<StaffFigures> {
  const { data } = await apiClient.get<StaffFigures>('/dashboard/staff')
  return data
}

/** Every section's register for a day; the school's today when omitted. */
export async function fetchClassBoard(date?: string): Promise<ClassBoard> {
  const { data } = await apiClient.get<ClassBoard>('/dashboard/classes', { params: date ? { date } : undefined })
  return data
}

/** One billing month's fees per section; this month when omitted. */
export async function fetchClassFees(month?: string): Promise<ClassFees> {
  const { data } = await apiClient.get<ClassFees>('/dashboard/class-fees', { params: month ? { month } : undefined })
  return data
}
