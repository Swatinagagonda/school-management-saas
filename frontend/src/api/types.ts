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
  /** Signed in, but still holding a password the school set (D4). */
  | 'PASSWORD_CHANGE_REQUIRED'
  | 'PLAN_LIMIT_EXCEEDED'
  /** The school's plan ended and the grace days passed: view and download only (2026-11-07). */
  | 'SCHOOL_READ_ONLY'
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
  /** Absent for a parent's or student's login that signs in by phone only. */
  email: string | null
  firstName: string
  lastName: string
  fullName: string
  roles: string[]
  permissions: string[]
  /** Absent for platform operators, who belong to no school. */
  schoolId?: string
  schoolName?: string
  /** ISO 4217 code; money on screen is formatted in it. */
  schoolCurrency?: string
  platformUser: boolean
  mustChangePassword: boolean
  /** The school's logo, "/settings/school/logo?v=…"; absent without one. */
  schoolLogoUrl?: string | null
  /** Linked to a staff record: someone who works here, with their own leave to ask for. */
  staffMember?: boolean
  /** Decides the school's leave (2026-12-07): the principal, or an admin in a school with no principal. */
  decidesLeave?: boolean
  /** Signed in to the read-only demo school (2026-11-09). */
  demoSchool?: boolean
  /** "Admin of" one campus (2026-12-01): the campus picker is fixed to it. Null or absent: every campus. */
  campusId?: string | null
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
  /** On every printout's letterhead when set (owner, 2026-11-06). */
  affiliationNumber?: string | null
  /** 11 digits. */
  udiseCode?: string | null
  /** A faint logo (or the school's name) behind every printout; on unless switched off. */
  printWatermark?: boolean
}

export interface School {
  id: string
  /** The permanent school ID, e.g. SCH001 (2026-11-07). Quote it when contacting us. */
  schoolId: string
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
  /** The principal's signature for ID cards: only those who configure the school can fetch it. */
  signatureUrl?: string
  timezone: string
  currency: string
  locale: string
  settings: SchoolSettings
}

export type UpdateSchoolRequest = Omit<
  School, 'id' | 'schoolId' | 'code' | 'subdomain' | 'status' | 'trialEndsAt' | 'logoUrl'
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

/* -------------------------------------------------------------------------- */
/* Students                                                                   */
/* -------------------------------------------------------------------------- */

export type Gender = 'MALE' | 'FEMALE' | 'OTHER'

export type StudentStatus =
  | 'ACTIVE' | 'INACTIVE' | 'GRADUATED' | 'TRANSFERRED' | 'WITHDRAWN'

export type Relationship =
  | 'FATHER' | 'MOTHER' | 'GUARDIAN' | 'GRANDPARENT' | 'SIBLING' | 'OTHER'

export interface GuardianResponse {
  id: string
  firstName: string
  lastName: string
  fullName: string
  phone: string
  alternatePhone?: string
  email?: string
  occupation?: string
  address?: string
  relationship: Relationship
  primary: boolean
  emergencyContact: boolean
  canPickup: boolean
  /** The parent asked not to receive SMS or WhatsApp alerts. */
  alertsOptOut: boolean
  /** The day the parent agreed to WhatsApp, or null. */
  whatsappAgreedOn: string | null
}

/** A parent already on file who may be the one being entered. */
export interface GuardianMatch {
  id: string
  firstName: string
  lastName: string
  fullName: string
  phone: string
  children: { id: string; fullName: string; admissionNumber: string }[]
}

export interface GuardianRequest {
  firstName: string
  lastName: string
  phone: string
  alternatePhone?: string
  email?: string
  occupation?: string
  address?: string
  relationship: Relationship
  primary: boolean
  emergencyContact: boolean
  canPickup: boolean
  /** Link this parent already on file instead of creating a new record. */
  existingGuardianId?: string
}

/** A row in the students list. Deliberately narrower than the detail view. */
export interface StudentSummary {
  id: string
  admissionNumber: string
  firstName: string
  lastName: string
  fullName: string
  gender: Gender
  dateOfBirth: string
  age: number
  status: StudentStatus
  campusName?: string
  primaryGuardianName?: string
  primaryGuardianPhone?: string
  /** FATHER, MOTHER, GUARDIAN, ...: how the main guardian is related. */
  primaryGuardianRelationship?: string
  /** When and why they left; absent while at the school. */
  leftOn?: string | null
  leavingReason?: string | null
  /** Current-session placement, when enrolled. */
  className?: string
  sectionName?: string
  photoUrl?: string
}

export interface StudentDetail {
  id: string
  admissionNumber: string
  firstName: string
  lastName: string
  fullName: string
  dateOfBirth: string
  age: number
  gender: Gender
  bloodGroup?: string
  nationality?: string
  religion?: string
  previousSchool?: string
  /** API path of the photo; fetch it with the signed-in client. */
  photoUrl?: string
  phone?: string
  email?: string
  address?: string
  city?: string
  admissionDate: string
  status: StudentStatus
  /** When and why they left (Withdrawn, Transferred or Passed out); absent while at the school. */
  leftOn?: string | null
  leavingReason?: string | null
  campusId?: string
  campusName?: string
  guardians: GuardianResponse[]
  createdAt: string
  updatedAt: string
}

/** Note: no admissionNumber or status -- both are server-controlled. */
export interface StudentRequest {
  firstName: string
  lastName: string
  dateOfBirth: string
  gender: Gender
  admissionDate: string
  campusId?: string
  bloodGroup?: string
  nationality?: string
  religion?: string
  previousSchool?: string
  phone?: string
  email?: string
  address?: string
  city?: string
  guardians?: GuardianRequest[]
  /** Admission only: enrol into this section now. */
  sectionId?: string
  rollNumber?: string
}

export interface StudentFilters {
  search?: string
  status?: StudentStatus
  gender?: Gender
  campusId?: string
  /** Current enrolment, as the filter bar chooses it. */
  classId?: string
  sectionId?: string
  /** Only students in no section this session. */
  unplaced?: boolean
  /** Only former students (Passed out, Transferred, Withdrawn), optionally who left between two days. */
  former?: boolean
  leftFrom?: string
  leftTo?: string
  page?: number
  size?: number
  sort?: string
}

export interface UpdateStudentStatus {
  status: StudentStatus
  reason?: string
  /** The day they left, when marking as left; today if not given. */
  leftOn?: string
}

/* -------------------------------------------------------------------------- */
/* Staff                                                                      */
/* -------------------------------------------------------------------------- */

export type StaffType = 'TEACHING' | 'NON_TEACHING' | 'ADMIN'

export type StaffStatus =
  | 'ACTIVE' | 'ON_LEAVE' | 'RESIGNED' | 'TERMINATED' | 'SUSPENDED'

/** Roles a school administrator may grant. SUPER_ADMIN is deliberately absent. */
/** Mirrors RoleAllowList.STAFF on the server. */
export type GrantableRole = 'SCHOOL_ADMIN' | 'PRINCIPAL' | 'TEACHER' | 'ACCOUNTANT' | 'OFFICE_CLERK' | 'STAFF'

export interface CreateLoginRequest {
  email: string
  initialPassword: string
  roleCode: GrantableRole
}

/** A row in the staff list. Salary is deliberately absent. */
export interface StaffSummary {
  id: string
  employeeNumber: string
  firstName: string
  lastName: string
  fullName: string
  designation: string
  department?: string
  staffType: StaffType
  status: StaffStatus
  phone: string
  email?: string
  campusName?: string
  hasLogin: boolean
  /** API path of the photo; absent when there is none. */
  photoUrl?: string
}

export interface StaffDetail {
  id: string
  employeeNumber: string
  firstName: string
  lastName: string
  fullName: string
  gender: Gender
  dateOfBirth?: string
  age?: number
  phone: string
  email?: string
  address?: string
  city?: string
  photoUrl?: string
  designation: string
  department?: string
  bloodGroup?: string
  staffType: StaffType
  joiningDate: string
  yearsOfService: number
  qualification?: string
  experienceYears?: number
  /** A decimal string, never a JSON number: a number would be a float. */
  basicSalary?: string
  status: StaffStatus
  /** The last working day of someone who has left (Resigned or Terminated). */
  leftOn?: string | null
  campusId?: string
  campusName?: string
  hasLogin: boolean
  loginEmail?: string
  roles: string[]
  createdAt: string
  updatedAt: string
}

/** Note: no employeeNumber or status -- both are server-controlled. */
export interface StaffRequest {
  firstName: string
  lastName: string
  gender: Gender
  phone: string
  designation: string
  staffType: StaffType
  joiningDate: string
  dateOfBirth?: string
  campusId?: string
  email?: string
  address?: string
  city?: string
  department?: string
  /** Printed on the staff ID card when the school chooses. */
  bloodGroup?: string
  qualification?: string
  experienceYears?: number
  basicSalary?: string
  login?: CreateLoginRequest
}

export interface StaffFilters {
  search?: string
  type?: StaffType
  status?: StaffStatus
  gender?: Gender
  campusId?: string
  page?: number
  size?: number
  sort?: string
}

export interface UpdateStaffStatus {
  status: StaffStatus
  reason?: string
  /** For Resigned or Terminated: the last working day (today when not given). */
  lastWorkingDay?: string
}

/* -------------------------------------------------------------------------- */
/* Academics (Phase 8)                                                         */
/* -------------------------------------------------------------------------- */

export type SubjectType = 'CORE' | 'ELECTIVE' | 'ACTIVITY'

export type EnrollmentStatus = 'ENROLLED' | 'TRANSFERRED_OUT' | 'COMPLETED' | 'WITHDRAWN'

export interface SectionResponse {
  id: string
  name: string
  /** "Grade 5 - A", as the backend composes it. */
  displayName: string
  /** The class this section belongs to; needed to load its curriculum. */
  classId: string
  className: string
  /** Absent (the API omits nulls) or null: no limit. */
  capacity?: number | null
  /** Seats taken in the current session. */
  occupied: number
  classTeacherId: string | null
  classTeacherName: string | null
}

