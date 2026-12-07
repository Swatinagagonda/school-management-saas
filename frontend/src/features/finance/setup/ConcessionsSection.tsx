import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { BadgePercent, Plus, Search, TriangleAlert, X } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchAllConcessions, fetchConcessions, fetchFeeHeads, grantConcession, revokeConcession } from '@/api/endpoints/finance'
import { fetchStudents } from '@/api/endpoints/students'
import type { ConcessionResponse, ConcessionType, StudentSummary } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { formatMoney } from '../money'
import { CONCESSION_LABELS, isAmount } from './labels'
import { localToday, showDate } from '@/lib/dates'
import { useSaved } from '@/lib/useSaved'

function today(): string {
  return localToday()
}

interface GrantForm {
  feeHeadId: string
  concessionType: ConcessionType
  value: string
  reason: string
  validFrom: string
  validTo: string
  exemptLateFee: boolean
}

/** Ready reasons (owner, 2026-12-07): one tap fills the reason; it can still be typed. */
const READY_REASONS = ['Sibling discount', 'Staff child', 'Right to Education seat', 'Merit scholarship', 'Financial help']

function describe(concession: ConcessionResponse): string {
  const amount = concession.concessionType === 'PERCENTAGE'
    ? `${concession.value.replace(/\.?0+$/, '')}% off`
    : `${formatMoney(concession.value)} off`
  return `${amount} ${concession.feeHeadName ?? 'all fees'}`
}

/**
 * Concessions: a sibling discount, a staff child's waiver, a scholarship.
 *
 * Per student, found by search. Every concession needs a reason -- it is money
 * the school chose not to collect, and someone will ask why.
 */
