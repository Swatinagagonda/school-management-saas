import { describe, expect, it } from 'vitest'
import { NAV_GROUPS, visibleGroups, type NavPage } from './navigation'

/**
 * Step A, a shorter menu (owner, 2026-10-31): screens were grouped as tabs
 * behind fewer menu links. No screen may be lost, renamed, moved to another
 * address or given another permission, and every role must still reach
 * exactly what it reached before. This file is the proof.
 */

type Rule = Pick<NavPage, 'permission' | 'anyPermission' | 'staffMemberOnly'>

/** The menu before Step A, screen by screen, frozen: name, address and who could see it. */
const BEFORE: ({ label: string; to: string } & Rule)[] = [
  { label: 'Dashboard', to: '/' },
  { label: 'My leave', to: '/leave/mine', permission: 'leave:request', staffMemberOnly: true },
  { label: 'Students', to: '/students', permission: 'student:read' },
  { label: 'Enquiries', to: '/enquiries', permission: 'enquiry:read' },
  { label: 'Teachers & staff', to: '/staff', permission: 'staff:read' },
  { label: 'Scan attendance', to: '/scan', permission: 'staff_attendance:mark' },
  { label: 'Staff attendance', to: '/staff/attendance', permission: 'staff_attendance:read' },
  { label: 'Leave requests', to: '/leave/requests', anyPermission: ['leave:approve', 'attendance:mark'] },
  { label: 'Classes', to: '/academics/classes', permission: 'academics:read' },
  { label: 'Subjects', to: '/academics/subjects', permission: 'academics:read' },
  { label: 'Attendance', to: '/attendance', permission: 'attendance:read' },
  { label: 'Register', to: '/attendance/register', permission: 'attendance:read' },
  { label: 'Exams', to: '/exams', permission: 'result:read' },
  { label: 'Enter marks', to: '/exams/marks', permission: 'marks:enter' },
  { label: 'Results', to: '/exams/results', permission: 'result:read' },
  { label: 'Grading scale', to: '/exams/grading', permission: 'result:read' },
  { label: 'Section timetable', to: '/timetable', permission: 'timetable:read' },
  { label: 'Teacher timetable', to: '/timetable/teacher', permission: 'timetable:read' },
  { label: 'Period timings', to: '/timetable/periods', permission: 'timetable:manage' },
  { label: 'Fee collection', to: '/fees', permission: 'fee:collect' },
  { label: 'Invoices', to: '/fees/invoices', permission: 'invoice:read' },
  { label: 'Receipts', to: '/fees/receipts', permission: 'invoice:read' },
  { label: 'Daily collection', to: '/fees/daily', permission: 'invoice:read' },
  { label: 'Staff salary', to: '/payroll', permission: 'payroll:read' },
  { label: 'Staff loans', to: '/payroll/loans', permission: 'payroll:read' },
  { label: 'Fee setup', to: '/fees/setup', permission: 'invoice:read' },
  { label: 'Defaulters', to: '/fees/defaulters', permission: 'report:financial' },
  { label: 'Finance overview', to: '/finance', permission: 'report:financial' },
  { label: 'Report hub', to: '/reports', anyPermission: ['report:academic', 'report:financial', 'staff_attendance:read'] },
  { label: 'Notice board', to: '/notices', permission: 'notice:read' },
  { label: 'Manage notices', to: '/notices/manage', permission: 'notice:manage' },
  { label: 'Parent messages', to: '/messages', permission: 'messaging:manage' },
  { label: 'School profile', to: '/settings/school', permission: 'school:read' },
  { label: 'Campuses', to: '/settings/campuses', permission: 'school:read' },
  { label: 'ID card design', to: '/settings/id-card-design', permission: 'school:configure' },
  { label: 'Academic sessions', to: '/settings/sessions', permission: 'academics:manage' },
  { label: 'Parent alerts', to: '/settings/parent-alerts', permission: 'messaging:manage' },
  { label: 'Online payments', to: '/settings/online-payments', permission: 'payment_gateway:manage' },
]

