import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { IdCard, Power, RefreshCw } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchStaffCard, reissueStaffCard, switchOffStaffCard, switchOnStaffCard } from '@/api/endpoints/staff'
import type { StaffCardStatus } from '@/api/types'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { showDate } from '@/lib/dates'

/**
 * The staff member's ID card after printing: whether it works, and the
 * office's three actions -- switch it off (it fails the verify page and
 * cannot check in), switch it back on, or issue a new card for a lost or
 * stolen one. Printing the card again keeps the same code.
 *
 * Shown only to those who may edit staff. The card's code is never shown.
 */
export function StaffCardPanel({ staffId, firstName }: { staffId: string; firstName: string }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const key = ['staff', staffId, 'card']
  const query = useQuery({ queryKey: key, queryFn: () => fetchStaffCard(staffId) })
  const [askingWhy, setAskingWhy] = useState(false)

  const done = (status: StaffCardStatus) => queryClient.setQueryData(key, status)
  const failed = (fallback: string) => (err: unknown) => toast.error(err instanceof ApiError ? err.message : fallback)

  const switchOn = useMutation({
    mutationFn: () => switchOnStaffCard(staffId),
    onSuccess: (status) => {
      done(status)
      toast.success(`${firstName}'s card works again.`)
    },
    onError: failed('Could not switch the card on.'),
  })
  const reissue = useMutation({
    mutationFn: () => reissueStaffCard(staffId),
    onSuccess: (status) => {
      done(status)
      toast.success('New card issued. The old card no longer works. Print the new one from "Staff ID card".')
    },
    onError: failed('Could not issue a new card.'),
  })

  async function onReissue() {
    const ok = await confirm({
      title: `Issue a new card for ${firstName}?`,
      description: 'For a lost or stolen card. The old card stops working straight away, then print the new one from "Staff ID card".',
      confirmLabel: 'Issue new card',
      tone: 'danger',
    })
    if (ok) reissue.mutate()
  }

  return (
    <Card>
      <CardHeader
        title="ID card"
        icon={<IdCard className="size-[18px]" aria-hidden="true" />}
        description="Its QR code checks them in and shows on a phone whether the card is valid."
      />
      <CardBody className="space-y-3">
        {query.isPending && <Skeleton className="h-16 w-full" />}
        {query.isError && <ErrorState message="The card could not be loaded." onRetry={() => void query.refetch()} />}
        {query.data && (
          <>
            <div className="flex flex-wrap items-center gap-2">
              {query.data.on
                ? <Badge tone="success">Working</Badge>
                : <Badge tone="danger">Switched off</Badge>}
              <span className="text-sm text-ink-600">
                {query.data.on
                  ? 'Shows as valid and checks in.'
                  : `Switched off${query.data.switchedOffByName ? ` by ${query.data.switchedOffByName}` : ''}${
                    query.data.switchedOffAt ? ` on ${showDate(query.data.switchedOffAt)}` : ''}.`}
              </span>
            </div>
            {!query.data.on && query.data.switchedOffReason && (
              <p className="text-sm text-ink-700">Reason: {query.data.switchedOffReason}</p>
            )}
            <div className="flex flex-wrap gap-2">
              {query.data.on ? (
                <Button variant="secondary" size="sm" onClick={() => setAskingWhy(true)}
                  leftIcon={<Power className="size-4" aria-hidden="true" />}>
                  Switch off
                </Button>
              ) : (
                <Button variant="secondary" size="sm" isLoading={switchOn.isPending} onClick={() => switchOn.mutate()}
                  leftIcon={<Power className="size-4" aria-hidden="true" />}>
                  Switch on
                </Button>
              )}
              <Button variant="ghost" size="sm" isLoading={reissue.isPending} onClick={() => void onReissue()}
                leftIcon={<RefreshCw className="size-4" aria-hidden="true" />}>
                Issue new card
              </Button>
            </div>
            <p className="text-xs text-ink-500">
              Printing the card again keeps the same code. Only a new card changes it.
            </p>
          </>
        )}
      </CardBody>
      {askingWhy && (
        <SwitchOffDialog
          firstName={firstName}
          onClose={() => setAskingWhy(false)}
          onSwitchOff={async (reason) => {
            try {
              done(await switchOffStaffCard(staffId, reason))
              setAskingWhy(false)
              toast.success(`${firstName}'s card is switched off.`)
            } catch (err) {
              failed('Could not switch the card off.')(err)
            }
          }}
        />
      )}
    </Card>
  )
}

function SwitchOffDialog({ firstName, onClose, onSwitchOff }: {
  firstName: string
  onClose: () => void
  onSwitchOff: (reason: string) => Promise<void>
}) {
  const [reason, setReason] = useState('')
  const [busy, setBusy] = useState(false)
  return (
    <Modal
      open
      onClose={onClose}
      size="sm"
      title={`Switch off ${firstName}'s card?`}
      description="It shows as not valid when scanned and cannot check in, until you switch it on again."
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button
            variant="danger"
            isLoading={busy}
            onClick={async () => {
              setBusy(true)
              await onSwitchOff(reason.trim())
              setBusy(false)
            }}
          >
            Switch off
          </Button>
        </>
      }
    >
      <Input
        label="Reason (optional)"
        placeholder="e.g. Reported lost"
        maxLength={200}
        hint="Shown to whoever scans the card."
        value={reason}
        onChange={(e) => setReason(e.target.value)}
      />
    </Modal>
  )
}
