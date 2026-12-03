import { apiClient } from '@/api/client'

/*
 * Admin access (2026-11-30): the principal chooses which features each school admin may use.
 * 2026-12-01, like the video the owner sent: smaller switches in groups, adding an admin, and their sign-in.
 */

export type AdminFeatureId =
  | 'DASHBOARD_FULL' | 'DASHBOARD_SELF'
  | 'FEES_VIEW' | 'FEES_COLLECT' | 'FEES_EDIT_PAYMENTS' | 'FEES_SETUP' | 'EXPENSES' | 'STAFF_SALARY'
  | 'ADMISSIONS' | 'REMOVE_STUDENTS' | 'ENQUIRIES'
  | 'STAFF_RECORDS' | 'STAFF_ATTENDANCE'
  | 'EXAMS' | 'MARKS' | 'PUBLISH_RESULTS'
  | 'REPORTS' | 'MESSAGES' | 'TIMETABLE' | 'SETTINGS' | 'ID_CARDS' | 'AI'

/** One school admin account and what is switched on for it. */
export interface AdminAccessAdmin {
  id: string
  name: string
  email: string
  phone: string | null
  /** Sign-in is on. */
  active: boolean
  features: AdminFeatureId[]
  /** Everything is switched on. */
  everything: boolean
  /** Where the photo is fetched (versioned), or null when there is none (V67). */
  photoUrl: string | null
  /** "Admin of" (V69): one campus, or null for All campuses. */
  campusId: string | null
  campusName: string | null
}

export interface AdminSwitch {
  id: AdminFeatureId
  label: string
  description: string
}

export interface AdminAccessPage {
  admins: AdminAccessAdmin[]
  /**
   * Headings (General, Fees & money, Students, Staff, Exams, School) and the switches under each. A `choice` group
   * (General: Dashboard details) is one dropdown: at most one on, and none on is "No money figures".
   */
  groups: { id: string; label: string; choice: boolean; switches: AdminSwitch[] }[]
  /** Open campuses for "Admin of"; the choice shows only when there is more than one. */
  campuses: { id: string; name: string }[]
  /** Switches a branch admin cannot have (Settings, AI): they change every campus. */
  wholeSchool: AdminFeatureId[]
  /** Students and staff with no campus: a branch admin does not see them. */
  noCampus: { students: number; staff: number }
}

export interface NewAdminRequest {
  firstName: string
  lastName: string
  email: string
  phone: string
  password: string
  /** "Admin of": one campus, or null for All campuses. */
  campusId: string | null
}

/** Where the page reads and sends: the principal's own school, or (Super Admin) one school. */
export interface AdminAccessApi {
  load: () => Promise<AdminAccessPage>
  save: (adminId: string, features: AdminFeatureId[], campusId: string | null) => Promise<AdminAccessAdmin>
  add: (admin: NewAdminRequest) => Promise<AdminAccessAdmin>
  signIn: (adminId: string, on: boolean) => Promise<AdminAccessAdmin>
  uploadPhoto: (adminId: string, file: File) => Promise<AdminAccessAdmin>
  /** A new password they must change at their next sign-in (2026-12-02); they are signed out. */
  resetPassword: (adminId: string, password: string) => Promise<AdminAccessAdmin>
}

function photoForm(file: File) {
  const form = new FormData()
  form.append('file', file)
  return form
}
// Explicit: the client's JSON default would otherwise serialise the form.
const MULTIPART = { headers: { 'Content-Type': 'multipart/form-data' } }

const admin = (id: string) => `/admin-access/${encodeURIComponent(id)}`

export const adminAccessApi: AdminAccessApi = {
  load: async () => (await apiClient.get<AdminAccessPage>('/admin-access')).data,
  save: async (adminId, features, campusId) => (await apiClient.put<AdminAccessAdmin>(admin(adminId), { features, campusId })).data,
  add: async (request) => (await apiClient.post<AdminAccessAdmin>('/admin-access', request)).data,
  signIn: async (adminId, on) => (await apiClient.put<AdminAccessAdmin>(`${admin(adminId)}/sign-in`, { on })).data,
  uploadPhoto: async (adminId, file) =>
    (await apiClient.post<AdminAccessAdmin>(`${admin(adminId)}/photo`, photoForm(file), MULTIPART)).data,
  resetPassword: async (adminId, password) =>
    (await apiClient.post<AdminAccessAdmin>(`${admin(adminId)}/password`, { temporaryPassword: password })).data,
}

/** The same, from the Super Admin's side: one school's admins (the fallback for a school with no principal). */
export function platformAdminAccessApi(schoolId: string): AdminAccessApi {
  const base = `/platform/schools/${encodeURIComponent(schoolId)}/admin-access`
  const one = (id: string) => `${base}/${encodeURIComponent(id)}`
  // The server gives the principal's photo path; the Super Admin reads it through the school's path.
  const fix = (a: AdminAccessAdmin): AdminAccessAdmin =>
    ({ ...a, photoUrl: a.photoUrl ? a.photoUrl.replace(/^\/admin-access\//, `${base}/`) : null })
  return {
    load: async () => {
      const page = (await apiClient.get<AdminAccessPage>(base)).data
      return { ...page, admins: page.admins.map(fix) }
    },
    save: async (adminId, features, campusId) => fix((await apiClient.put<AdminAccessAdmin>(one(adminId), { features, campusId })).data),
    add: async (request) => fix((await apiClient.post<AdminAccessAdmin>(base, request)).data),
    signIn: async (adminId, on) => fix((await apiClient.put<AdminAccessAdmin>(`${one(adminId)}/sign-in`, { on })).data),
    uploadPhoto: async (adminId, file) =>
      fix((await apiClient.post<AdminAccessAdmin>(`${one(adminId)}/photo`, photoForm(file), MULTIPART)).data),
    resetPassword: async (adminId, password) =>
      fix((await apiClient.post<AdminAccessAdmin>(`${one(adminId)}/password`, { temporaryPassword: password })).data),
  }
}