export interface SchoolClassResponse {
  id: string
  name: string
  numericLevel: number
  displayOrder: number
  campusId: string | null
  campusName: string | null
  sections: SectionResponse[]
  totalStudents: number
}

export interface ClassRequest {
  name: string
  numericLevel: number
  campusId?: string
}

export interface SectionRequest {
  name: string
  capacity?: number | null
  classTeacherId?: string | null
}

/** How far class set-up has got this school year; each `first…` is where that step's Next step goes. */
export interface ClassSetupStatus {
  classes: number
  classesWithoutSections: number
  sectionsWithoutClassTeacher: number
  firstClassMissingSections?: string | null
  classesWithoutSubjects: number
  classesWithSubjectsUntaught: number
  firstClassMissingTeachers?: string | null
  studentsNotInAClass: number
  firstSection?: string | null
}

export interface SubjectResponse {
  id: string
  name: string
  code: string
  subjectType: SubjectType
  /** How many classes study it; the backend refuses deletion while above zero. */
  classCount: number
}

export interface SubjectRequest {
  name: string
  code: string
  subjectType: SubjectType
}

export interface ClassSubjectResponse {
  subjectId: string
  subjectName: string
  subjectCode: string
  maxMarks: number
  passingMarks: number
  elective: boolean
  teacherId: string | null
  teacherName: string | null
}

export interface ClassSubjectRequest {
  subjectId: string
  maxMarks: number
  passingMarks: number
  elective: boolean
}

export interface EnrollmentResponse {
  id: string
  studentId: string
  admissionNumber: string
  studentName: string
  classId: string
  className: string
  sectionId: string
  sectionName: string
  sessionName: string
  rollNumber: string | null
  enrolledOn: string
  status: EnrollmentStatus
}

export interface EnrollmentRequest {
  studentId: string
  sectionId: string
  rollNumber?: string
  enrolledOn?: string
}

export interface TransferRequest {
  sectionId: string
  rollNumber?: string
}

export interface TeacherAssignmentResponse {
  id: string
  staffId: string
  teacherName: string
  employeeNumber: string
  sectionId: string
  sectionName: string
  subjectId: string
  subjectName: string
  subjectCode: string
  sessionName: string
}

export interface TeacherAssignmentRequest {
  staffId: string
  sectionId: string
  subjectId: string
}

/* -------------------------------------------------------------------------- */
/* Attendance (Phase 9)                                                        */
/* -------------------------------------------------------------------------- */

export type AttendanceStatus = 'PRESENT' | 'ABSENT' | 'LATE' | 'HALF_DAY' | 'EXCUSED'

export type HolidayType = 'PUBLIC' | 'RELIGIOUS' | 'SCHOOL' | 'EMERGENCY'

export interface AttendanceRosterEntry {
  studentId: string
  admissionNumber: string
  studentName: string
  rollNumber: string | null
  /** Null means not yet marked -- deliberately not defaulted to PRESENT. */
  status: AttendanceStatus | null
  remarks: string | null
  /** Approved leave covers this day: shown as Excused until the teacher marks it otherwise. */
  onLeave: boolean
}

export interface AttendanceRosterResponse {
  sectionId: string
  sectionName: string
  date: string
  alreadyMarked: boolean
  markable: boolean
  blockedReason: string | null
  overridable: boolean
  students: AttendanceRosterEntry[]
}

export interface StudentAttendanceEntry {
  studentId: string
  status: AttendanceStatus
  remarks?: string
}

export interface MarkAttendanceRequest {
  sectionId: string
  date: string
  records: StudentAttendanceEntry[]
  override: boolean
}

export interface MarkAttendanceResponse {
  sectionId: string
  date: string
  created: number
  updated: number
  present: number
  absent: number
  late: number
  halfDay: number
  excused: number
  notifiableAbsences: number
}

export interface RegisterDayCell {
  date: string
  status: AttendanceStatus | null
  working: boolean
  holiday: boolean
}

export interface RegisterRow {
  studentId: string
  admissionNumber: string
  studentName: string
  rollNumber: string | null
  days: RegisterDayCell[]
  presentDays: number
  absentDays: number
  lateDays: number
  halfDays: number
  excusedDays: number
  countedDays: number
  percentage: string
}

export interface RegisterResponse {
  sectionId: string
  sectionName: string
  from: string
  to: string
  dates: string[]
  rows: RegisterRow[]
  schoolDays: number
}

export interface AttendanceSummaryResponse {
  studentId: string
  studentName: string
  admissionNumber: string
  from: string
  to: string
  presentDays: number
  absentDays: number
  lateDays: number
  halfDays: number
  excusedDays: number
  countedDays: number
  percentage: string
  minimumPercentage: string
  belowMinimum: boolean
}

export interface PendingSectionResponse {
  sectionId: string
  sectionName: string
  classTeacherName: string | null
  enrolledStudents: number
  marked: boolean
  markedCount: number
}

export interface HolidayResponse {
  id: string
  date: string
  name: string
  holidayType: HolidayType
  campusId: string | null
  campusName: string | null
  wholeSchool: boolean
}

export interface HolidayRequest {
  date: string
  name: string
  holidayType: HolidayType
  campusId?: string
}

/** ISO weekday names, matching java.time.DayOfWeek. */
export type WeekDay =
  | 'MONDAY'
  | 'TUESDAY'
  | 'WEDNESDAY'
  | 'THURSDAY'
  | 'FRIDAY'
  | 'SATURDAY'
  | 'SUNDAY'

export interface AttendanceSettingsResponse {
  workingDays: WeekDay[]
  minimumPercentage: string
  notifyGuardianOnAbsence: boolean
  allowHolidayOverride: boolean
}

export interface AttendanceSettingsRequest {
  workingDays: WeekDay[]
  minimumPercentage: string
  notifyGuardianOnAbsence: boolean
  allowHolidayOverride: boolean
}

/* -------------------------------------------------------------------------- */
/* Fees and finance (Phase 10)                                                 */
/*                                                                            */
/* Every monetary amount is a STRING, never a number. A JSON number would be   */
/* parsed as a double and lose exactly the precision the backend's BigDecimal  */
/* and NUMERIC(12,2) exist to preserve.                                        */
/* -------------------------------------------------------------------------- */

export type FeeHeadType = 'RECURRING' | 'ONE_TIME' | 'OPTIONAL'

export type FeeFrequency = 'MONTHLY' | 'QUARTERLY' | 'ANNUAL' | 'ONE_TIME'

export type ConcessionType = 'PERCENTAGE' | 'FIXED'

export type InvoiceStatus =
  | 'DRAFT'
  | 'ISSUED'
  | 'PARTIALLY_PAID'
  | 'PAID'
  | 'OVERDUE'
  | 'VOID'

export type PaymentMethod =
  | 'CASH'
  | 'CHEQUE'
  | 'BANK_TRANSFER'
  | 'CARD'
  | 'ONLINE'
  | 'WALLET'

export type PaymentStatus = 'COMPLETED' | 'PENDING' | 'FAILED' | 'REVERSED'

export interface FeeHeadResponse {
  id: string
  name: string
  code: string
  headType: FeeHeadType
  defaultAmount: string | null
  refundable: boolean
  displayOrder: number
}

export interface FeeHeadRequest {
  name: string
  code: string
  headType: FeeHeadType
  defaultAmount?: string
  refundable: boolean
  displayOrder: number
}

export interface FeeStructureItemResponse {
  id: string
  feeHeadId: string
  feeHeadName: string
  feeHeadCode: string
  amount: string
  frequency: FeeFrequency
  dueDayOfMonth: number
}

export interface FeeStructureItemRequest {
  feeHeadId: string
  amount: string
  frequency: FeeFrequency
  dueDayOfMonth: number
}

export interface FeeStructureResponse {
  id: string
  name: string
  classId: string
  className: string
  campusId: string | null
  campusName: string | null
  active: boolean
  items: FeeStructureItemResponse[]
  monthlyTotal: string
  /** The amounts are for the whole year, billed by each student's plan (2026-12-07). */
  amountsYearly?: boolean
  /** On a yearly list: the year's total. */
  yearlyTotal?: string | null
}

export interface FeeStructureRequest {
  name: string
  classId: string
  campusId?: string
  items: FeeStructureItemRequest[]
  /** The amounts are for the whole year, billed by each student's plan (2026-12-07). */
  amountsYearly?: boolean
}

/** A payment plan for class fee lists of yearly amounts (owner, 2026-12-07). */
export type FeePlan = 'MONTHLY' | 'TWO_TERMS' | 'YEARLY' | 'OWN'

/** One student's plan (owner, 2026-12-07): the plan in force, the year to pay, an own plan's parts. */
export interface StudentPlanView {
  plan: FeePlan
  /** False: the school's default, not chosen yet. */
  chosen: boolean
  allowed: FeePlan[]
  /** The year after discounts (months left for a mid-year joiner); null when the class fees are not yearly. */
  yearToPay: string | null
  parts: { amount: string; dueDate: string }[]
  /** A bill was made this school year: the plan can no longer change. */
  settled: boolean
  /** How the year to pay is made up (owner, 2026-12-11); absent when no plan applies. Months as "2026-12". */
  year?: {
    yearFees: string
    monthsAmount: string
    discount: string
    from: string
    to: string
    monthsLeft: number
    monthsInYear: number
  } | null
}

/** The school's plans: allowed, the default, billing months, the two term dates. */
export interface PlanSettings {
  allowed: FeePlan[]
  defaultPlan: FeePlan
  billingMonths: number
  term1Due?: string | null
  term2Due?: string | null
}

export interface ConcessionResponse {
  id: string
  studentId: string
  studentName: string
  feeHeadId: string | null
  feeHeadName: string | null
  concessionType: ConcessionType
  value: string
  reason: string
  validFrom: string
  validTo: string | null
  /** While active, no late fee is charged to this student. */
  exemptLateFee: boolean
}

