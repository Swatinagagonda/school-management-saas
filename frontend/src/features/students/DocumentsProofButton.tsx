import { useQuery } from '@tanstack/react-query'
import { FileCheck2 } from 'lucide-react'
import { fetchStudentDocuments } from '@/api/endpoints/documents'
import { Button } from '@/components/ui/Button'
import { useDocumentsProof } from './useStudentPdfs'

/**
 * "Documents received (PDF)" (owner, 2026-11-06): the family's proof of what the school holds, on the
 * school's letterhead. Shown once at least one document is received; the rest print as "Not received yet".
 */
export function DocumentsProofButton({ studentId, name, size = 'md', label = 'Document receipt (PDF)' }: {
  studentId: string
  name: string
  size?: 'sm' | 'md' | 'lg'
  label?: string
}) {
  const query = useQuery({ queryKey: ['students', studentId, 'documents'], queryFn: () => fetchStudentDocuments(studentId) })
  const proof = useDocumentsProof()
  if (!query.data?.some((d) => d.status !== 'NOT_RECEIVED')) return null
  return (
    <Button
      variant="secondary"
      size={size}
      onClick={() => proof.mutate({ id: studentId, name })}
      isLoading={proof.isPending}
      leftIcon={<FileCheck2 className="size-4" aria-hidden="true" />}
    >
      {label}
    </Button>
  )
}