export function ConcessionsSection() {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canGrant = can('fee:waive')
  const toast = useToast()
  // Removing asks for a reason, recorded with who removed it (owner, 2026-12-07).
  const [removing, setRemoving] = useState<ConcessionResponse | null>(null)
  const [removeReason, setRemoveReason] = useState('')
  const allQuery = useQuery({ queryKey: ['fees', 'concessions', 'all'], queryFn: fetchAllConcessions })

  const [search, setSearch] = useState('')
  const debounced = useDebounced(search.trim(), 300)
  const [student, setStudent] = useState<StudentSummary | null>(null)
  const [form, setForm] = useState<GrantForm | null>(null)
  const [formError, setFormError] = useState<string | null>(null)

  const studentsQuery = useQuery({
    queryKey: ['students', 'search', debounced],
    queryFn: () => fetchStudents({ search: debounced, size: 8 }),
    enabled: debounced.length >= 2 && student === null,
  })
  const concessionsQuery = useQuery({
    queryKey: ['fees', 'concessions', student?.id],
    queryFn: () => fetchConcessions(student!.id),
    enabled: student !== null,
  })
  const headsQuery = useQuery({ queryKey: ['fees', 'heads'], queryFn: fetchFeeHeads, enabled: canGrant })

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: ['fees', 'concessions'] })

  const button = useSaved()
  const grant = useMutation({
    mutationFn: (values: GrantForm) =>
      grantConcession({
        studentId: student!.id,
        feeHeadId: values.feeHeadId || undefined,
        concessionType: values.concessionType,
        value: values.value.trim(),
        reason: values.reason.trim(),
        validFrom: values.validFrom,
        validTo: values.validTo || undefined,
        exemptLateFee: values.exemptLateFee,
      }),
    // Granting or removing an exemption changes fines at once.
    onSuccess: () => {
      invalidate()
      void queryClient.invalidateQueries({ queryKey: ['finance'] })
    },
  })
  const revoke = useMutation({
    mutationFn: ({ id, reason }: { id: string; reason: string }) => revokeConcession(id, reason),
    onSuccess: () => {
      invalidate()
      void queryClient.invalidateQueries({ queryKey: ['finance'] })
    },
  })

  function choose(picked: StudentSummary) {
    setStudent(picked)
    setSearch('')
    setForm(null)
  }

  async function onGrant() {
    if (!form) return
    if (!isAmount(form.value)) {
      setFormError('Enter the value as a number, with at most two decimals.')
      return
    }
    if (form.concessionType === 'PERCENTAGE' && Number(form.value) > 100) {
      setFormError('A percentage cannot be more than 100.')
      return
    }
    // Owner, 2026-12-07 (a): a fixed amount on all fees would come off every fee line, so it names one fee.
    if (form.concessionType === 'FIXED' && !form.feeHeadId && Number(form.value) > 0) {
      setFormError('A fixed amount must be on one fee. Choose the fee under "Applies to", or use a percentage for all fees.')
      return
    }
    if (!form.reason.trim()) {
      setFormError('Give a reason. It is shown to anyone who later asks why this family pays less.')
      return
    }
    setFormError(null)
    try {
      await grant.mutateAsync(form)
      toast.success(`Concession added for ${student!.fullName}.`)
      button.markSavedThen(() => setForm(null))
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not add this concession.')
    }
  }

  async function onRevoke() {
    if (!removing || !removeReason.trim()) return
    try {
      await revoke.mutateAsync({ id: removing.id, reason: removeReason.trim() })
      toast.success('Concession removed.')
      setRemoving(null)
      setRemoveReason('')
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not remove this concession.')
    }
  }

  const concessions = concessionsQuery.data ?? []

  return (
    <Card>
      <CardHeader
        title="Concessions"
        icon={<BadgePercent className="size-[18px]" aria-hidden="true" />}
        description="Discounts for one student, applied when their fee bills are made."
      />
      <CardBody className="space-y-4">
        {student === null ? (
          <div className="relative">
            <Input
              label="Find a student"
              placeholder="Name or admission number"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              autoComplete="off"
            />
            <Search className="pointer-events-none absolute right-3 top-9 size-4 text-ink-400" aria-hidden="true" />
            {studentsQuery.data && debounced.length >= 2 && (
              <ul className="mt-2 divide-y divide-ink-100 rounded-lg border border-ink-200" aria-label="Matching students">
                {studentsQuery.data.content.length === 0 && (
                  <li className="px-4 py-3 text-sm text-ink-500">No student matches “{debounced}”.</li>
                )}
                {studentsQuery.data.content.map((s) => (
                  <li key={s.id}>
                    <button
                      type="button"
                      className="w-full px-4 py-2.5 text-left text-sm hover:bg-ink-50"
                      onClick={() => choose(s)}
                    >
                      <span className="font-medium text-ink-900">{s.fullName}</span>
                      <span className="ml-2 text-ink-500">{s.admissionNumber}</span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
            <AllDiscounts data={allQuery.data} onOpen={(row) => choose({
              id: row.concession.studentId, fullName: row.concession.studentName, admissionNumber: row.admissionNumber,
            } as StudentSummary)} />
          </div>
        ) : (
          <>
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-ink-50 px-4 py-3">
              <p className="text-sm">
                <span className="font-medium text-ink-900">{student.fullName}</span>
                <span className="ml-2 text-ink-500">{student.admissionNumber}</span>
              </p>
              <div className="flex gap-2">
                {canGrant && form === null && (
                  <Button
                    size="sm"
                    onClick={() => {
                      setFormError(null)
                      setForm({
                        feeHeadId: '', concessionType: 'PERCENTAGE', value: '', reason: '',
                        validFrom: today(), validTo: '', exemptLateFee: false,
                      })
                    }}
                    leftIcon={<Plus className="size-4" aria-hidden="true" />}
                  >
                    Add concession
                  </Button>
                )}
                <Button size="sm" variant="ghost" onClick={() => setStudent(null)}
                  leftIcon={<X className="size-4" aria-hidden="true" />}>
                  Another student
                </Button>
              </div>
            </div>

            {form && (
              <div className="space-y-4 rounded-lg border border-ink-200 p-4">
                {formError && <Alert tone="danger">{formError}</Alert>}
                <div className="grid gap-4 sm:grid-cols-2">
                  <div>
                    <label htmlFor="concession-head" className="mb-1.5 block text-sm font-medium text-ink-700">Applies to</label>
                    <select id="concession-head" className={fieldStyles} value={form.feeHeadId}
                      onChange={(e) => setForm({ ...form, feeHeadId: e.target.value })}>
                      <option value="">{form.concessionType === 'FIXED' ? 'All fees (only 0, to excuse the late fee)' : 'All fees'}</option>
                      {headsQuery.data?.map((h) => (
                        <option key={h.id} value={h.id}>{h.name}</option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label htmlFor="concession-type" className="mb-1.5 block text-sm font-medium text-ink-700">Kind</label>
                    <select id="concession-type" className={fieldStyles} value={form.concessionType}
                      onChange={(e) => setForm({ ...form, concessionType: e.target.value as ConcessionType })}>
                      {(Object.keys(CONCESSION_LABELS) as ConcessionType[]).map((t) => (
                        <option key={t} value={t}>{CONCESSION_LABELS[t]}</option>
                      ))}
                    </select>
                  </div>
                  <Input
                    label={form.concessionType === 'PERCENTAGE' ? 'Percentage' : 'Amount'}
                    required
                    inputMode="decimal"
                    value={form.value}
                    onChange={(e) => setForm({ ...form, value: e.target.value })}
                  />
                  <div>
                    <Input
                      label="Reason"
                      required
                      maxLength={255}
                      placeholder="e.g. Second child in the school"
                      value={form.reason}
                      onChange={(e) => setForm({ ...form, reason: e.target.value })}
                    />
                    <div className="mt-1.5 flex flex-wrap gap-1.5" aria-label="Ready reasons">
                      {READY_REASONS.map((r) => (
                        <button key={r} type="button" onClick={() => setForm({ ...form, reason: r })}
                          className="rounded-full border border-ink-200 px-2.5 py-0.5 text-xs text-ink-700 hover:bg-ink-50">
                          {r}
                        </button>
                      ))}
                    </div>
                  </div>
                  <Input label="From" type="date" required value={form.validFrom}
                    onChange={(e) => setForm({ ...form, validFrom: e.target.value })} />
                  <Input label="Until" type="date" hint="Leave blank to keep it until removed" value={form.validTo}
                    onChange={(e) => setForm({ ...form, validTo: e.target.value })} />
                </div>
                <label className="flex items-start gap-2.5 text-sm text-ink-700">
                  <input
                    type="checkbox"
                    className="mt-0.5 size-4 rounded border-ink-300 text-brand-600"
                    checked={form.exemptLateFee}
                    onChange={(e) => setForm({ ...form, exemptLateFee: e.target.checked })}
                  />
                  <span>
                    Also exempt from late fee
                    <span className="block text-xs text-ink-500">
                      While this concession is active, no late fee is charged to this student. Enter 0 above for an
                      exemption with no discount.
                    </span>
                    <span className="block text-xs text-ink-500">
                      On class fees entered as yearly amounts, a fixed amount comes off the year (per year) before the
                      year is split by the family&apos;s plan. On other class fees it comes off every bill, as before.
                    </span>
                  </span>
                </label>
                <div className="flex gap-2">
                  <Button isLoading={grant.isPending} onClick={() => void onGrant()} saved={button.saved}>Save concession</Button>
                  <Button variant="secondary" onClick={() => setForm(null)}>Cancel</Button>
                </div>
              </div>
            )}

            {concessionsQuery.isPending && <TableSkeleton rows={2} columns={2} />}
            {concessionsQuery.isError && (
              <ErrorState message="Concessions could not be loaded." onRetry={() => void concessionsQuery.refetch()} />
            )}
            {concessionsQuery.isSuccess && concessions.length === 0 && (
              <EmptyState title="No concessions" description={`${student.fullName} pays the full class fees.`} />
            )}
            {concessions.length > 0 && (
              <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200">
                {concessions.map((c) => (
                  <li key={c.id} className="flex flex-wrap items-start gap-3 px-4 py-3">
                    <div className="min-w-0 flex-1">
                      <p className="flex flex-wrap items-center gap-2 text-sm font-medium text-ink-900">
                        {describe(c)}
                        {c.exemptLateFee && <Badge tone="info">No late fee</Badge>}
                      </p>
                      <p className="mt-0.5 text-xs text-ink-500">
                        {c.reason} · from {showDate(c.validFrom)}{c.validTo ? ` until ${showDate(c.validTo)}` : ''}
                      </p>
                    </div>
                    {canGrant && removing?.id !== c.id && (
                      <Button size="sm" variant="dangerGhost" onClick={() => { setRemoving(c); setRemoveReason('') }}>Remove</Button>
                    )}
                    {removing?.id === c.id && (
                      <div className="w-full space-y-2 rounded-lg bg-danger-50 p-3">
                        <p className="text-sm text-ink-800">
                          Remove {describe(c)}? Fee bills made from now on charge the full amount; earlier bills stay as they are.
                        </p>
                        <Input label="Why is it removed?" required value={removeReason} maxLength={255}
                          placeholder="e.g. Sibling left the school" onChange={(e) => setRemoveReason(e.target.value)} />
                        <div className="flex gap-2">
                          <Button size="sm" variant="danger" onClick={() => void onRevoke()} isLoading={revoke.isPending}
                            disabled={!removeReason.trim()}>Remove discount</Button>
                          <Button size="sm" variant="secondary" onClick={() => setRemoving(null)}>Keep it</Button>
                        </div>
                      </div>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </>
        )}
      </CardBody>
    </Card>
  )
}

/**
 * Every discount this school year (owner, 2026-12-07): who, how much, why, and what bills have taken off so far.
 * Old discounts of a fixed amount on all fees are marked: they come off each fee line of every bill.
 */
function AllDiscounts({ data, onOpen }: {
  data: import('@/api/types').ConcessionList | undefined
  onOpen: (row: import('@/api/types').ConcessionList['rows'][number]) => void
}) {
  if (!data) return null
  return (
    <section aria-label="All discounts this year" className="mt-5 space-y-3">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 className="text-sm font-semibold text-ink-900">All discounts this year ({data.rows.length})</h3>
        <p className="text-sm text-ink-600">Taken off fee bills so far: <span className="font-semibold text-ink-900">{formatMoney(data.totalGiven)}</span></p>
      </div>
      {data.needCheck > 0 && (
        <Alert tone="warning" title={`${data.needCheck} ${data.needCheck === 1 ? 'discount needs' : 'discounts need'} a look`}>
          A fixed amount on all fees comes off every fee line of every bill, not once. Open each one marked below and,
          if that is not what was meant, remove it and add it again on one fee.
        </Alert>
      )}
      {data.rows.length === 0 ? (
        <p className="text-sm text-ink-500">No discounts this year. Find a student above to add one.</p>
      ) : (
        <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200">
          {data.rows.map((row) => (
            <li key={row.concession.id}>
              <button type="button" onClick={() => onOpen(row)} className="flex w-full flex-wrap items-start gap-3 px-4 py-2.5 text-left hover:bg-ink-50">
                <span className="min-w-0 flex-1">
                  <span className="block text-sm font-medium text-ink-900">
                    {row.concession.studentName} <span className="font-normal text-ink-500">{row.admissionNumber}</span>
                  </span>
                  <span className="block text-xs text-ink-600">{describe(row.concession)} · {row.concession.reason}</span>
                </span>
                {row.needsCheck && (
                  <Badge tone="warning"><TriangleAlert className="mr-1 inline size-3" aria-hidden="true" />Check</Badge>
                )}
              </button>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
