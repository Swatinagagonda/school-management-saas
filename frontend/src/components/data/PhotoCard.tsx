import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Camera, Trash2, Upload } from 'lucide-react'
import { useRef, useState } from 'react'
import { ApiError } from '@/api/client'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { useToast } from '@/components/ui/ToastProvider'
import { MY_PHOTO_KEY } from '@/components/ui/myPhotoKey'

const MAX_BYTES = 2 * 1024 * 1024
const ACCEPTED = ['image/png', 'image/jpeg', 'image/webp']

interface PhotoCardProps {
  /** Full name, for the placeholder initials and the confirm dialog. */
  name: string
  firstName: string
  photoUrl?: string | null
  canEdit: boolean
  inputId: string
  upload: (file: File) => Promise<unknown>
  remove: () => Promise<unknown>
  /** Queries to refresh once the photo changes. */
  invalidate: readonly unknown[]
  hint?: string
  /** The card's heading; "Photo" when not given. */
  title?: string
}

/**
 * A person's photo, with upload and remove for those who may edit. Used for
 * students and staff.
 *
 * The browser checks only save a wasted upload; the server decides by reading
 * the file itself.
 */
export function PhotoCard({ name, firstName, photoUrl, canEdit, inputId, upload, remove, invalidate, hint, title = 'Photo' }: PhotoCardProps) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const input = useRef<HTMLInputElement>(null)
  const [error, setError] = useState<string | null>(null)

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: invalidate })
    // It may be the signed-in person's own photo, shown in the top bar.
    void queryClient.invalidateQueries({ queryKey: MY_PHOTO_KEY })
  }
  const uploading = useMutation({ mutationFn: upload, onSuccess: refresh })
  const removing = useMutation({ mutationFn: remove, onSuccess: refresh })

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
      await uploading.mutateAsync(file)
      toast.success('Photo updated.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not upload the photo.')
    } finally {
      if (input.current) input.current.value = ''
    }
  }

  async function onRemove() {
    const ok = await confirm({
      title: `Remove ${firstName}'s photo?`,
      confirmLabel: 'Remove photo',
      tone: 'danger',
    })
    if (!ok) return
    try {
      await removing.mutateAsync()
      toast.success('Photo removed.')
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not remove the photo.')
    }
  }

  return (
    <Card>
      <CardHeader title={title} icon={<Camera className="size-[18px]" aria-hidden="true" />} />
      <CardBody className="space-y-4">
        {error && <Alert tone="danger">{error}</Alert>}
        <div className="flex flex-wrap items-center gap-4">
          <PersonPhoto name={name} photoUrl={photoUrl ?? undefined} size="xl" />
          {canEdit && (
            <div className="flex flex-col gap-2">
              <input
                ref={input}
                id={inputId}
                type="file"
                accept={ACCEPTED.join(',')}
                className="sr-only"
                // Reached through the button below: named for a screen reader, but not a second Tab stop.
                aria-label="Choose a photo file"
                tabIndex={-1}
                onChange={(e) => void onFile(e.target.files?.[0])}
              />
              <Button
                type="button"
                size="sm"
                variant="secondary"
                isLoading={uploading.isPending}
                onClick={() => input.current?.click()}
                leftIcon={<Upload className="size-4" aria-hidden="true" />}
              >
                {photoUrl ? 'Replace photo' : 'Upload photo'}
              </Button>
              {photoUrl && (
                <Button
                  type="button"
                  size="sm"
                  variant="dangerGhost"
                  isLoading={removing.isPending}
                  onClick={() => void onRemove()}
                  leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                >
                  Remove
                </Button>
              )}
            </div>
          )}
        </div>
        {canEdit && (
          <p className="text-xs text-ink-500">
            PNG, JPEG or WebP, up to 2 MB. {hint ?? 'A passport-style photo works best.'}
          </p>
        )}
      </CardBody>
    </Card>
  )
}
