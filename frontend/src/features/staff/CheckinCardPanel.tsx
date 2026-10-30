import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { QrCode as QrIcon, RefreshCw } from 'lucide-react'
import { ApiError } from '@/api/client'
import { fetchCheckinCard, reissueCheckinCard } from '@/api/endpoints/staff'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { QrCode } from '@/components/ui/QrCode'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { PrintLink } from '@/features/finance/print/PrintLink'

/**
 * The staff member's check-in card: the QR code an administrator scans each
 * morning, a printable check-in card, and a way to replace a lost card. The
 * staff ID card is its own button at the top of the page.
 *
 * Shown only to those who may edit staff: the code is what checks this person
 * in, so it is not on the ordinary profile.
 */
export function CheckinCardPanel({ staffId, firstName }: { staffId: string; firstName: string }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const query = useQuery({ queryKey: ['staff', staffId, 'checkin-card'], queryFn: () => fetchCheckinCard(staffId) })

  const reissue = useMutation({
    mutationFn: () => reissueCheckinCard(staffId),
    onSuccess: (card) => queryClient.setQueryData(['staff', staffId, 'checkin-card'], card),
  })

  async function onReissue() {
    const ok = await confirm({
      title: `Issue a new card for ${firstName}?`,
      description: 'The old card stops working straight away. Print and hand over the new one.',
      confirmLabel: 'Issue new card',
      tone: 'danger',
    })
    if (!ok) return
    try {
      await reissue.mutateAsync()
      toast.success('New card issued. The old card no longer works.')
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not issue a new card.')
    }
  }

  return (
    <Card>
      <CardHeader
        title="Check-in card"
        icon={<QrIcon className="size-[18px]" aria-hidden="true" />}
        description="Scanned each morning to mark attendance."
      />
      <CardBody className="space-y-3">
        {query.isPending && <Skeleton className="mx-auto size-40" />}
        {query.isError && (
          <ErrorState message="The card could not be loaded." onRetry={() => void query.refetch()} />
        )}
        {query.data && (
          <>
            <div className="flex justify-center">
              <QrCode value={query.data.qrPayload} size={160} label={`Check-in QR code for ${query.data.fullName}`} />
            </div>
            <div className="flex flex-wrap justify-center gap-2">
              <PrintLink to={`/print/staff-card/${staffId}`} label="Print check-in card" className="border border-ink-200" />
              <Button
                variant="ghost"
                size="sm"
                isLoading={reissue.isPending}
                onClick={() => void onReissue()}
                leftIcon={<RefreshCw className="size-4" aria-hidden="true" />}
              >
                Issue new card
              </Button>
            </div>
            <p className="text-xs text-ink-500">
              If a card is lost or lent out, issue a new one: the old card stops working at once.
            </p>
          </>
        )}
      </CardBody>
    </Card>
  )
}