export interface ConcessionRequest {
  studentId: string
  feeHeadId?: string
  concessionType: ConcessionType
  value: string
  reason: string
  validFrom: string
  validTo?: string
  exemptLateFee?: boolean
}

export interface GenerateInvoicesRequest {
  billingPeriod: string
  issueDate: string
  classId?: string
  sectionId?: string
}

/** A month for the "fee bills are not made yet" warning. */
export interface BillingMonth {
  period: string
  /** The fee setup has something due this month (not an off month for quarterly or termly fees). */
  feesDue: boolean
  billsMade: boolean
}

export interface GenerateInvoicesResponse {
  billingPeriod: string
  generated: number
  skippedAlreadyInvoiced: number
  skippedNoStructure: number
  totalBilled: string
  warnings: string[]
}

export interface InvoiceItemResponse {
  id: string
  description: string
  amount: string
  discountAmount: string
  netAmount: string
}

export interface InvoiceResponse {
  id: string
  invoiceNumber: string
  studentId: string
  studentName: string
  admissionNumber: string
  className: string | null
  billingPeriod: string
  issueDate: string
  dueDate: string
  grossAmount: string
  discountAmount: string
  fineAmount: string
  netAmount: string
  paidAmount: string
  balanceAmount: string
  status: InvoiceStatus
  voidReason: string | null
  fineWaived: boolean
  fineWaiveReason?: string | null
  items: InvoiceItemResponse[]
}

export interface InvoiceSummary {
  id: string
  invoiceNumber: string
  studentId: string
  studentName: string
  admissionNumber: string
  billingPeriod: string
  dueDate: string
  discountAmount: string
  /** Late fee; zero until a late-fee rule applies one. */
  fineAmount: string
  netAmount: string
  paidAmount: string
  balanceAmount: string
  status: InvoiceStatus
  /** An accountant cleared the late fee; it stays at zero. */
  fineWaived: boolean
}

export interface PaymentAllocationRequest {
  invoiceId: string
  amount: string
}

/** Who takes one optional fee this school year (owner, 2026-12-07). */
export interface OptionalFeeTakers {
  feeHeadName: string
  /** Class fee lists carrying it with an amount; none, and nobody is billed for it. */
  onClassFeeLists: number
  takers: { studentId: string; name: string; admissionNumber: string }[]
}

/** Every discount this school year, with the total taken off bills so far (owner, 2026-12-07). */
export interface ConcessionList {
  rows: { concession: ConcessionResponse; admissionNumber: string; needsCheck: boolean }[]
  totalGiven: string
  /** Old discounts of a fixed amount on every fee: they come off each fee line of every bill. */
  needCheck: number
}

/** Class fees: last school year's fee lists, ready to copy (owner, 2026-12-07). */
export interface LastYearFees {
  sessionName: string | null
  lists: number
  copyable: number
}

/** What a copy of class fees made, and what it left out with the reason. */
export interface CopyResult {
  copied: number
  skipped: string[]
}

/** Fee setup's guide (owner, 2026-12-07): were the year's one-time and annual items billed with the first month? */
export interface FirstMonthCheck {
  firstMonth: string | null
  hasYearlyItems: boolean
  firstMonthBilled: boolean
  firstMonthPassed: boolean
}

/** Admission step Fees (owner, 2026-12-07): a new student's first fee bill, before or after it is made. */
export interface FirstBillPreview {
  billingPeriod: string
  className: string
  lines: { feeHeadId: string; name: string; amount: string; discount: string; net: string; oneTime: boolean }[]
  totalAmount: string
  discountAmount: string
  netAmount: string
  /** The bill already made for this month; null until it is. */
  existing: InvoiceSummary | null
  /** A yearly list and a mid-year joiner: "Billed from December: 4 of 10 months". */
  planNote?: string | null
}

export interface RecordPaymentRequest {
  studentId: string
  amount: string
  method: PaymentMethod
  referenceNumber?: string
  paymentDate?: string
  notes?: string
  /** Empty means "settle oldest invoices first". */
  allocations: PaymentAllocationRequest[]
  /** Who brought the money (2026-12-26). */
  receivedFrom?: string
}

export interface PaymentAllocationResponse {
  invoiceId: string
  invoiceNumber: string
  allocatedAmount: string
  invoiceBalanceAfter: string
}

export interface PaymentResponse {
  id: string
  receiptNumber: string
  studentId: string
  studentName: string
  admissionNumber: string
  amount: string
  method: PaymentMethod
  referenceNumber: string | null
  paymentDate: string
  status: PaymentStatus
  reversal: boolean
  reversalOfReceipt: string | null
  notes: string | null
  /** Who took the money; null when no user was recorded. */
  receivedByName: string | null
  allocations: PaymentAllocationResponse[]
  /** Who brought the money (2026-12-26); null when not recorded. */
  receivedFrom?: string | null
}

/** The family's fee picture at Fee collection (2026-12-26). */
export interface StudentFeeSummary {
  yearly: boolean
  /** Left out (or null) when the family uses the school default. */
  plan?: FeePlan | null
  defaultPlan: FeePlan
  yearToPay?: string | null
  billedThisYear: string
  paidThisYear: string
  remainingThisYear?: string | null
  dueNow: string
  nextDueDate?: string | null
  /** The school year, "2026-2027". */
  sessionName: string
  /** The current term's last month, "2026-10"; absent when there is no term ahead. */
  termEnd?: string | null
  /** The school year's last month, "2027-03". */
  yearEnd: string
}

/** What paying ahead would cover (2026-12-26). */
export interface PayAheadPreview {
  fromMonth?: string | null
  toMonth?: string | null
  monthsAhead: number
  totalToPay: string
  yearCovered: boolean
}

/* ------------------------------------------------------ staff check-in */

/** Whether a staff member's ID card works, for the office's panel. Never the card's code. */
export interface StaffCardStatus {
  on: boolean
  switchedOffAt?: string | null
  switchedOffReason?: string | null
  switchedOffByName?: string | null
}

/** The verify page's answer for a scanned staff card. Never the card's code. */
export interface StaffCardCheck {
  result: 'VALID' | 'NOT_VALID' | 'UNKNOWN'
  reason?: string | null
  fullName?: string | null
  designation?: string | null
  /** The photo as a data: URL. */
  photo?: string | null
}

export type StaffAttendanceStatus = 'PRESENT' | 'LATE' | 'HALF_DAY' | 'ABSENT' | 'LEAVE'

export type ScanOutcome =
  | 'MARKED' | 'ALREADY_MARKED' | 'UNKNOWN_CARD' | 'NOT_ACTIVE' | 'BLOCKED'
  | 'CARD_SWITCHED_OFF' | 'OLD_CARD'

export interface ScanRequest {
  code: string
  latitude?: number
  longitude?: number
  accuracyMeters?: number
}

export interface ScanResult {
  outcome: ScanOutcome
  status?: StaffAttendanceStatus | null
  staffId?: string | null
  name?: string | null
  designation?: string | null
  photoUrl?: string | null
  checkInAt?: string | null
  /** Staff marked at school today: the running count. */
  atSchoolToday: number
  message: string
}

export interface StaffDayEntry {
  staffId: string
  employeeNumber: string
  name: string
  designation: string
  photoUrl?: string | null
  /** Absent when nobody has marked this person for the day. */
  status?: StaffAttendanceStatus | null
  checkInAt?: string | null
  source?: 'QR' | 'MANUAL' | 'LEAVE' | null
  remarks?: string | null
  /** Where a scan came from; absent for a day marked by hand. */
  scanFrom?: ScanFrom | null
}

/** What a scan presented: kept so an odd pattern can be seen afterwards. */
export interface ScanFrom {
  address?: string | null
  /** How far the phone said it was from school; absent without a position. */
  distanceMeters?: number | null
  accuracyMeters?: number | null
  /** Which check let it through. */
  via?: 'NETWORK' | 'LOCATION' | 'NONE' | null
}

export interface StaffDayBoard {
  date: string
  /** "09:15:00" */
  lateAfter: string
  atSchool: number
  notMarked: number
  staff: StaffDayEntry[]
}

export interface MarkStaffDayRequest {
  date: string
  entries: { staffId: string; status: StaffAttendanceStatus; remarks?: string }[]
}

export interface CheckinSettings {
  lateAfter: string
  requireLocation: boolean
  latitude?: number | null
  longitude?: number | null
  radiusMeters: number
  requireNetwork: boolean
  allowedNetworks?: string | null
  /** Refuse the old printed check-in cards: only the new ID cards check in. */
  newCardsOnly: boolean
  /** The address this request came from, to add with one tap. */
  yourAddress?: string | null
}

export type CheckinSettingsRequest = Omit<CheckinSettings, 'yourAddress'>

/* ------------------------------------------------ late fees and printouts */

export type LateFeeMode = 'NONE' | 'FIXED' | 'PER_DAY'

export interface FeeSettings {
  lateFeeMode: LateFeeMode
  lateFeeAmount: string
  lateFeeGraceDays: number
  /** Absent when the fine has no cap. */
  lateFeeMax?: string | null
  bankName?: string | null
  bankAccountName?: string | null
  bankAccountNumber?: string | null
  bankIfsc?: string | null
  bankBranch?: string | null
  upiId?: string | null
  voucherNote?: string | null
}

export interface FeeSettingsRequest {
  lateFeeMode: LateFeeMode
  lateFeeAmount: string
  lateFeeGraceDays: number
  lateFeeMax?: string
  bankName?: string
  bankAccountName?: string
  bankAccountNumber?: string
  bankIfsc?: string
  bankBranch?: string
  upiId?: string
  voucherNote?: string
}

/** The school's name and contact lines for the top of a printout. */
export interface Letterhead {
  name: string
  address?: string | null
  city?: string | null
  phone?: string | null
  email?: string | null
  hasLogo: boolean
  currency: string
  affiliationNumber?: string | null
  udiseCode?: string | null
  /** A faint logo, or the school's name, behind the printout. */
  watermark?: boolean
}

