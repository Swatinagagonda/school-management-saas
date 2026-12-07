/**
 * Whoever may make a new student's first bill (owner, 2026-12-07): the one who makes the monthly bills, or the
 * one who collects fees. In a village school one admin admits and collects.
 */
export function canBillAtAdmission(can: (permission: string) => boolean): boolean {
  return can('fee:generate') || can('fee:collect')
}

/** Where a new admission goes once saved (owner, 2026-12-07): Fees first for whoever bills, else Documents. */
export function afterProfile(studentId: string, canBill: boolean): string {
  return `/students/admit/${studentId}/${canBill ? 'fees' : 'documents'}`
}
