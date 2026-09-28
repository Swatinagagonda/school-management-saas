import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { BadgePercent, Plus, Search, X } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchConcessions, fetchFeeHeads, grantConcession, revokeConcession } from '@/api/endpoints/finance'
import { fetchStudents } from '@/api/endpoints/students'
import type { ConcessionResponse, ConcessionType, StudentSummary } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Input } from '@/components/ui/Input'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { formatMoney } from '../money'
import { CONCESSION_LABELS, isAmount } from './labels'
import { localToday } from '@/lib/dates'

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
}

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
  const confirm = useConfirm()
  const toast = useToast()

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
      }),
    onSuccess: invalidate,
  })
  const revoke = useMutation({ mutationFn: revokeConcession, onSuccess: invalidate })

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
    if (!form.reason.trim()) {
      setFormError('Give a reason. It is shown to anyone who later asks why this family pays less.')
      return
    }
    setFormError(null)
    try {
      await grant.mutateAsync(form)
      toast.success(`Concession added for ${student!.fullName}.`)
      setForm(null)
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not add this concession.')
    }
  }

  async function onRevoke(concession: ConcessionResponse) {
    const ok = await confirm({
      title: 'Remove this concession?',
      description: `${describe(concession)}. Invoices generated from now on charge the full amount; earlier invoices are not changed.`,
      confirmLabel: 'Remove',
      tone: 'danger',
    })
    if (!ok) return
    try {
      await revoke.mutateAsync(concession.id)
      toast.success('Concession removed.')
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
        description="Discounts for one student, applied when their invoices are generated."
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
                        validFrom: today(), validTo: '',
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
                      <option value="">All fees</option>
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
                  <Input
                    label="Reason"
                    required
                    maxLength={255}
                    placeholder="e.g. Second child in the school"
                    value={form.reason}
                    onChange={(e) => setForm({ ...form, reason: e.target.value })}
                  />
                  <Input label="From" type="date" required value={form.validFrom}
                    onChange={(e) => setForm({ ...form, validFrom: e.target.value })} />
                  <Input label="Until" type="date" hint="Leave blank to keep it until removed" value={form.validTo}
                    onChange={(e) => setForm({ ...form, validTo: e.target.value })} />
                </div>
                <div className="flex gap-2">
                  <Button isLoading={grant.isPending} onClick={() => void onGrant()}>Save concession</Button>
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
                      <p className="text-sm font-medium text-ink-900">{describe(c)}</p>
                      <p className="mt-0.5 text-xs text-ink-500">
                        {c.reason} · from {c.validFrom}{c.validTo ? ` until ${c.validTo}` : ''}
                      </p>
                    </div>
                    {canGrant && (
                      <Button size="sm" variant="ghost" onClick={() => void onRevoke(c)}>Remove</Button>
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