export interface ReceiptPrint {
  school: Letterhead
  payment: PaymentResponse
  className?: string | null
  sectionName?: string | null
  rollNumber?: string | null
  /** Absent when the school does not bill in rupees. */
  amountInWords?: string | null
  /** A receipt with all the information (owner, 2026-12-11). */
  sessionName?: string | null
  parentName?: string | null
  parentRelationship?: string | null
  parentPhone?: string | null
  /** Each fee bill this payment went to, with its fees by name; a discount is negative. */
  bills?: { invoiceNumber: string; billingPeriod: string; lines: { name: string; amount: string }[] }[]
  /** Still owed on all the student's bills, as of printing. */
  balanceDue?: string | null
  nextDueAmount?: string | null
  nextDueDate?: string | null
  nextDueLabel?: string | null
  /** This school year's fees for the student, paid so far, and what remains (owner, 2026-12-11); absent when not yearly. */
  yearToPay?: string | null
  paidThisYear?: string | null
  remainingThisYear?: string | null
}

export interface Voucher {
  invoice: InvoiceResponse
  sectionName?: string | null
  rollNumber?: string | null
  amountInWords?: string | null
  /** First day a late fee is charged; absent when none will be. */
  lateFrom?: string | null
  amountAfterDue?: string | null
}

export interface VoucherSheet {
  school: Letterhead
  bank: {
    bankName?: string | null
    accountName?: string | null
    accountNumber?: string | null
    ifsc?: string | null
    branch?: string | null
    upiId?: string | null
  }
  lateFee: { mode: LateFeeMode; amount: string; graceDays: number; max?: string | null }
  voucherNote?: string | null
  vouchers: Voucher[]
}

export interface CollectorTotal {
  /** Absent for payments with no recorded collector. */
  name?: string | null
  receiptCount: number
  total: string
  byMethod: Record<string, string>
}

export interface DailyCollectionSheet {
  date: string
  receiptCount: number
  total: string
  byMethod: Record<string, string>
  collectors: CollectorTotal[]
  receipts: PaymentResponse[]
}

export interface ExpenseRequest {
  category: string
  description: string
  amount: string
  expenseDate: string
  paymentMethod: PaymentMethod
  vendor?: string
  referenceNumber?: string
  campusId?: string
}

export interface ExpenseResponse {
  id: string
  category: string
  description: string
  amount: string
  expenseDate: string
  paymentMethod: PaymentMethod
  vendor: string | null
  referenceNumber: string | null
  campusId: string | null
  campusName: string | null
}

export interface DefaulterRow {
  studentId: string
  studentName: string
  admissionNumber: string
  className: string | null
  guardianPhone: string | null
  overdueInvoices: number
  totalOutstanding: string
  current0To30: string
  days31To60: string
  days61To90: string
  over90Days: string
  oldestDebtDays: number
}

export interface DefaulterReport {
  asOf: string
  studentCount: number
  totalOutstanding: string
  rows: DefaulterRow[]
}

/* Dashboard figures (STEP 2D-a) ------------------------------------------- */

export interface MoneyPeriod {
  today: string
  month: string
  year: string
}

export interface MoneyMonth {
  /** yyyy-MM */
  month: string
  income: string
  expenses: string
  /** Fees for the month, by billing month. */
  billed: string
  paid: string
  unpaid: string
}

export interface MoneyFigures {
  /** The school's today. */
  today: string
  /** 1 April of the financial year. */
  yearStart: string
  income: MoneyPeriod
  expenses: MoneyPeriod
  /** Collected minus spent this month. NOT profit -- there are no accruals here. */
  netThisMonth: string
  unpaidInvoices: number
  outstanding: string
  /** Twelve months, oldest first. */
  months: MoneyMonth[]
}

export interface StudentFigures {
  total: number
  boys: number
  girls: number
  other: number
  parents: number
  parentsWithLogin: number
}

export interface StaffFigures {
  total: number
  male: number
  female: number
  other: number
}

export interface ClassBoardRow {
  sectionId: string
  className: string
  sectionName: string
  strength: number
  /** Present, late or half day. */
  present: number
  absent: number
  leave: number
  notMarked: number
}

export interface ClassBoard {
  date: string
  rows: ClassBoardRow[]
  totals: Omit<ClassBoardRow, 'sectionId' | 'className' | 'sectionName'>
}

export interface ClassFeesRow {
  sectionId?: string | null
  className?: string | null
  sectionName?: string | null
  billed: string
  paid: string
  balance: string
}

export interface ClassFees {
  month: string
  rows: ClassFeesRow[]
  totals: ClassFeesRow
}

/* Day-end cash (STEP 2D-c) ------------------------------------------------ */

export interface DayCashPerson {
  /** Null on the totals row, or when nobody was recorded. */
  name?: string | null
  /** Cash fee receipts, less cash reversals this person did today. */
  feesCash: string
  spentCash: string
  /** This day's cash only: fees - spent. Not the whole drawer. */
  toHandOver: string
}

export interface DayCash {
  date: string
  /** Expenses with no campus count only when this is true. */
  allCampuses: boolean
  expenses: { category: string; description?: string | null; method: string; amount: string; recordedBy?: string | null }[]
  expensesTotal: string
  people: DayCashPerson[]
  totals: DayCashPerson
}

export interface CollectionSummary {
  from: string
  to: string
  billed: string
  collected: string
  outstanding: string
  expenses: string
  /** Collected minus spent. NOT profit -- there are no accruals here. */
  netPosition: string
  collectedByMethod: Record<string, string>
  expensesByCategory: { category: string; amount: string }[]
}

/* -------------------------------------------------------------------------- */
/* Exams and results (Phase 11)                                                */
/* -------------------------------------------------------------------------- */

export type ExamType = 'TEST' | 'QUIZ' | 'MIDTERM' | 'FINAL' | 'PRACTICAL'

export type ExamStatus = 'DRAFT' | 'SCHEDULED' | 'ONGOING' | 'COMPLETED' | 'PUBLISHED'

export interface ExamResponse {
  id: string
  name: string
  examType: ExamType
  weightage: string
  startDate: string
  endDate: string
  status: ExamStatus
  published: boolean
  publishedAt: string | null
  paperCount: number
  marksEntered: number
  marksExpected: number
}

export interface ExamRequest {
  name: string
  examType: ExamType
  weightage?: string
  startDate: string
  endDate: string
}

export interface ExamScheduleResponse {
  id: string
  classId: string
  className: string
  subjectId: string
  subjectName: string
  subjectCode: string
  examDate: string
  startTime: string | null
  endTime: string | null
  maxMarks: string
  passingMarks: string
  room: string | null
  marksEntered: number
  /** Enrolled students with neither a mark nor an absent entry. */
  studentsMissing: number
}

export interface ExamScheduleRequest {
  classId: string
  subjectId: string
  examDate: string
  startTime?: string
  endTime?: string
  maxMarks: string
  passingMarks: string
  room?: string
}

/** One of the signed-in teacher's own papers still taking marks (GET /results/my-papers). */
export interface PaperToMark {
  examId: string
  examName: string
  scheduleId: string
  subjectName: string
  className: string
  sectionId: string
  sectionName: string
  examDate: string
  /** Students with a mark or marked absent. */
  entered: number
  /** Students enrolled in the section. */
  total: number
}

export interface MarksSheetRow {
  studentId: string
  admissionNumber: string
  studentName: string
  rollNumber: string | null
  /** Null means nothing entered yet — deliberately not defaulted to "0". */
  marksObtained: string | null
  absent: boolean
  remarks: string | null
  passed: boolean | null
}

export interface MarksSheetResponse {
  scheduleId: string
  examName: string
  className: string
  sectionName: string
  subjectName: string
  maxMarks: string
  passingMarks: string
  editable: boolean
  lockedReason: string | null
  students: MarksSheetRow[]
}

export interface MarkEntry {
  studentId: string
  marksObtained?: string | null
  absent: boolean
  remarks?: string
}

export interface SaveMarksRequest {
  scheduleId: string
  marks: MarkEntry[]
}

export interface SaveMarksResponse {
  scheduleId: string
  created: number
  updated: number
  absent: number
  passed: number
  failed: number
  highest: string
  average: string
}

export interface SubjectResultResponse {
  subjectId: string
  subjectName: string
  subjectCode: string
  maxMarks: string
  passingMarks: string
  marksObtained: string | null
  absent: boolean
  passed: boolean | null
  percentage: string | null
  grade: string | null
  /** The teacher's remark on this paper, if any. */
  remarks: string | null
}

/** The server's one rule for a result (ResultOutcome). */
export type ResultOutcome = 'PASS' | 'FAIL' | 'INCOMPLETE' | 'NO_MARKS'

/** One published exam in a student's history, any school year: their page's Results. */
export interface StudentExamResult {
  examId: string
  examName: string
  sessionName: string
  className: string
  sectionName: string
  sectionId: string
  percentage: string
  grade: string | null
  outcome: ResultOutcome
}

export interface StudentResultResponse {
  studentId: string
  studentName: string
  admissionNumber: string
  className: string
  sectionName: string
  examName: string
  subjects: SubjectResultResponse[]
  totalMarks: string
  totalMaxMarks: string
  percentage: string
  grade: string | null
  /** True exactly when outcome is PASS. */
  passed: boolean
  outcome: ResultOutcome
  subjectsPassed: number
  subjectsFailed: number
  subjectsAbsent: number
  /** Null when the student has no countable marks. */
  /** Absent when unranked: the API omits nulls. */
  sectionRank?: number | null
  classRank: number | null
  sectionSize: number
  published: boolean
}

/* Exam printouts (STEP 2F-a) ---------------------------------------------- */

export interface ExamPaper {
  date?: string | null
  /** "Tuesday" */
  day?: string | null
  /** "09:30:00" */
  startTime?: string | null
  endTime?: string | null
  subjectName: string
  room?: string | null
  maxMarks: string
}

export interface ExamTimetablePrint {
  school: Letterhead
  examName: string
  sessionName: string
  startDate?: string | null
  endDate?: string | null
  classes: { className: string; papers: ExamPaper[] }[]
}

