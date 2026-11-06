/** Where to go after a step: Documents when allowed, then Classes and subjects for a teacher, then Done. */
export function nextJoiningStep(after: 1 | 2 | 3, staffId: string, opts: { canDocuments: boolean; teaching: boolean; canAssign: boolean }): string {
  if (after < 2 && opts.canDocuments) return `/staff/join/${staffId}/documents`
  if (after < 3 && opts.teaching && opts.canAssign) return `/staff/join/${staffId}/classes`
  return `/staff/join/${staffId}/done`
}
