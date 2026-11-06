import type { StudentDocument } from '@/api/types'

/** Originals still with the school: what a student who leaves should get back. Copies stay. */
export function originalsToReturn(documents: StudentDocument[]): StudentDocument[] {
  return documents.filter((document) => document.status === 'RECEIVED' && document.original)
}