export interface AdmitCard {
  studentId: string
  name: string
  admissionNumber: string
  rollNumber?: string | null
  className: string
  sectionName: string
  photoUrl?: string | null
}

export interface AdmitCardsPrint {
  school: Letterhead
  examName: string
  sessionName: string
  className: string
  papers: ExamPaper[]
  cards: AdmitCard[]
}

export interface MarksheetPrint {
  /** Ranks are absent when the school does not print positions. */
  result: StudentResultResponse
  rollNumber?: string | null
  photoUrl?: string | null
  /** Days attended, a half day counting half: "112.5". */
  attended: string
  workingDays: number
  /** Days with any mark in the register: 0 means attendance was not recorded. */
  recordedDays: number
  /** The session's start, or the day the student was admitted if later. */
  countedFrom: string
  /** The class teacher's remark for this exam (2026-11-07), when written. */
  classTeacherRemark?: string | null
}

export interface MarksheetsPrint {
  school: Letterhead
  examName: string
  sessionName: string
  className: string
  sectionName: string
  showPosition: boolean
  attendanceFrom: string
  attendanceTo: string
  /** Subject id to the section's highest mark. */
  highest: Record<string, string>
  sheets: MarksheetPrint[]
}

export interface TabulationPrint {
  school: Letterhead
  examName: string
  sessionName: string
  className: string
  sectionName: string
  subjects: { subjectId: string; name: string; maxMarks: string }[]
  rows: StudentResultResponse[]
  rollNumbers: Record<string, string>
  passed: number
  classAverage: string
  positionHolders: { position: number; name: string; admissionNumber: string; percentage: string }[]
}

/** An exam on a combined result card, in date order. */
export interface CombinedExam {
  examId: string
  name: string
  weightage: string
}

/** One exam's paper in a subject. `set` is false when that exam had no paper in it. */
export interface CombinedMark {
  examId: string
  set: boolean
  marksObtained: string | null
  maxMarks: string | null
  absent: boolean
}

/**
 * One subject across the chosen exams: each mark scaled by its exam's
 * weightage, divided by the weightage of the exams with a mark in it, so out of 100.
 */
export interface CombinedSubject {
  subjectId: string
  name: string
  marks: CombinedMark[]
  /** Null when a paper is Absent (the card is Incomplete) or nothing is entered. */
  obtained: string | null
  total: string | null
  minimum: string | null
  passed: boolean | null
  absent: boolean
  grade: string | null
  remark: string | null
}

export interface CombinedCard {
  studentId: string
  name: string
  admissionNumber: string
  rollNumber?: string | null
  photoUrl?: string | null
  subjects: CombinedSubject[]
  totalObtained: string
  totalMarks: string
  percentage: string
  grade: string | null
  remark: string | null
  outcome: ResultOutcome
  /** Null when the school does not print positions, or the result is not ranked. */
  position: number | null
  sectionSize: number
  attended: string
  workingDays: number
  recordedDays: number
  countedFrom: string
}

/** A subject some chosen exams did not set: combined over those that did. */
export interface NotSetNote {
  subjectName: string
  examNames: string[]
}

export interface CombinedResultPrint {
  school: Letterhead
  sessionName: string
  className: string
  sectionName: string
  exams: CombinedExam[]
  weightageTotal: string
  /** The weightages do not add up to 100: each subject is a weighted average. */
  weightedAverage: boolean
  notSet: NotSetNote[]
  /** Chosen exams with no papers for the class. */
  leftOut: string[]
  showPosition: boolean
  attendanceFrom: string
  attendanceTo: string
  cards: CombinedCard[]
}

// ---------------------------------------------------------------------------
// Parent alerts by SMS and WhatsApp (STEP 2G-a)
// ---------------------------------------------------------------------------

export type ParentAlert = 'ABSENCE' | 'FEE_DUE_SOON' | 'FEE_OVERDUE' | 'RESULTS_PUBLISHED' | 'PAYMENT_RECEIVED' | 'HOMEWORK'
export type AlertRoute = 'WHATSAPP_THEN_SMS' | 'SMS' | 'WHATSAPP'
export type MessageChannel = 'SMS' | 'WHATSAPP'
export type OutboxStatus = 'QUEUED' | 'SENDING' | 'SENT' | 'TEST' | 'FAILED' | 'SKIPPED'

export interface MessagingSettings {
  absenceEnabled: boolean
  absenceRoute: AlertRoute
  feeRemindersEnabled: boolean
  feeRoute: AlertRoute
  resultsEnabled: boolean
  resultsRoute: AlertRoute
  reminderDaysBefore: number
  overdueRepeatDays: number
  overdueMax: number
  remindLateFeeExempt: boolean
  /** "21:00:00" */
  quietFrom: string
  quietUntil: string
  dailyCap: number
  /** "Payment received" after an online payment, by the fee reminders' channel. */
  paymentReceiptsEnabled: boolean
}

/** One message in the log. The phone is masked: "+91 ******2345". */
export interface MessageEntry {
  id: string
  createdAt: string
  alert: ParentAlert
  studentName: string | null
  recipientName: string | null
  phone: string
  channel: MessageChannel
  status: OutboxStatus
  detail: string | null
  body: string
  attempts: number
  handedOverAt: string | null
  canSendAgain: boolean
}

export interface MessagingSummary {
  /** Every channel is in test mode: nothing leaves the server. */
  testMode: boolean
  smsProvider: string
  whatsAppProvider: string
  handedToday: number
  dailyCap: number
  capReached: boolean
  thisMonth: number
  queued: number
}

// ---------------------------------------------------------------------------
// Online fee payment by UPI (STEP 2C-b)
// ---------------------------------------------------------------------------

export type PayState = 'PAYABLE' | 'PAID' | 'REFUND_DUE' | 'NOT_PAYABLE' | 'UNAVAILABLE'

/** The public pay page: no more about the family than paying needs. */
export interface PayPage {
  state: PayState
  schoolName: string
  /** Shortened: "Asha R." */
  studentName: string
  billingPeriod: string
  invoiceNumber: string
  amountDue: string
  receiptNumber: string | null
  paidAmount: string | null
  testMode: boolean
}

export interface OnlinePaymentSettings {
  /** The server has its encryption key: online payments can be set up at all. */
  available: boolean
  gateway: string
  enabled: boolean
  liveAllowed: boolean
  keyId: string | null
  keySecretSet: boolean
  keySecretEnding: string | null
  webhookSecretSet: boolean
  webhookUrl: string
  ready: boolean
  liveKey: boolean
}

export interface UpdateOnlinePaymentSettings {
  enabled: boolean
  liveAllowed: boolean
  keyId: string | null
  /** Blank keeps the stored secret. */
  keySecret: string | null
  webhookSecret: string | null
}

export type OnlinePaymentStatus = 'RECORDED' | 'REFUND_DUE' | 'REFUNDED'

export interface OnlinePaymentEntry {
  id: string
  paidAt: string
  studentName: string | null
  invoiceNumber: string | null
  amount: string
  gatewayPaymentId: string
  status: OnlinePaymentStatus
  reason: string | null
  receiptNumber: string | null
  confirmedBy: 'WEBHOOK' | 'GATEWAY_API'
  refundNote: string | null
  refundedAt: string | null
}

export interface ExamPrintSettings {
  showPositionOnMarksheet: boolean
}

/* Mark corrections on a published exam ------------------------------------ */

export interface MarkCorrectionRequest {
  scheduleId: string
  studentId: string
  marks: string
  reason: string
}

export interface MarkCorrectionEntry {
  id: string
  studentId: string
  studentName: string
  subjectId: string
  subjectName: string
  /** "Absent", "Not entered", or the mark it was. */
  oldValue: string
  newMarks: string
  reason: string
  correctedBy?: string | null
  correctedAt: string
}

export interface MarkCorrectionOutcome {
  correction: MarkCorrectionEntry
  result: StudentResultResponse
}

export interface ClassResultResponse {
  examId: string
  examName: string
  className: string
  sectionName: string
  published: boolean
  studentCount: number
  passedCount: number
  classAverage: string
  highestPercentage: string
  results: StudentResultResponse[]
}

export interface GradeBandResponse {
  id: string
  grade: string
  minPercentage: string
  maxPercentage: string
  gradePoint: string | null
  remarks: string | null
  passing: boolean
}

/** A ready-made scale; its bands have no id until applied. */
export interface GradingPreset {
  code: string
  name: string
  description: string
  bands: Omit<GradeBandResponse, 'id'>[]
}

export interface GradeBandRequest {
  grade: string
  minPercentage: string
  maxPercentage: string
  gradePoint?: string
  remarks?: string
  passing: boolean
}

/* ------------------------------------------------- notices & notifications */

export type NoticeAudience =
  | 'ALL'
  | 'STAFF'
  | 'TEACHERS'
  | 'PARENTS'
  | 'STUDENTS'
  | 'CLASS'
  | 'SECTION'

export type NoticeStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'

export type NotificationType =
  | 'NOTICE'
  | 'ATTENDANCE_ABSENCE'
  | 'INVOICE_GENERATED'
  | 'RESULT_PUBLISHED'
  | 'RESULT_CORRECTED'
  | 'HOMEWORK'
  | 'LEAVE'
  | 'ANNOUNCEMENT'
  | 'SYSTEM'

export type DeliveryChannel = 'IN_APP' | 'EMAIL' | 'SMS' | 'WHATSAPP'

export type DeliveryStatus = 'PENDING' | 'SENT' | 'FAILED' | 'SKIPPED'

export interface NoticeResponse {
  id: string
  title: string
  content: string
  audience: NoticeAudience
  audienceLabel: string
  /**
   * False when this audience has nobody holding an account yet. Drives the
   * warning shown BEFORE publishing rather than the surprise after it.
   */
  reachesAccounts: boolean
  targetClassId: string | null
  targetClassName: string | null
  targetSectionId: string | null
  targetSectionName: string | null
  publishFrom: string | null
  publishUntil: string | null
  status: NoticeStatus
  pinned: boolean
  /** Published AND inside its validity window right now. */
  current: boolean
  publishedAt: string | null
  createdAt: string
}

