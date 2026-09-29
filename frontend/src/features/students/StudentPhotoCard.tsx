import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Camera, Trash2, Upload } from 'lucide-react'
import { useRef, useState } from 'react'
import { ApiError } from '@/api/client'
import { removeStudentPhoto, uploadStudentPhoto } from '@/api/endpoints/students'
import type { StudentDetail } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { useToast } from '@/components/ui/ToastProvider'

const MAX_BYTES = 2 * 1024 * 1024
const ACCEPTED = ['image/png', 'image/jpeg', 'image/webp']

/**
 * The student's photo, with upload and remove for those who may edit.
 *
 * The browser checks only save a wasted upload; the server decides by reading
 * the file itself.
 */
export function StudentPhotoCard({ student, canEdit }: { student: StudentDetail; canEdit: boolean }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const input = useRef<HTMLInputElement>(null)
  const [error, setError] = useState<string | null>(null)

  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['students'] })
  const upload = useMutation({ mutationFn: (file: File) => uploadStudentPhoto(student.id, file), onSuccess: refresh })
  const remove = useMutation({ mutationFn: () => removeStudentPhoto(student.id), onSuccess: refresh })

  async function onFile(file: File | undefined) {
    if (!file) return
    setError(null)
    if (!ACCEPTED.includes(file.type)) {
      setError('Choose a PNG, JPEG or WebP image.')
      return
    }
    if (file.size > MAX_BYTES) {
      setError('The photo must be 2 MB or smaller.')
      return
    }
    try {
      await upload.mutateAsync(file)
      toast.success('Photo updated.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not upload the photo.')
    } finally {
      if (input.current) input.current.value = ''
    }
  }

  async function onRemove() {
    const ok = await confirm({
      title: `Remove ${student.firstName}'s photo?`,
      confirmLabel: 'Remove photo',
      tone: 'danger',
    })
    if (!ok) return
    try {
      await remove.mutateAsync()
      toast.success('Photo removed.')
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not remove the photo.')
    }
  }

  return (
    <Card>
      <CardHeader title="Photo" icon={<Camera className="size-[18px]" aria-hidden="true" />} />
      <CardBody className="space-y-4">
        {error && <Alert tone="danger">{error}</Alert>}
        <div className="flex flex-wrap items-center gap-4">
          <PersonPhoto name={student.fullName} photoUrl={student.photoUrl} size="xl" />
          {canEdit && (
            <div className="flex flex-col gap-2">
              <input
                ref={input}
                id="student-photo-file"
                type="file"
                accept={ACCEPTED.join(',')}
                className="sr-only"
                onChange={(e) => void onFile(e.target.files?.[0])}
              />
              <Button
                type="button"
                size="sm"
                variant="secondary"
                isLoading={upload.isPending}
                onClick={() => input.current?.click()}
                leftIcon={<Upload className="size-4" aria-hidden="true" />}
              >
                {student.photoUrl ? 'Replace photo' : 'Upload photo'}
              </Button>
              {student.photoUrl && (
                <Button
                  type="button"
                  size="sm"
                  variant="ghost"
                  isLoading={remove.isPending}
                  onClick={() => void onRemove()}
                  leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                >
                  Remove
                </Button>
              )}
            </div>
          )}
        </div>
        {canEdit && <p className="text-xs text-ink-500">PNG, JPEG or WebP, up to 2 MB. A passport-style photo works best.</p>}
      </CardBody>
    </Card>
  )
}
