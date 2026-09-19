/**
 * Types mirroring the backend API contract.
 *
 * These are kept deliberately in step with the Java DTOs. When a backend DTO
 * changes, this file changes in the same commit -- that is what keeps the
 * two halves of the monorepo honest with each other.
 */

/** Stable, machine-readable error codes. Mirrors Java `ErrorCode`. */
export type ApiErrorCode =
  | 'VALIDATION_FAILED'
  | 'MALFORMED_REQUEST'
  | 'RESOURCE_NOT_FOUND'
  | 'DUPLICATE_RESOURCE'
  | 'BUSINESS_RULE_VIOLATION'
  | 'CONCURRENT_MODIFICATION'
  | 'INVALID_CREDENTIALS'
  | 'TOKEN_EXPIRED'
  | 'TOKEN_INVALID'
  | 'ACCOUNT_LOCKED'
  | 'ACCOUNT_SUSPENDED'
  | 'SCHOOL_SUSPENDED'
  | 'ACCESS_DENIED'
  | 'PLAN_LIMIT_EXCEEDED'
  | 'RATE_LIMIT_EXCEEDED'
  | 'INTERNAL_ERROR'

export interface ApiFieldError {
  field: string
  message: string
  rejectedValue?: unknown
}

/** The single error shape returned by every endpoint. Mirrors Java `ApiError`. */
export interface ApiErrorBody {
  timestamp: string
  status: number
  error: ApiErrorCode
  message: string
  path: string
  /** Present only on 5xx -- quote this when reporting a problem. */
  correlationId?: string
  /** Present only on validation failures. */
  fieldErrors?: ApiFieldError[]
}

/** The collection envelope returned by every list endpoint. */
export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
}

/** GET /api/v1/system/info */
export interface SystemInfo {
  application: string
  version: string
  status: string
  serverTime: string
}

/* -------------------------------------------------------------------------- */
/* Authentication                                                             */
/* -------------------------------------------------------------------------- */

export interface AuthenticatedUser {
  id: string
  email: string
  firstName: string
  lastName: string
  fullName: string
  roles: string[]
  permissions: string[]
  /** Absent for platform operators, who belong to no school. */
  schoolId?: string
  schoolName?: string
  platformUser: boolean
  mustChangePassword: boolean
}

export interface LoginResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  /** Access token lifetime, in seconds. */
  expiresIn: number
  user: AuthenticatedUser
}

export interface LoginRequest {
  email: string
  password: string
}

export interface RegisterSchoolRequest {
  schoolName: string
  subdomain: string
  adminFirstName: string
  adminLastName: string
  adminEmail: string
  password: string
  planCode?: string
}

export interface RegisterSchoolResponse {
  schoolId: string
  schoolName: string
  subdomain: string
  planCode: string
  adminUserId: string
  adminEmail: string
  message: string
}

/* -------------------------------------------------------------------------- */
/* School administration                                                      */
/* -------------------------------------------------------------------------- */

export type DayOfWeek =
  | 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY'
  | 'FRIDAY' | 'SATURDAY' | 'SUNDAY'

export type SchoolStatus = 'TRIAL' | 'ACTIVE' | 'PAST_DUE' | 'SUSPENDED' | 'CANCELLED'

export interface SchoolSettings {
  workingDays: DayOfWeek[]
  weekStartsOn: DayOfWeek
  dateFormat?: string
  admissionNumberPrefix?: string
}

export interface School {
  id: string
  name: string
  code: string
  subdomain: string
  status: SchoolStatus
  trialEndsAt?: string
  email?: string
  phone?: string
  address?: string
  city?: string
  country?: string
  logoUrl?: string
  timezone: string
  currency: string
  locale: string
  settings: SchoolSettings
}

export type UpdateSchoolRequest = Omit<
  School, 'id' | 'code' | 'subdomain' | 'status' | 'trialEndsAt'
>

export interface Campus {
  id: string
  name: string
  code: string
  address?: string
  city?: string
  phone?: string
  email?: string
  primary: boolean
  active: boolean
}

export type CampusRequest = Omit<Campus, 'id' | 'active'>

export interface AcademicSession {
  id: string
  name: string
  startDate: string
  endDate: string
  current: boolean
}

export type AcademicSessionRequest = Pick<AcademicSession, 'name' | 'startDate' | 'endDate'>

export interface SetupTask {
  key: string
  label: string
  description: string
  done: boolean
  available: boolean
  actionPath: string
}

export interface Dashboard {
  school: {
    name: string
    code: string
    status: SchoolStatus
    currency: string
    timezone: string
    profileComplete: boolean
  }
  subscription: {
    planCode: string
    planName: string
    maxStudents?: number
    maxCampuses: number
    trialEndsAt?: string
    daysRemainingInTrial?: number
  }
  usage: {
    campuses: number
    maxCampuses: number
    activeUsers: number
    academicSessions: number
  }
  currentSession?: AcademicSession
  setupTasks: SetupTask[]
}
