import { FileText } from 'lucide-react'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { useAdmissionReceipt } from './useStudentPdfs'

/** "Admission receipt (PDF)" on a student's page: for any student, since it records an admission that happened. */
export function AdmissionReceiptButton({ studentId, name }: { studentId: string; name: string }) {
  const receipt = useAdmissionReceipt()
  return (
    <Button
      variant="secondary"
      onClick={() => receipt.mutate({ id: studentId, name })}
      isLoading={receipt.isPending}
      leftIcon={<FileText className="size-4" aria-hidden="true" />}
    >
      Admission receipt (PDF)
    </Button>
  )
}

/** The note a just-admitted student's page opens with: the receipt for the family, one tap away. */
export function JustAdmittedNote({ studentId, name }: { studentId: string; name: string }) {
  const receipt = useAdmissionReceipt()
  return (
    <Alert
      tone="success"
      className="mb-6"
      title={`${name} is admitted.`}
      action={
        <Button
          size="sm"
          variant="success"
          onClick={() => receipt.mutate({ id: studentId, name })}
          isLoading={receipt.isPending}
          leftIcon={<FileText className="size-4" aria-hidden="true" />}
        >
          Save admission receipt (PDF)
        </Button>
      }
    >
      Give the family their admission receipt.
    </Alert>
  )
}
