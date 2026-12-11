import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Landmark, TimerReset } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchFeeSettings, updateFeeSettings } from '@/api/endpoints/finance'
import type { FeeSettings, LateFeeMode } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useSaved } from '@/lib/useSaved'
import { SaveStatus } from '@/components/ui/SaveStatus'
import { describeLateFee } from '../print/format'
import { isAmount } from './labels'
import { type LateFeeForm, validateLateFee } from './lateFeeForm'

const MODES: { value: LateFeeMode; label: string }[] = [
  { value: 'NONE', label: 'No late fee' },
  { value: 'FIXED', label: 'A fixed amount, once' },
  { value: 'PER_DAY', label: 'An amount for every day late' },
]

type Form = LateFeeForm

function toForm(s: FeeSettings): Form {
  return {
    lateFeeMode: s.lateFeeMode,
    lateFeeAmount: s.lateFeeMode === 'NONE' ? '' : s.lateFeeAmount,
    lateFeeGraceDays: String(s.lateFeeGraceDays),
    lateFeeMax: s.lateFeeMax ?? '',
    bankName: s.bankName ?? '',
    bankAccountName: s.bankAccountName ?? '',
    bankAccountNumber: s.bankAccountNumber ?? '',
    bankIfsc: s.bankIfsc ?? '',
    bankBranch: s.bankBranch ?? '',
    upiId: s.upiId ?? '',
    voucherNote: s.voucherNote ?? '',
  }
}

/**
 * The late-fee rule, and the bank details printed on every fee voucher.
 *
 * Saving applies the rule to unpaid, late invoices straight away; after that
 * it is applied every night on its own.
 */
