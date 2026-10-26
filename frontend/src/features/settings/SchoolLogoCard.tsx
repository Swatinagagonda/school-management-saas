import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ImageIcon, Trash2, Upload } from 'lucide-react'
import { useRef, useState } from 'react'
import { ApiError, fetchImageDataUrl } from '@/api/client'
import { removeSchoolLogo, uploadSchoolLogo } from '@/api/endpoints/schoolAdmin'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { useAuth } from '@/features/auth/AuthProvider'

const MAX_BYTES = 2 * 1024 * 1024
const ACCEPTED = ['image/png', 'image/jpeg', 'image/webp']

/**
 * Upload, preview and remove the school logo.
 *
 * The checks here only save a wasted upload; the server decides by reading
 * the file itself, whatever the browser says it is.
 */
export function SchoolLogoCard({ logoUrl, canEdit }: { logoUrl: string | null | undefined; canEdit: boolean }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const input = useRef<HTMLInputElement>(null)
  const [error, setError] = useState<string | null>(null)

  const logoQuery = useQuery({
    queryKey: ['settings', 'school', 'logo', logoUrl],
    queryFn: () => fetchImageDataUrl(logoUrl!),
    enabled: Boolean(logoUrl),
    staleTime: Infinity,
  })
  const preview = logoUrl ? (logoQuery.data ?? null) : null

  const { refreshUser } = useAuth()
  // The menu and portal headers show the logo from the signed-in user, so
  // they change as soon as it does.
  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['settings', 'school'] })
    void refreshUser().catch(() => undefined)
  }
  const upload = useMutation({ mutationFn: uploadSchoolLogo, onSuccess: refresh })
  const remove = useMutation({ mutationFn: removeSchoolLogo, onSuccess: refresh })

  async function onFile(file: File | undefined) {
    if (!file) return
    setError(null)
    if (!ACCEPTED.includes(file.type)) {
      setError('Choose a PNG, JPEG or WebP image.')
      return
    }
    if (file.size > MAX_BYTES) {
      setError('The logo must be 2 MB or smaller.')
      return
    }
    try {
      await upload.mutateAsync(file)
      toast.success('Logo updated.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not upload the logo.')
    } finally {
      if (input.current) input.current.value = ''
    }
  }

  async function onRemove() {
    const ok = await confirm({
      title: 'Remove the logo?',
      description: 'Receipts and printouts will show the school name without a logo.',
      confirmLabel: 'Remove logo',
      tone: 'danger',
    })
    if (!ok) return
    try {
      await remove.mutateAsync()
      toast.success('Logo removed.')
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not remove the logo.')
    }
  }

  return (
    <Card>
      <CardHeader title="Logo" description="PNG, JPEG or WebP, up to 2 MB. A square image works best." />
      <CardBody className="space-y-4">
        {error && <Alert tone="danger">{error}</Alert>}
        <div className="flex flex-wrap items-center gap-4">
          <div className="flex size-24 items-center justify-center overflow-hidden rounded-lg border border-ink-200 bg-ink-50">
            {preview ? (
              <img src={preview} alt="School logo" className="size-full object-contain" />
            ) : (
              <ImageIcon className="size-8 text-ink-300" aria-label="No logo yet" />
            )}
          </div>
          {canEdit && (
            <div className="flex flex-wrap gap-2">
              <input
                ref={input}
                type="file"
                accept={ACCEPTED.join(',')}
                className="sr-only"
                id="school-logo-file"
                // Reached through the button below: named for a screen reader, but not a second Tab stop.
                aria-label="Choose a logo file"
                tabIndex={-1}
                onChange={(e) => void onFile(e.target.files?.[0])}
              />
              <Button
                type="button"
                variant="secondary"
                isLoading={upload.isPending}
                onClick={() => input.current?.click()}
                leftIcon={<Upload className="size-4" aria-hidden="true" />}
              >
                {logoUrl ? 'Replace logo' : 'Upload logo'}
              </Button>
              {logoUrl && (
                <Button
                  type="button"
                  variant="dangerGhost"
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
      </CardBody>
    </Card>
  )
}
