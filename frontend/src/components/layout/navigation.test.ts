import { describe, expect, it } from 'vitest'
import { NAV_GROUPS, visibleGroups, visibleTabs, type NavPage } from './navigation'
import { ROLE_PERMISSIONS } from '@/test/rolePermissions'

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
  // Added 2026-11-07 (owner): the app's own guide, for everyone.
  { label: 'Help', to: '/help' },
  { label: 'Students', to: '/students', permission: 'student:read' },
  // Added 2026-11-06 (owner): students who have left, for everyone who can see students.
  { label: 'Past students', to: '/students/former', permission: 'student:read' },
  { label: 'Enquiries', to: '/enquiries', permission: 'enquiry:read' },
  // Added 2026-12-13 (owner, V81): student certificates, Issue and History.
  { label: 'Issue', to: '/certificates', permission: 'certificate:issue' },
  { label: 'History', to: '/certificates/history', permission: 'certificate:read' },
  { label: 'Teachers & staff', to: '/staff', permission: 'staff:read' },
  { label: 'Scan attendance', to: '/scan', permission: 'staff_attendance:mark' },
  { label: 'Staff attendance', to: '/staff/attendance', permission: 'staff_attendance:read' },
  // Added 2026-11-06 (owner): staff attendance across a month.
  { label: 'Monthly attendance', to: '/staff/attendance/monthly', permission: 'staff_attendance:read' },
  { label: 'Leave requests', to: '/leave/requests', anyPermission: ['leave:approve', 'attendance:mark'] },
  { label: 'Classes', to: '/academics/classes', permission: 'academics:read' },
  { label: 'Subjects', to: '/academics/subjects', permission: 'academics:read' },
  { label: 'Attendance', to: '/attendance', permission: 'attendance:read' },
  { label: 'Monthly attendance', to: '/attendance/register', permission: 'attendance:read' },
  { label: 'Exams', to: '/exams', permission: 'result:read' },
  { label: 'Enter marks', to: '/exams/marks', permission: 'marks:enter' },
  { label: 'Results', to: '/exams/results', permission: 'result:read' },
  { label: 'Grading scale', to: '/exams/grading', permission: 'result:read' },
  { label: 'Class timetable', to: '/timetable', permission: 'timetable:read' },
  { label: 'Teacher timetable', to: '/timetable/teacher', permission: 'timetable:read' },
  { label: 'Period timings', to: '/timetable/periods', permission: 'timetable:manage' },
  // Added 2026-11-06 (owner): homework, for teachers only.
  { label: 'Homework', to: '/homework', anyPermission: ['homework:read', 'homework:post'] },
  { label: 'Fee collection', to: '/fees', permission: 'fee:collect' },
  { label: 'Fee bills', to: '/fees/invoices', permission: 'invoice:read' },
  { label: 'Receipts', to: '/fees/receipts', permission: 'invoice:read' },
  { label: 'Daily collection', to: '/fees/daily', permission: 'invoice:read' },
  { label: 'Staff salary', to: '/payroll', permission: 'payroll:read' },
  // Staff hiring (owner, 2026-12-15); the question bank a tab beside it (2026-12-16, V87).
  { label: 'Candidates', to: '/hiring', permission: 'hiring:manage' },
  { label: 'Question bank', to: '/hiring/questions', permission: 'hiring:manage' },
  // Student performance (owner, 2026-12-16).
  { label: 'Student performance', to: '/performance', permission: 'performance:read' },
  // Bus tracking, step T1 (owner, 2026-12-24, V91): Buses, Routes and Children.
  // Step T5 (owner, 2026-12-24): the live view and the trips.
  { label: 'Live', to: '/transport/live', permission: 'transport:manage' },
  { label: 'Trips', to: '/transport/trips', permission: 'transport:manage' },
  { label: 'Buses', to: '/transport', permission: 'transport:manage' },
  { label: 'Routes', to: '/transport/routes', permission: 'transport:manage' },
  { label: "Children's stops", to: '/transport/students', permission: 'transport:manage' },
  // A bus driver's own trips (owner, 2026-12-24, step T2, V92).
  { label: 'My trips', to: '/drive', permission: 'transport:drive' },
  { label: 'Fee setup', to: '/fees/setup', permission: 'invoice:read' },
  { label: 'Fees overdue', to: '/fees/defaulters', permission: 'report:financial' },
  { label: 'Income & expenses', to: '/finance', permission: 'report:financial' },
  { label: 'All reports', to: '/reports', anyPermission: ['report:academic', 'report:financial', 'staff_attendance:read'] },
  { label: 'Notice board', to: '/notices', permission: 'notice:read' },
  { label: 'Manage notices', to: '/notices/manage', permission: 'notice:manage' },
  { label: 'Parent messages', to: '/messages', permission: 'messaging:manage' },
  { label: 'School profile', to: '/settings/school', permission: 'school:read' },
  { label: 'Campuses', to: '/settings/campuses', permission: 'school:read' },
  // Moved 2026-11-30 (owner): ID cards are their own menu link, Print and Design; the design left Settings.
  { label: 'Print', to: '/id-cards', permission: 'id_card:bulk' },
  // id_card:design since V65 (2026-11-30), so the principal can switch ID cards apart from Settings.
  // Renamed "Choose design" and joined by "School pictures" (owner, 2026-12-11: arranged around what a school does).
  { label: 'Choose design', to: '/id-cards/design', permission: 'id_card:design' },
  { label: 'School pictures', to: '/id-cards/pictures', permission: 'id_card:design' },
  // Added 2026-11-06 (owner): the school's own list of documents it collects.
  { label: 'Documents', to: '/settings/documents', permission: 'school:configure' },
  { label: 'Academic sessions', to: '/settings/sessions', permission: 'academics:manage' },
  { label: 'Parent alerts', to: '/settings/parent-alerts', permission: 'messaging:manage' },
  { label: 'Online payments', to: '/settings/online-payments', permission: 'payment_gateway:manage' },
  // Added 2026-11-28 (owner): AI for three portals, its own menu link (not a Settings tab), managed by the school
  // admin; ai:configure since V65 (2026-11-30), switched by the principal under Admin access.
  { label: 'AI', to: '/ai', permission: 'ai:configure' },
  // Added 2026-11-30 (owner): Admin access, for the principal (role:manage, moved to the principal by V65). Renamed "Admin role management" (owner, 2026-12-07).
  { label: 'Admin role management', to: '/admin-access', permission: 'role:manage' },
]

