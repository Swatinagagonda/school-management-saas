import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { PenLine, Trash2, Upload } from 'lucide-react'
import { useRef, useState } from 'react'
import { ApiError, fetchImageDataUrl } from '@/api/client'
import { removeSchoolSignature, uploadSchoolSignature } from '@/api/endpoints/schoolAdmin'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'

const MAX_BYTES = 2 * 1024 * 1024
const ACCEPTED = ['image/png', 'image/jpeg', 'image/webp']

/**
 * Upload, preview and remove the principal's signature, printed above
 * "Principal" on every student ID card. Shown only to those who configure
 * the school, and the server keeps the file to them too.
 *
 * The checks here only save a wasted upload; the server decides by reading
 * the file itself, whatever the browser says it is.
 */
export function SchoolSignatureCard({ signatureUrl }: { signatureUrl: string | null | undefined }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const input = useRef<HTMLInputElement>(null)
  const [error, setError] = useState<string | null>(null)

  const signatureQuery = useQuery({
    queryKey: ['settings', 'school', 'signature', signatureUrl],
    queryFn: () => fetchImageDataUrl(signatureUrl!),
    enabled: Boolean(signatureUrl),
    staleTime: Infinity,
  })
  const preview = signatureUrl ? (signatureQuery.data ?? null) : null

  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['settings', 'school'] })
  const upload = useMutation({ mutationFn: uploadSchoolSignature, onSuccess: refresh })
  const remove = useMutation({ mutationFn: removeSchoolSignature, onSuccess: refresh })

  async function onFile(file: File | undefined) {
    if (!file) return
    setError(null)
    if (!ACCEPTED.includes(file.type)) {
      setError('Choose a PNG, JPEG or WebP image.')
      return
    }
    if (file.size > MAX_BYTES) {
      setError('The signature must be 2 MB or smaller.')
      return
    }
    try {
      await upload.mutateAsync(file)
      toast.success('Signature updated. It prints on every ID card.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not upload the signature.')
    } finally {
      if (input.current) input.current.value = ''
    }
  }

  async function onRemove() {
    const ok = await confirm({
      title: 'Remove the signature?',
      description: 'ID cards will have a blank line above "Principal" to sign by hand.',
      confirmLabel: 'Remove signature',
      tone: 'danger',
    })
    if (!ok) return
    try {
      await remove.mutateAsync()
      toast.success('Signature removed.')
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not remove the signature.')
    }
  }

  return (
    <Card>
      <CardHeader
        title="Principal's signature"
        description="Printed above Principal on student ID cards. Sign on white paper and take a clear photo, or use a PNG with no background. Up to 2 MB."
      />
      <CardBody className="space-y-4">
        {error && <Alert tone="danger">{error}</Alert>}
        <div className="flex flex-wrap items-center gap-4">
          {/* On white, as it prints: a dark screen must not hide dark ink. */}
          <div
            data-fixed-colors
            className="flex h-20 w-48 items-center justify-center overflow-hidden rounded-lg border border-ink-200 bg-white"
          >
            {preview ? (
              <img src={preview} alt="Principal's signature" className="size-full object-contain p-2" />
            ) : (
              <PenLine className="size-8 text-ink-300" aria-label="No signature yet" />
            )}
          </div>
          <div className="flex flex-wrap gap-2">
            <input
              ref={input}
              type="file"
              accept={ACCEPTED.join(',')}
              className="sr-only"
              id="school-signature-file"
              // Reached through the button below: named for a screen reader, but not a second Tab stop.
              aria-label="Choose a signature file"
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
              {signatureUrl ? 'Replace signature' : 'Upload signature'}
            </Button>
            {signatureUrl && (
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
        </div>
      </CardBody>
    </Card>
  )
}