export interface NoticeRequest {
  title: string
  content: string
  audience: NoticeAudience
  targetClassId?: string | null
  targetSectionId?: string | null
  publishFrom?: string | null
  publishUntil?: string | null
  pinned: boolean
}

export interface PublishNoticeResponse {
  notice: NoticeResponse
  recipients: number
  channels: Partial<Record<DeliveryChannel, DeliveryStatus>>
  /** Plain language from the server. Shown verbatim -- see NOT-5. */
  deliveryNote: string
}

export interface NotificationResponse {
  id: string
  type: NotificationType
  title: string
  body: string
  link: string | null
  entityType: string | null
  read: boolean
  readAt: string | null
  createdAt: string
}

export interface UnreadCountResponse {
  unread: number
}

export interface ChannelStatusResponse {
  channels: Array<{
    channel: DeliveryChannel
    available: boolean
    detail: string
  }>
  /** True while nothing but the inbox can deliver. */
  inAppOnly: boolean
}

/* ------------------------------------------------------------- timetable */

export interface PeriodSlotRequest {
  periodNumber: number
  label?: string | null
  /** "HH:mm" or "HH:mm:ss"; the API parses a LocalTime. */
  startTime: string
  endTime: string
  breakSlot: boolean
  /** Null means the slot applies to the whole school. */
  campusId?: string | null
}

export interface PeriodSlotResponse {
  id: string
  periodNumber: number
  label: string | null
  /** "Period 3", "Break", or the label. Composed by the server, not here. */
  displayName: string
  startTime: string
  endTime: string
  breakSlot: boolean
  campusId: string | null
  campusName: string | null
  /** True when lessons reference it, so the UI can explain a refused delete. */
  inUse: boolean
}

export interface TimetableEntryRequest {
  sectionId: string
  /** ISO-8601: 1 = Monday .. 7 = Sunday. */
  dayOfWeek: number
  periodSlotId: string
  subjectId: string
  /** Null schedules the subject without naming a teacher yet. */
  staffId?: string | null
  room?: string | null
}

export interface TimetableEntryResponse {
  id: string
  sectionId: string
  sectionName: string
  dayOfWeek: number
  periodSlotId: string
  periodName: string
  startTime: string
  endTime: string
  subjectId: string
  subjectName: string
  subjectCode: string
  staffId: string | null
  staffName: string | null
  room: string | null
}

export type TimetableScope = 'SECTION' | 'TEACHER'

/**
 * One weekly grid.
 *
 * The server returns the two AXES and a FLAT list of lessons rather than a
 * pivoted array, so the same payload can be laid out as a wide table on a
 * desktop and as a day-by-day list on a phone.
 */
export interface TimetableGridResponse {
  scope: TimetableScope
  scopeId: string
  scopeName: string
  sessionName: string
  /** The school's real working week, from attendance settings. */
  workingDays: number[]
  slots: PeriodSlotResponse[]
  entries: TimetableEntryResponse[]
  unstaffed: number
}

/* ========================================================================== */
/* Reports (Phase 14)                                                         */
/* ========================================================================== */

/**
 * Which control the hub renders for a parameter, and what fills it.
 *
 * Domain concepts rather than widget names: CLASS means "choose a class",
 * leaving the client to decide that is a select populated from academics.
 */
export type ReportParameterKind =
  | 'DATE'
  | 'CLASS'
  | 'SECTION'
  | 'EXAM'
  | 'STUDENT_STATUS'
  /** yyyy-MM */
  | 'MONTH'
  | 'TEXT'

export type ReportCategory = 'ACADEMIC' | 'FINANCIAL' | 'STAFF'

export interface ReportParameterSpec {
  name: string
  label: string
  kind: ReportParameterKind
  required: boolean
  help: string | null
}

/**
 * One report as the catalogue describes it.
 *
 * The server only returns reports the caller may actually run, so the hub
 * never has to reimplement the permission rules to decide what to show.
 */
export interface ReportDefinition {
  id: string
  name: string
  description: string
  category: ReportCategory
  permission: string
  parameters: ReportParameterSpec[]
}

export interface ReportColumn {
  header: string
  align: 'LEFT' | 'RIGHT'
  /** An amount to the paisa: a number in Excel, rupees in print. */
  money: boolean
}

/** A headline figure shown above the table, never as a row. */
export interface SummaryItem {
  label: string
  value: string
}

/**
 * A report result. One shape for every report, so one table renders all of
 * them.
 *
 * `rowCount` is the true size of the result; `rows` may be shorter when
 * `truncated` is set, which is the server saying "export for the rest".
 */
export interface ReportTable {
  reportId: string
  title: string
  columns: ReportColumn[]
  summary: SummaryItem[]
  rows: string[][]
  rowCount: number
  truncated: boolean
  appliedParameters: Record<string, string>
}

/* ========================================================================== */
/* Parent and student portal (P4 read API)                                    */
/* ========================================================================== */

/*
 * Attendance, results, invoices and timetables reuse the staff types above:
 * the portal endpoints return the very same DTOs, only ever for a child the
 * server has already verified belongs to the caller.
 */

/** GET /portal/children -- one child the signed-in parent may see. */
export interface PortalChild {
  id: string
  fullName: string
  /** Null when the child is not enrolled this session. */
  className: string | null
  sectionName: string | null
  status: StudentStatus
  relationship: Relationship
}

/**
 * GET /portal/children/{id} and /portal/me.
 *
 * Deliberately minimal on the server: no national id, address, contact
 * details or other guardians ever arrive here.
 */
export interface PortalProfile {
  id: string
  admissionNumber: string
  firstName: string
  lastName: string
  fullName: string
  dateOfBirth: string
  gender: Gender
  status: StudentStatus
  photoUrl?: string | null
  sessionName?: string | null
  className?: string | null
  sectionName?: string | null
  rollNumber?: string | null
  /** The parent's relationship to the child; absent for a student's own profile. */
  relationship?: Relationship | null
}

/** A published exam the student has a result for. */
export interface PortalExam {
  id: string
  name: string
  examType: ExamType
  startDate: string
  endDate: string
  publishedAt: string | null
}

/** A receipt as a family sees it: no office notes, no allocations. */
export interface PortalPayment {
  id: string
  receiptNumber: string
  amount: string
  method: PaymentMethod
  referenceNumber?: string | null
  paymentDate: string
  status: PaymentStatus
  reversal: boolean
  reversalOfReceipt?: string | null
}

/** A notice on the portal board. Drafts and staff notices never arrive. */
export interface PortalNotice {
  id: string
  title: string
  content: string
  pinned: boolean
  publishFrom?: string | null
  publishedAt?: string | null
}

export interface PortalChildCard {
  id: string
  fullName: string
  className?: string | null
  sectionName?: string | null
  /** Null until the child has any counted attendance this session. */
  attendancePercentage?: string | null
  belowMinimum: boolean
  publishedResults: number
  /** Present only for readers holding portal:fees. */
  balanceDue?: string | null
  /** The portal's photo route for this child, versioned; absent without a photo. */
  photoUrl?: string | null
}

/** GET /portal/dashboard */
export interface PortalDashboard {
  viewer: 'PARENT' | 'STUDENT'
  children: PortalChildCard[]
  notices: number
}

// ---------------------------------------------------------------------------
// Portal accounts: the school administrator's view (portal:manage)
// ---------------------------------------------------------------------------

/** A portal login as the administrator sees it. No id: it is addressed by its owner. */
export interface PortalAccountView {
  /** Absent for a login that signs in by phone only. */
  email: string | null
  /** For a phone-only login, the number it signs in with, masked: "+91 ******1111". */
  phoneOnly?: string | null
  /** Active and still holding its portal role. */
  enabled: boolean
  /** Still on the password the school set. */
  mustChangePassword: boolean
  /** The same login is a member of staff's; revoking it removes only portal access. */
  alsoStaff: boolean
  lastLoginAt: string | null
}

export interface GuardianPortalAccess {
  guardianId: string
  fullName: string
  relationship: Relationship
  /** Whether this guardian may see this student. */
  portalAccess: boolean
  account: PortalAccountView | null
}

export interface PortalAccountsResponse {
  studentId: string
  studentName: string
  studentStatus: StudentStatus
  account: PortalAccountView | null
  guardians: GuardianPortalAccess[]
}

export interface CreateParentAccountRequest {
  email?: string
  initialPassword?: string
  linkExistingAccount?: boolean
  /** No email and no password: signs in with a code sent to the parent's mobile. */
  phoneOnly?: boolean
}

export interface CreateStudentAccountRequest {
  email?: string
  initialPassword?: string
  /** No email and no password: signs in with a code sent to the student's own mobile. */
  phoneOnly?: boolean
}

/* -------------------------------------------------------------------------- */
/* Phone sign-in                                                              */
/* -------------------------------------------------------------------------- */

export interface SendPhoneCodeResponse {
  message: string
  /** Test mode only (no SMS provider yet): the code itself. */
  testCode?: string | null
}

/** One login a phone number belongs to. */
export interface PhoneAccountChoice {
  id: string
  schoolName: string
  name: string
  kind: 'Parent' | 'Student'
}

/** Signed in; or, when the number has more than one login, the logins to choose from. */
export interface VerifyPhoneCodeResponse {
  signedIn?: LoginResponse | null
  choiceToken?: string | null
  choices?: PhoneAccountChoice[] | null
}

/* -------------------------------------------------------------------------- */
/* Promotion                                                                  */
/* -------------------------------------------------------------------------- */

export interface PromotionRequest {
  fromSectionId: string
  toSessionId: string
  toSectionId: string
  studentIds: string[]
}

export interface PromotionResult {
  toSessionName: string
  toSectionName: string
  promoted: number
  skipped: { studentId: string; studentName: string | null; reason: string }[]
}

/** One student's choice when promoting (owner, 2026-11-06). */
export type PromotionAction = 'MOVE_UP' | 'KEEP' | 'PASS_OUT'

