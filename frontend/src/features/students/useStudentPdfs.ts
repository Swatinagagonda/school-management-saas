import { useMutation } from '@tanstack/react-query'
import { ApiError } from '@/api/client'
import { downloadAdmissionReceipt, downloadDocumentsProof, downloadStaffDocumentsProof } from '@/api/endpoints/studentPdfs'
import { useToast } from '@/components/ui/ToastProvider'

export function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback
}

/** "Documents received", saved as a PDF for the family: what the school holds, and what is still to come. */
export function useDocumentsProof(kind: 'student' | 'staff' = 'student') {
  const toast = useToast()
  return useMutation({
    mutationFn: (person: { id: string; name: string }) =>
      kind === 'staff' ? downloadStaffDocumentsProof(person.id) : downloadDocumentsProof(person.id),
    onSuccess: (_done, student) => toast.success(`${student.name}'s documents received is in your downloads.`),
    onError: (err) => toast.error(errorText(err, 'Could not make the documents received PDF.')),
  })
}

/** The admission receipt, saved as a PDF. Any student's: it records an admission that happened. */
export function useAdmissionReceipt() {
  const toast = useToast()
  return useMutation({
    mutationFn: (student: { id: string; name: string }) => downloadAdmissionReceipt(student.id),
    onSuccess: (_done, student) => toast.success(`${student.name}'s admission receipt is in your downloads.`),
    onError: (err) => toast.error(errorText(err, 'Could not make the admission receipt.')),
  })
}