/** The system roles' permissions, as the database grants them (V3 to V46). */
const ROLES = ROLE_PERMISSIONS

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

  it('is shorter: 38 menu links became 19, and the admin sees 18 (20 with Homework, 2026-11-06; the admin has none; 21 and 19 with Help, 2026-11-07; 22 and 20 with AI, 2026-11-28; 23 and 21 with ID cards, 2026-11-30; 24 with Admin access, which only the principal sees; 25 and 22 with Certificates, 2026-12-13; 26 and 23 with Hiring, 2026-12-15; 27 and 24 with Student performance, 2026-12-16; 28 and 25 with Transport, 2026-12-24; 29 with My trips, which only a driver sees)', () => {
    expect(NAV_GROUPS.flatMap((g) => g.items)).toHaveLength(29)
    const admin = (p: string) => ROLES.SCHOOL_ADMIN!.includes(p)
    expect(visibleGroups(admin, false).flatMap((g) => g.items)).toHaveLength(25)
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

/** Help comes last in the menu, after Settings (owner, 2026-11-28). */
describe('Help in the menu', () => {
  it.each(Object.keys(ROLE_PERMISSIONS))('is the last link for %s', (role) => {
    const can = (p: string) => ROLE_PERMISSIONS[role]!.includes(p)
    const items = visibleGroups(can, true).flatMap((g) => g.items)
    expect(items.at(-1)).toMatchObject({ label: 'Help', to: '/help' })
    const settings = items.findIndex((i) => i.label === 'Settings')
    if (settings >= 0) expect(settings).toBe(items.length - 2)
  })
})

/** AI is its own link for the school admin, not a Settings tab (owner, 2026-11-28). */
describe('AI in the menu', () => {
  it('is a menu link of its own, just above Settings, for whoever has ai:configure', () => {
    const admin = (p: string) => ROLE_PERMISSIONS.SCHOOL_ADMIN!.includes(p)
    const items = visibleGroups(admin, true).flatMap((g) => g.items)
    const ai = items.findIndex((i) => i.label === 'AI')
    expect(items[ai]).toMatchObject({ to: '/ai', permission: 'ai:configure' })
    expect(items[ai + 1]!.label).toBe('Settings')
    expect(items[ai + 1]!.tabs!.map((t) => t.label)).not.toContain('AI')
  })

  it('is not in the menu without ai:configure', () => {
    for (const role of ['PRINCIPAL', 'TEACHER', 'ACCOUNTANT', 'OFFICE_CLERK']) {
      const can = (p: string) => ROLE_PERMISSIONS[role]!.includes(p)
      expect(visibleGroups(can, true).flatMap((g) => g.items).map((i) => i.label), role).not.toContain('AI')
    }
  })
})

/** ID cards are their own menu link, with Print and Design tabs (owner, 2026-11-30). */
describe('ID cards in the menu', () => {
  const tabsFor = (role: string) => {
    const can = (p: string) => ROLE_PERMISSIONS[role]!.includes(p)
    const item = visibleGroups(can, true).flatMap((g) => g.items).find((i) => i.label === 'ID card management')
    return item ? visibleTabs(item, can, true).map((t) => t.label) : null
  }

  it('the school admin prints and designs; the principal only prints; a teacher has no ID cards link', () => {
    expect(tabsFor('SCHOOL_ADMIN')).toEqual(['Print', 'Choose design', 'School pictures'])
    expect(tabsFor('PRINCIPAL')).toEqual(['Print'])
    expect(tabsFor('TEACHER')).toBeNull()
  })

  it('the design is no longer a Settings tab', () => {
    const settings = NAV_GROUPS.flatMap((g) => g.items).find((i) => i.label === 'Settings')!
    expect(settings.tabs!.map((t) => t.to)).not.toContain('/settings/id-card-design')
  })
})

/** Admin access is the principal's alone (owner, 2026-11-30). */
describe('Admin access in the menu', () => {
  const labels = (role: string) => {
    const can = (p: string) => ROLE_PERMISSIONS[role]!.includes(p)
    return visibleGroups(can, true).flatMap((g) => g.items).map((i) => i.label)
  }

  it('the principal has it; the school admin, the clerk, the accountant and a teacher do not', () => {
    expect(labels('PRINCIPAL')).toContain('Admin role management')
    for (const role of ['SCHOOL_ADMIN', 'OFFICE_CLERK', 'ACCOUNTANT', 'TEACHER', 'STAFF']) {
      expect(labels(role), role).not.toContain('Admin role management')
    }
  })
})

/** The principal has no "My leave" (owner, 2026-12-07); other staff keep it. */
describe('My leave in the menu', () => {
  const labels = (role: string) => {
    const can = (p: string) => ROLE_PERMISSIONS[role]!.includes(p)
    return visibleGroups(can, true, [role]).flatMap((g) => g.items).map((i) => i.label)
  }

  it('the principal does not see it, even holding leave:request', () => {
    const can = (p: string) => p === 'leave:request' || ROLE_PERMISSIONS.PRINCIPAL!.includes(p)
    const items = visibleGroups(can, true, ['PRINCIPAL']).flatMap((g) => g.items).map((i) => i.label)
    expect(items).not.toContain('My leave')
  })

  it('a teacher, the clerk, the accountant and general staff still do', () => {
    for (const role of ['TEACHER', 'OFFICE_CLERK', 'ACCOUNTANT', 'STAFF']) {
      expect(labels(role), role).toContain('My leave')
    }
  })
})

/** Leave requests (owner, 2026-12-07, b): the principal decides; an admin only in a school with no principal. */
describe('Leave requests in the menu', () => {
  const labels = (perms: string[], roles: string[], decidesLeave: boolean) =>
    visibleGroups((p) => perms.includes(p), true, roles, decidesLeave).flatMap((g) => g.items).map((i) => i.label)

  it('an admin with Approve leave sees it only where there is no principal', () => {
    const admin = ['leave:approve', 'attendance:mark', 'attendance:read']
    expect(labels(admin, ['SCHOOL_ADMIN'], false)).not.toContain('Leave requests')
    expect(labels(admin, ['SCHOOL_ADMIN'], true)).toContain('Leave requests')
  })

  it('the principal and a class teacher keep it', () => {
    expect(labels(ROLE_PERMISSIONS.PRINCIPAL!.concat('leave:approve'), ['PRINCIPAL'], true)).toContain('Leave requests')
    expect(labels(ROLE_PERMISSIONS.TEACHER!, ['TEACHER'], false)).toContain('Leave requests')
  })
})