export interface PromotionPlanRequest {
  fromSectionId: string
  toSessionId: string
  choices: { studentId: string; action: PromotionAction; toSectionId?: string; rollNumber?: string }[]
}

export interface PromotionPlanResult {
  toSessionName: string
  movedUp: number
  kept: number
  passedOut: number
  skipped: { studentId: string; studentName: string | null; reason: string }[]
}

// ---------------------------------------------------------------------------
// Payroll (STEP 2E-b)
// ---------------------------------------------------------------------------

/** What one day's pay is: basic / days in the month, or basic / working days. */
export type DayBasis = 'CALENDAR_DAYS' | 'WORKING_DAYS'
export type SalarySlipStatus = 'DRAFT' | 'ISSUED' | 'PAID' | 'CANCELLED'
export type SlipLineKind = 'BONUS' | 'DEDUCTION'

export interface PayrollSettings {
  dayBasis: DayBasis
  /** Every this many late arrivals in a month cost a day's pay; 0 is off. */
  latesPerDayCut: number
}

export interface SalarySlipLine {
  id: string
  kind: SlipLineKind
  label: string
  amount: string
}

/** Day counts are working days, except offDays (weekly offs and holidays) and notEmployedDays. */
export interface SalarySlip {
  id: string
  slipNumber: string
  period: string
  status: SalarySlipStatus
  staffId: string
  employeeNumber: string
  staffName: string
  designation?: string | null
  department?: string | null
  photoUrl?: string | null
  dayBasis: DayBasis
  latesPerDayCut: number
  basisDays: number
  presentDays: number
  lateDays: number
  halfDays: number
  absentDays: number
  leaveDays: number
  offDays: number
  unmarkedDays: number
  notEmployedDays: number
  cutDays: string
  /** Basis days less the days cut. */
  paidDays: string
  basicSalary: string
  attendanceCut: string
  bonusTotal: string
  deductionTotal: string
  netPay: string
  /** Basic plus bonuses. */
  grossPay: string
  /** The attendance cut plus deductions. */
  totalDeduction: string
  lines: SalarySlipLine[]
  generatedAt: string
  issuedAt?: string | null
  paidOn?: string | null
  paymentMethod?: PaymentMethod | null
  paymentReference?: string | null
  cancelledAt?: string | null
  cancelReason?: string | null
  /** The signed-in user's own slip: someone else must change, issue or pay it. */
  yours: boolean
}

export interface SalaryMonth {
  period: string
  monthOver: boolean
  eligible: number
  totals: {
    slips: number
    drafts: number
    issued: number
    paid: number
    netTotal: string
    paidTotal: string
    unpaidTotal: string
  }
  slips: SalarySlip[]
}

export interface GenerateSalaryResult {
  period: string
  created: number
  refreshed: number
  locked: number
  skipped: { staffId: string; name: string; reason: string }[]
}

export interface SlipLineRequest {
  kind: SlipLineKind
  label: string
  amount: string
}

export interface PaySlipRequest {
  paidOn: string
  method: PaymentMethod
  reference?: string
}

export interface SalarySlipSheet {
  school: Letterhead
  slips: { slip: SalarySlip; netInWords?: string | null }[]
}

// ---------------------------------------------------------------------------
// Bulk admission from an Excel file (STEP 2B-b)
// ---------------------------------------------------------------------------

/** `column` is the spreadsheet's header, or null when it is about the whole row. */
export interface BulkProblem {
  column: string | null
  message: string
}

export interface BulkRow {
  /** The row number in the spreadsheet, as Excel shows it. */
  row: number
  studentName: string | null
  gender: string | null
  dateOfBirth: string | null
  rollNumber: string | null
  parent1: string | null
  parent2: string | null
  errors: BulkProblem[]
  warnings: BulkProblem[]
}

/** A parent already on file with the same phone number. */
export interface BulkParentMatch {
  guardianId: string
  name: string
  phone: string
  children: string[]
  /** Also the same name: ticked "same parent" to begin with. */
  sameName: boolean
}

/** A parent in the file, once, by phone number. */
export interface BulkParent {
  key: string
  name: string
  phone: string
  rows: number[]
  matches: BulkParentMatch[]
}

export interface BulkPreview {
  fileHash: string
  sectionName: string
  studentCount: number
  fileProblems: string[]
  ignoredColumns: string[]
  rows: BulkRow[]
  parents: BulkParent[]
  errorCount: number
  warningCount: number
  canImport: boolean
}

export interface BulkAdmitted {
  row: number
  studentId: string
  name: string
  admissionNumber: string
}

export interface BulkResult {
  sectionId: string
  sectionName: string
  admitted: number
  students: BulkAdmitted[]
}

/* -------------------------------------------------------------------------- */
/* Demo requests (public landing page)                                        */
/* -------------------------------------------------------------------------- */

/** POST /public/demo-requests. Sent as a body; none of it ever goes in a URL. */
export interface DemoRequestPayload {
  fullName: string
  schoolName: string
  city: string
  phone: string
  email: string
  /** The consent tick. The server refuses the form without it. */
  consent: boolean
  /** The hidden spam trap; sent only when a bot has filled it in. */
  website?: string
}

/** The reply: a thank-you, with nothing the sender typed echoed back. */
export interface DemoRequestResult {
  message: string
}

// ---------------------------------------------------------------- enquiries

export type EnquiryStatus = 'NEW' | 'CONTACTED' | 'VISIT_BOOKED' | 'ADMITTED' | 'CLOSED'

export type EnquirySource = 'WALK_IN' | 'PHONE' | 'WEBSITE' | 'REFERRAL' | 'NEWSPAPER' | 'SOCIAL_MEDIA' | 'OTHER'

/** A family asking about a place. Mirrors EnquiryResponse. */
export interface Enquiry {
  id: string
  enquiryNumber: string
  status: EnquiryStatus
  source: EnquirySource
  childFirstName: string
  childLastName: string
  dateOfBirth: string | null
  gender: Gender | null
  classId: string | null
  className: string | null
  parentFirstName: string
  parentLastName: string
  relationship: Relationship
  phone: string
  email: string | null
  notes: string | null
  /** With VISIT_BOOKED. */
  visitOn: string | null
  /** "10:30:00", optional. */
  visitTime: string | null
  /** With CLOSED. */
  closedReason: string | null
  /** The student it became, once admitted. */
  studentId: string | null
  studentAdmissionNumber: string | null
  createdAt: string
  statusChangedAt: string
}

/** Recording or correcting an enquiry. No status: that has its own request. */
export interface EnquiryRequest {
  childFirstName: string
  childLastName: string
  dateOfBirth?: string
  gender?: Gender
  classId?: string
  parentFirstName: string
  parentLastName: string
  relationship: Relationship
  phone: string
  email?: string
  source: EnquirySource
  notes?: string
}

export interface EnquiryStatusRequest {
  status: Exclude<EnquiryStatus, 'ADMITTED'>
  visitOn?: string
  visitTime?: string
  reason?: string
}

export interface EnquiryCounts {
  byStatus: Record<EnquiryStatus, number>
  open: number
}

// ------------------------------------------------------------ admission form

/** One printed admission form. Mirrors AdmissionFormPrint. */
export interface AdmissionFormPrint {
  letterhead: Letterhead
  student: StudentDetail
  /** This session's placement; null when not yet placed. */
  className: string | null
  sectionName: string | null
  rollNumber: string | null
  sessionName: string | null
  /** Today, in the school's time zone. */
  printedOn: string
}

// ------------------------------------------------------------ staff sign-in role

/** A role a staff sign-in may be given, as the server names and describes it. */
export interface GrantableRoleOption {
  code: GrantableRole
  name: string
  description: string | null
}

// Leave ----------------------------------------------------------------------

export type LeaveKind = 'STAFF' | 'STUDENT'
export type LeaveStatus = 'REQUESTED' | 'APPROVED' | 'REJECTED' | 'CANCELLED'
/** Sick for anyone; casual and personal for staff; family for students. */
export type LeaveType = 'SICK' | 'CASUAL' | 'PERSONAL' | 'FAMILY' | 'OTHER'

/**
 * A request as a row: the dashboard card and the list. Never the reason,
 * which is only in {@link LeaveDetail}.
 */
export interface LeaveSummary {
  id: string
  kind: LeaveKind
  status: LeaveStatus
  /** Staff leave: the member of staff. */
  staffId?: string | null
  /** Student leave: the child. Their class is in designation. */
  studentId?: string | null
  name: string
  designation?: string | null
  staffType?: StaffType | null
  photoUrl?: string | null
  leaveType: LeaveType
  fromDate: string
  toDate: string
  halfDay: boolean
  /** Working days: "3", "0.5". */
  days: string
  /** Approved leave called off once under way ends on this day. */
  cutShortOn?: string | null
  requestedAt: string
  /** The busiest of its days: how many other teachers (or other staff, or others in the class) are already off. */
  clash?: { date: string; others: number; teaching: boolean; group?: string | null } | null
  /** The signed-in person asked for it, so they cannot decide on it. */
  yours: boolean
  /** Student leave sent past the class teacher, who is away or missing. */
  rerouted: boolean
  /** Recorded by the person themselves, as nobody else could approve it. */
  selfRecorded?: boolean
}

/** Student leave for whoever decides: the classes they teach and the requests that are theirs. */
export interface StudentLeaveBoard {
  classTeacherOf: string[]
  requests: LeaveSummary[]
}

export interface LeaveDetail {
  summary: LeaveSummary
  reason: string
  decisionNote?: string | null
  decidedBy?: string | null
  decidedAt?: string | null
}

export interface MyLeave {
  requests: LeaveDetail[]
  taken: { leaveType: LeaveType; days: string }[]
  yearLabel: string
  yearFrom: string
  yearTo: string
}

export interface AskLeaveRequest {
  leaveType: LeaveType
  fromDate: string
  toDate: string
  halfDay: boolean
  reason: string
}