/** The system roles' permissions, as the database grants them (V3 to V42). */
const ROLES: Record<string, string[]> = {
  SCHOOL_ADMIN: ['academics:manage', 'academics:read', 'attendance:mark', 'attendance:read', 'dashboard:admin',
    'dashboard:finance', 'dashboard:teacher', 'enquiry:manage', 'enquiry:read', 'exam:manage', 'expense:manage',
    'fee:collect', 'fee:generate', 'fee:manage', 'fee:reverse', 'fee:waive', 'id_card:bulk', 'invoice:read',
    'invoice:void', 'leave:approve', 'leave:request', 'loan:approve', 'marks:correct', 'marks:enter', 'marks:publish',
    'messaging:manage', 'notice:manage', 'notice:read', 'payment_gateway:manage', 'payroll:manage', 'payroll:read',
    'portal:manage', 'report:academic', 'report:financial', 'result:read', 'role:manage', 'school:configure',
    'school:read', 'staff:create', 'staff:delete', 'staff:read', 'staff:update', 'staff_attendance:mark',
    'staff_attendance:read', 'staff_card:verify', 'student:create', 'student:delete', 'student:read',
    'student:update', 'timetable:manage', 'timetable:read', 'user:manage', 'user:read'],
  PRINCIPAL: ['academics:read', 'attendance:read', 'dashboard:principal', 'enquiry:read', 'id_card:bulk',
    'invoice:read', 'leave:approve', 'leave:request', 'loan:approve', 'marks:correct', 'notice:read', 'payroll:read',
    'report:academic', 'report:financial', 'result:read', 'staff:read', 'staff_attendance:read', 'staff_card:verify',
    'student:read', 'timetable:read'],
  OFFICE_CLERK: ['academics:read', 'dashboard:clerk', 'enquiry:manage', 'enquiry:read', 'id_card:bulk',
    'leave:request', 'notice:manage', 'notice:read', 'staff_card:verify', 'student:create', 'student:read',
    'student:update'],
  ACCOUNTANT: ['academics:read', 'dashboard:finance', 'expense:manage', 'fee:collect', 'fee:generate', 'fee:manage',
    'fee:waive', 'invoice:read', 'leave:request', 'notice:read', 'payroll:manage', 'payroll:read', 'report:financial',
    'staff:read', 'staff_card:verify', 'student:read'],
  TEACHER: ['academics:read', 'attendance:mark', 'attendance:read', 'dashboard:teacher', 'leave:request',
    'marks:enter', 'notice:read', 'report:academic', 'result:read', 'staff_card:verify', 'student:read',
    'timetable:read'],
  STAFF: ['academics:read', 'leave:request', 'notice:read', 'staff_card:verify', 'student:read', 'timetable:read'],
  // A gatekeeper's custom role: scanning only.
  GATEKEEPER: ['staff_attendance:mark'],
}

function sees(rule: Rule, can: (p: string) => boolean, staffMember: boolean) {
  return (!rule.staffMemberOnly || staffMember) &&
    (rule.anyPermission ? rule.anyPermission.some(can) : !rule.permission || can(rule.permission))
}

/** Every screen reachable from the new menu for this caller: menu links and the tabs behind them. */
function reachable(can: (p: string) => boolean, staffMember: boolean) {
  return visibleGroups(can, staffMember)
    .flatMap((g) => g.items)
    .flatMap((item) => item.tabs ?? [item])
}

describe('The shorter menu loses nothing', () => {
  const screens = NAV_GROUPS.flatMap((g) => g.items).flatMap((item) => item.tabs ?? [item])

  it('every screen of the old menu is still there, with the same name, address and permission', () => {
    for (const old of BEFORE) {
      const now = screens.filter((s) => s.to === old.to)
      expect(now, old.label).toHaveLength(1)
      expect(now[0]!.label, old.to).toBe(old.label)
      expect({ permission: now[0]!.permission, anyPermission: now[0]!.anyPermission, staffMemberOnly: now[0]!.staffMemberOnly }, old.label)
        .toEqual({ permission: old.permission, anyPermission: old.anyPermission, staffMemberOnly: old.staffMemberOnly })
    }
    // And nothing new crept in.
    expect(screens.map((s) => s.to).sort()).toEqual(BEFORE.map((s) => s.to).sort())
  })

  for (const [role, permissions] of Object.entries(ROLES)) {
    for (const staffMember of [true, false]) {
      it(`${role}${staffMember ? '' : ' (office-only login)'} reaches exactly the screens it reached before`, () => {
        const can = (p: string) => permissions.includes(p)
        const before = BEFORE.filter((s) => sees(s, can, staffMember)).map((s) => s.to).sort()
        const after = reachable(can, staffMember).map((s) => s.to).sort()
        expect(after).toEqual(before)
      })
    }
  }

  it('is shorter: 38 menu links became 19, and the admin sees 18', () => {
    expect(NAV_GROUPS.flatMap((g) => g.items)).toHaveLength(19)
    const admin = (p: string) => ROLES.SCHOOL_ADMIN!.includes(p)
    expect(visibleGroups(admin, false).flatMap((g) => g.items)).toHaveLength(18)
  })

  it('a menu link made of tabs opens the first tab the caller may see', () => {
    const gatekeeper = (p: string) => ROLES.GATEKEEPER!.includes(p)
    const item = visibleGroups(gatekeeper).flatMap((g) => g.items).find((i) => i.label === 'Staff attendance')!
    expect(item.to).toBe('/scan')
    expect(item.tabs!.map((t) => t.label)).toEqual(['Scan attendance'])
    const teacher = (p: string) => ROLES.TEACHER!.includes(p)
    const exams = visibleGroups(teacher).flatMap((g) => g.items).find((i) => i.label === 'Exams')!
    expect(exams.tabs!.map((t) => t.label)).toEqual(['Exams', 'Enter marks', 'Results', 'Grading scale'])
  })
})
