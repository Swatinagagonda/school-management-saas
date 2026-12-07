import type { FeeStructureResponse, SchoolClassResponse } from '@/api/types'

/** Classes that could take a copy of these fees (2026-12-07): no active fee list for the same campus yet. */
export function classesWithoutFees(source: FeeStructureResponse, classes: SchoolClassResponse[],
  structures: FeeStructureResponse[]): SchoolClassResponse[] {
  const taken = new Set(structures.filter((s) => s.active && (s.campusId ?? '') === (source.campusId ?? '')).map((s) => s.classId))
  return classes.filter((c) => !taken.has(c.id))
}