export interface LeavePreview {
  days: string
  skipped: { date: string; why: string }[]
  /** What would stop it being sent; null when nothing. */
  problem?: string | null
  /** Nobody else could approve it, so sending records it straight away. */
  recordedDirectly?: boolean
}

/* ------------------------------------------------------------ documents received */

/** One document on the school's own list (Settings › Documents). */
export interface DocumentType {
  id: string
  name: string
  displayOrder: number
}

export type StudentDocumentStatus = 'NOT_RECEIVED' | 'RECEIVED' | 'RETURNED'

/** One document for one student: received or not, when, by whom, original or copy, and any return. */
export interface StudentDocument {
  documentTypeId: string
  name: string
  /** No longer on the school's list; shown because this student's record has it. */
  archived: boolean
  status: StudentDocumentStatus
  original: boolean | null
  receivedOn: string | null
  receivedBy: string | null
  returnedOn: string | null
  returnedBy: string | null
}

/* ------------------------------------------------------------- homework */

/** One of the teacher's own (section, subject) pairs this year: what the Post form offers. */
export interface HomeworkPostOption {
  classId: string
  className: string
  sectionId: string
  sectionName: string
  subjectId: string
  subjectName: string
}

export interface HomeworkFileRef {
  id: string
  fileName: string
  contentType: string
  sizeBytes: number
}

export interface Homework {
  id: string
  classId: string
  className: string
  subjectId: string
  subjectName: string
  /** Each section it was set for, by its full name ("Grade 5 - A"). */
  sections: { id: string; name: string }[]
  body: string
  /** ISO date. */
  dueOn: string
  postedBy: string
  /** The reader posted it: they may edit it, post it again and delete it. */
  mine: boolean
  files: HomeworkFileRef[]
  postedAt: string
  /** When the poster sent it to families at once as urgent; null when it waits for the evening message. */
  sentNowAt: string | null
}

/** The teacher's dashboard card. */
export interface HomeworkSummary {
  postedThisWeek: number
  weekStart: string
  /** For each section the reader is class teacher of: today's subjects on its timetable. */
  classToday: { sectionName: string; subjects: { subjectName: string; set: boolean }[] }[]
}

/** The portal home's card: homework due on the next school day, child by child. */
export interface HomeworkDueNext {
  dueOn: string
  children: { childId: string; childName: string; items: { subjectName: string; firstLine: string }[] }[]
}

/** The evening homework message, on the Parent alerts settings page. */
export interface HomeworkAlertSettings {
  enabled: boolean
  route: AlertRoute
  /** "18:00" or "18:00:00". */
  sendAt: string
}

export interface HomeworkLists {
  mine: Homework[]
  /** The sections the reader is class teacher of; empty when none. */
  myClassSections: string[]
  myClass: Homework[]
}

export interface HomeworkPayload {
  sectionIds: string[]
  subjectId: string
  body: string
  dueOn: string
}

/* ------------------------------------------------- staff monthly attendance */

/** One month of staff attendance, staff down and days across (owner, 2026-11-06). */
export interface StaffMonth {
  month: string
  from: string
  to: string
  dates: string[]
  rows: StaffMonthRow[]
  /** School days in the month (the school's week, less school-wide holidays). */
  schoolDays: number
  /** Of those, the ones that have already come. */
  schoolDaysSoFar: number
}

export interface StaffMonthRow {
  staffId: string
  employeeNumber: string
  name: string
  designation: string | null
  days: { date: string; status: StaffAttendanceStatus | null; working: boolean }[]
  present: number
  late: number
  halfDay: number
  absent: number
  leave: number
  countedDays: number
  /** Null when nothing is marked yet. */
  percentage: string | null
}

// ---- Class teacher's remarks (2026-11-07)

export interface RemarkRow {
  studentId: string
  studentName: string
  rollNumber: string | null
  remark: string | null
  writtenBy: string | null
}

export interface RemarksSheet {
  /** The class teacher of the section, or someone who manages exams. */
  canEdit: boolean
  classTeacher: string | null
  rows: RemarkRow[]
}

// ---- Help (2026-11-07)

export interface GuideEntry {
  id: string
  title: string
  /** Where it is in the menu. */
  area: string
  text: string
  keywords: string[]
}

// ---- Super Admin (2026-11-07)

/** Worked out from the dates on the server: Expired is past the end, Read-only past the grace days too. */
export type SubscriptionPhase = 'TRIAL' | 'ACTIVE' | 'EXPIRED' | 'READ_ONLY' | 'SUSPENDED'
export type PlanFeatureCode = 'ONLINE_PAYMENTS' | 'PARENT_PORTAL' | 'AI'

export interface PlatformSchoolRow {
  id: string
  schoolId: string
  name: string
  adminEmail: string | null
  planCode: string
  planName: string
  phase: SubscriptionPhase
  trialEndsOn: string | null
  paidUntil: string | null
  daysLeft: number | null
  students: number
  lastLogin: string | null
  test: boolean
}

export interface PlatformHistoryEntry {
  action: string
  detail: string
  doneBy: string | null
  doneAt: string
}

export interface PlatformPaymentRow {
  id: string
  paidOn: string
  schoolUuid: string
  schoolId: string
  schoolName: string
  planName: string | null
  periodMonths: number
  amount: string
  currency: string
  method: 'UPI' | 'BANK'
  reference: string
  paidUntil: string
  recordedBy: string | null
}

export interface PlatformSchoolDetail {
  school: PlatformSchoolRow
  phone: string | null
  city: string | null
  registeredAt: string
  notes: string | null
  readOnlyFrom: string | null
  history: PlatformHistoryEntry[]
  payments: PlatformPaymentRow[]
}

export interface EndingSoon {
  school: PlatformSchoolRow
  endsOn: string
  daysLeft: number
  what: string
}

export interface PaymentTotals {
  total: string
  thisMonth: string
  thisYear: string
  count: number
}

export interface PaymentPage {
  totals: PaymentTotals
  rows: PlatformPaymentRow[]
  totalElements: number
  page: number
  size: number
}

export interface SchoolTotal {
  schoolUuid: string
  schoolId: string
  schoolName: string
  total: string
  payments: number
  lastPaidOn: string | null
  paidUntil: string | null
}

export interface PaymentPreview {
  schoolUuid: string
  schoolId: string
  schoolName: string
  planCode: string
  planName: string
  currentEnd: string | null
  newPaidUntil: string
  /** The plan's price for the period, to start the amount box with. */
  suggestedAmount: string
}

export interface RecordSubscriptionPayment {
  schoolUuid: string
  planCode: string
  periodMonths: number
  amount: string
  method: 'UPI' | 'BANK'
  reference: string
  paidOn?: string
}

export interface PlatformPlan {
  code: string
  name: string
  priceMinor: number
  currency: string
  maxStudents: number | null
  maxStaff: number | null
  maxCampuses: number
  features: PlanFeatureCode[]
  active: boolean
}

export interface PlatformPlanUpdate {
  name: string
  priceMinor: number
  maxStudents: number | null
  maxStaff: number | null
  maxCampuses: number
  features: PlanFeatureCode[]
}

export interface PlatformSettings {
  defaultTrialDays: number
  graceDays: number
  warningDays: number
}

/** This school's own plan status (2026-11-07). */
export interface SchoolSubscription {
  phase: SubscriptionPhase
  planName: string
  /** The last day of the trial or of the paid period; null when there is none. */
  endsOn: string | null
  daysLeft: number | null
  readOnlyFrom: string | null
  /** Show "Your plan ends in N days": within the warning days, or ended and in its grace days. */
  warn: boolean
}

// ---- AI for the Teacher, Principal and Student portals (2026-11-28)

/** Whether a screen shows its AI buttons. staffOn: teacher and principal tools. simulated: sample answers. */
export interface AiStatus {
  inPlan: boolean
  staffOn: boolean
  studentHelperOn: boolean
  simulated: boolean
  remaining: number
}

export type AiMode = 'SIMULATED' | 'ANTHROPIC'
export type AiPortal = 'TEACHER' | 'PRINCIPAL' | 'STUDENT'

/** This month's requests from one portal: counts only, never a user or any text. */
export interface AiPortalUse {
  portal: AiPortal
  ok: number
  failed: number
  blocked: number
  refused: number
}

/** The AI page. The key itself never comes back: only whether one is saved and its last 4 characters. */
export interface AiSettings {
  inPlan: boolean
  enabled: boolean
  mode: AiMode
  keySaved: boolean
  keyLast4: string | null
  keyStorageReady: boolean
  model: string
  studentHelperOn: boolean
  monthlyLimit: number
  usedThisMonth: number
  usage: AiPortalUse[]
}

/** A blank apiKey keeps the saved key; removeKey forgets it and goes back to sample answers. */
export interface AiSettingsUpdate {
  enabled: boolean
  mode: AiMode
  studentHelperOn: boolean
  monthlyLimit: number
  apiKey?: string
  removeKey?: boolean
}

export type TeacherDraftKind = 'QUESTIONS' | 'MCQ' | 'HOMEWORK' | 'LESSON_PLAN'

/** Only the class, the subject and the topic are sent. count is for questions and MCQs. */
export interface TeacherDraftRequest {
  kind: TeacherDraftKind
  classId: string
  subjectId: string
  topic: string
  count?: number
}

/** A draft for the teacher to edit; nothing is saved until they save it into Homework. */
export interface TeacherDraft {
  kind: TeacherDraftKind
  className: string
  subjectName: string
  topic: string
  text: string
}

export type PrincipalQuestionId = 'ATTENDANCE_TODAY' | 'NOT_MARKED' | 'STAFF_TODAY' | 'FEES_COLLECTED' | 'FEES_OWED' | 'STRENGTH'

export interface PrincipalQuestionOption {
  id: PrincipalQuestionId
  text: string
}

/** The AI's words, and the server's numbers behind them, shown together so they can be checked. */
export interface PrincipalAnswer {
  question: string
  text: string
  facts: { label: string; value: string }[]
}

export type StudyHelpKind = 'EXPLAIN' | 'PRACTICE' | 'REVISION_PLAN'