export function LateFeeSection() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const { can } = useAuth()
  const canEdit = can('fee:manage')
  const query = useQuery({ queryKey: ['fees', 'settings'], queryFn: fetchFeeSettings })

  // The saved settings seed the form once; after that it is the user's.
  const [form, setForm] = useState<Form | null>(null)
  const [error, setError] = useState<string | null>(null)
  const current = form ?? (query.data ? toForm(query.data) : null)

  const button = useSaved()
  const save = useMutation({
    mutationFn: (values: Form) => {
      const late = values.lateFeeMode !== 'NONE'
      return updateFeeSettings({
        lateFeeMode: values.lateFeeMode as LateFeeMode,
        lateFeeAmount: late ? values.lateFeeAmount.trim() : '0',
        lateFeeGraceDays: late ? Number(values.lateFeeGraceDays) : 0,
        lateFeeMax: values.lateFeeMode === 'PER_DAY' && values.lateFeeMax.trim() ? values.lateFeeMax.trim() : undefined,
        bankName: values.bankName.trim() || undefined,
        bankAccountName: values.bankAccountName.trim() || undefined,
        bankAccountNumber: values.bankAccountNumber.trim() || undefined,
        bankIfsc: values.bankIfsc.trim() || undefined,
        bankBranch: values.bankBranch.trim() || undefined,
        upiId: values.upiId.trim() || undefined,
        voucherNote: values.voucherNote.trim() || undefined,
      })
    },
    onSuccess: (saved) => {
      queryClient.setQueryData(['fees', 'settings'], saved)
      void queryClient.invalidateQueries({ queryKey: ['finance'] })
      setForm(null)
      button.markSaved()
      toast.success('Fee settings saved. Late fee bills have been updated.')
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not save the fee settings.'),
  })

  if (query.isPending) return <Card><CardBody><TableSkeleton rows={4} columns={2} /></CardBody></Card>
  if (query.isError || !current) {
    return (
      <Card>
        <CardBody className="p-0">
          <ErrorState message="Fee settings could not be loaded." onRetry={() => void query.refetch()} />
        </CardBody>
      </Card>
    )
  }

  const set = (key: keyof Form) => (value: string) => setForm({ ...current, [key]: value })
  const mode = current.lateFeeMode as LateFeeMode
  const preview =
    mode !== 'NONE' && isAmount(current.lateFeeAmount) && Number(current.lateFeeAmount) > 0
      ? describeLateFee({
          mode,
          amount: current.lateFeeAmount,
          graceDays: Number(current.lateFeeGraceDays) || 0,
          max: mode === 'PER_DAY' && isAmount(current.lateFeeMax) ? current.lateFeeMax : null,
        })
      : null

  function onSave() {
    const problem = validateLateFee(current!)
    setError(problem)
    if (!problem) save.mutate(current!)
  }

  return (
    <div className="space-y-6">
      {error && <Alert tone="danger">{error}</Alert>}

      <Card>
        <CardHeader
          title="Late fee"
          icon={<TimerReset className="size-[18px]" aria-hidden="true" />}
          description="Added to unpaid fee bills after the due date. A concession can exempt a student."
        />
        <CardBody className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <label htmlFor="late-mode" className="mb-1.5 block text-sm font-medium text-ink-700">How it works</label>
              <select id="late-mode" className={fieldStyles} value={mode} disabled={!canEdit}
                onChange={(e) => set('lateFeeMode')(e.target.value)}>
                {MODES.map((m) => <option key={m.value} value={m.value}>{m.label}</option>)}
              </select>
            </div>
            {mode !== 'NONE' && (
              <>
                <Input label={mode === 'PER_DAY' ? 'Amount per day' : 'Amount'} required inputMode="decimal"
                  disabled={!canEdit} value={current.lateFeeAmount} onChange={(e) => set('lateFeeAmount')(e.target.value)} />
                <Input label="Grace days" inputMode="numeric" hint="Days after the due date before it starts"
                  disabled={!canEdit} value={current.lateFeeGraceDays} onChange={(e) => set('lateFeeGraceDays')(e.target.value)} />
                {mode === 'PER_DAY' && (
                  <Input label="Maximum per fee bill" inputMode="decimal" hint="Leave blank for no limit"
                    disabled={!canEdit} value={current.lateFeeMax} onChange={(e) => set('lateFeeMax')(e.target.value)} />
                )}
              </>
            )}
          </div>
          {preview && <p className="rounded-lg bg-ink-50 px-3 py-2 text-sm text-ink-700">{preview}</p>}
        </CardBody>
      </Card>

      <Card>
        <CardHeader
          title="Bank details on vouchers"
          icon={<Landmark className="size-[18px]" aria-hidden="true" />}
          description="Printed on every fee voucher so parents can pay at the bank or by UPI. All optional."
        />
        <CardBody className="grid gap-4 sm:grid-cols-2">
          <Input label="Bank name" disabled={!canEdit} value={current.bankName} onChange={(e) => set('bankName')(e.target.value)} />
          <Input label="Branch" disabled={!canEdit} value={current.bankBranch} onChange={(e) => set('bankBranch')(e.target.value)} />
          <Input label="Account name" disabled={!canEdit} value={current.bankAccountName} onChange={(e) => set('bankAccountName')(e.target.value)} />
          <Input label="Account number" inputMode="numeric" disabled={!canEdit} value={current.bankAccountNumber}
            onChange={(e) => set('bankAccountNumber')(e.target.value)} />
          <Input label="IFSC" placeholder="SBIN0001234" disabled={!canEdit} value={current.bankIfsc}
            onChange={(e) => set('bankIfsc')(e.target.value.toUpperCase())} />
          <Input label="UPI ID" placeholder="school@okaxis" disabled={!canEdit} value={current.upiId}
            onChange={(e) => set('upiId')(e.target.value)} />
          <div className="sm:col-span-2">
            <Input label="Note on every voucher" maxLength={500} placeholder="For example: Fees once paid are not refunded."
              disabled={!canEdit} value={current.voucherNote} onChange={(e) => set('voucherNote')(e.target.value)} />
          </div>
        </CardBody>
      </Card>

      {canEdit && (
        <div className="flex flex-wrap items-center gap-2">
          <Button onClick={onSave} isLoading={save.isPending} disabled={form === null} saved={button.saved}>Save fee settings</Button>
          {form !== null && (
            <Button variant="secondary" onClick={() => { setForm(null); setError(null) }}>Discard changes</Button>
          )}
          {/* Plain words beside the button (owner, 2026-12-07): a faded button only means nothing changed yet. */}
          <SaveStatus changed={form !== null} saved={button.saved} />
        </div>
      )}
    </div>
  )
}
