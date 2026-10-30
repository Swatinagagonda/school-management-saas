import { useMutation } from '@tanstack/react-query'
import { ApiError } from '@/api/client'
import { downloadStudentIdCard } from '@/api/endpoints/idCards'
import { useToast } from '@/components/ui/ToastProvider'

export function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback
}

/** One child's ID card, saved as a PDF. The server refuses a child who has left, and says why. */
export function useStudentIdCard() {
  const toast = useToast()
  return useMutation({
    mutationFn: (student: { id: string; name: string }) => downloadStudentIdCard(student.id),
    onSuccess: (_done, student) => toast.success(`${student.name}'s ID card is in your downloads.`),
    onError: (err) => toast.error(errorText(err, 'Could not make the ID card.')),
  })
}
