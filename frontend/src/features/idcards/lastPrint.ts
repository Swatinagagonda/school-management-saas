import type { ValidFor } from '@/api/endpoints/idCardDesign'

/**
 * The Print tab's last choices (owner, 2026-12-06): Class, Section, Design and Valid for, for student cards and for
 * staff cards, so the tab opens where this person left it. Kept in this browser only, per school and person, and
 * nothing else: no names, no cards. A convenience, so it may be empty (a private window), and a choice that is no
 * longer there (a class removed, a style deleted) is simply not used.
 */
export interface LastPrint {
  classId: string
  sectionId: string
  studentLook: string
  studentValid: ValidFor | ''
  staffLook: string
  staffValid: ValidFor | ''
}

const EMPTY: LastPrint = { classId: '', sectionId: '', studentLook: '', studentValid: '', staffLook: '', staffValid: '' }
const VALID: ValidFor[] = ['SESSION', 'ONE_YEAR', 'TWO_YEARS']

function key(schoolId: string | undefined, userId: string | undefined) {
  return `idcards:print:${schoolId ?? 'none'}:${userId ?? 'anyone'}`
}

const text = (value: unknown) => (typeof value === 'string' && value.length <= 80 ? value : '')
const valid = (value: unknown): ValidFor | '' => (VALID.includes(value as ValidFor) ? (value as ValidFor) : '')

export function readLastPrint(schoolId: string | undefined, userId: string | undefined): LastPrint {
  try {
    const raw = localStorage.getItem(key(schoolId, userId))
    const saved = raw ? (JSON.parse(raw) as Partial<Record<keyof LastPrint, unknown>>) : null
    if (saved && typeof saved === 'object') {
      return {
        classId: text(saved.classId),
        sectionId: text(saved.sectionId),
        studentLook: text(saved.studentLook),
        studentValid: valid(saved.studentValid),
        staffLook: text(saved.staffLook),
        staffValid: valid(saved.staffValid),
      }
    }
  } catch {
    // Storage blocked or damaged: start fresh.
  }
  return EMPTY
}

export function rememberLastPrint(schoolId: string | undefined, userId: string | undefined, change: Partial<LastPrint>) {
  try {
    const next = { ...readLastPrint(schoolId, userId), ...change }
    localStorage.setItem(key(schoolId, userId), JSON.stringify(next))
  } catch {
    // Not remembered this time; nothing else depends on it.
  }
}
