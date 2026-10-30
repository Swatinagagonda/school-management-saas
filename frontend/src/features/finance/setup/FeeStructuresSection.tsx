import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Layers, Pencil, Plus, PowerOff, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchClasses } from '@/api/endpoints/academics'
import {
  createFeeStructure,
  deactivateFeeStructure,
  fetchFeeHeads,
  fetchFeeStructures,
  updateFeeStructure,
} from '@/api/endpoints/finance'
import { fetchCampuses } from '@/api/endpoints/schoolAdmin'
import type { FeeFrequency, FeeStructureResponse } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useSaved } from '@/lib/useSaved'
import { formatMoney } from '../money'
import { FREQUENCY_LABELS, isAmount } from './labels'

interface ItemRow {
  feeHeadId: string
  amount: string
  frequency: FeeFrequency
  dueDayOfMonth: string
}

interface StructureForm {
  name: string
  classId: string
  campusId: string
  items: ItemRow[]
}

const EMPTY_ROW: ItemRow = { feeHeadId: '', amount: '', frequency: 'MONTHLY', dueDayOfMonth: '10' }

/**
 * What each class pays this session.
 *
 * One structure per class (and optionally per campus). Generating invoices
 * reads these, so a class without one is simply not billed.
 */
export function FeeStructuresSection({ onNeedHeads }: { onNeedHeads: () => void }) {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('fee:manage')
  const confirm = useConfirm()
  const toast = useToast()

  const [editing, setEditing] = useState<FeeStructureResponse | 'new' | null>(null)
  const [form, setForm] = useState<StructureForm>({ name: '', classId: '', campusId: '', items: [] })
  const [formError, setFormError] = useState<string | null>(null)

  const structuresQuery = useQuery({ queryKey: ['fees', 'structures'], queryFn: fetchFeeStructures })
  const headsQuery = useQuery({ queryKey: ['fees', 'heads'], queryFn: fetchFeeHeads })
  const classesQuery = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses, enabled: canManage })
  const campusesQuery = useQuery({ queryKey: ['settings', 'campuses'], queryFn: fetchCampuses, enabled: canManage })

  const invalidate = () => void queryClient.invalidateQueries({ queryKey: ['fees'] })

  const button = useSaved()
  const save = useMutation({
    mutationFn: (values: StructureForm) => {
      const payload = {
        name: values.name.trim(),
        classId: values.classId,
        campusId: values.campusId || undefined,
        items: values.items.map((row) => ({
          feeHeadId: row.feeHeadId,
          amount: row.amount.trim(),
          frequency: row.frequency,
          dueDayOfMonth: Number(row.dueDayOfMonth),
        })),
      }
      return editing && editing !== 'new'
        ? updateFeeStructure(editing.id, payload)
        : createFeeStructure(payload)
    },
    onSuccess: invalidate,
  })
  const deactivate = useMutation({ mutationFn: deactivateFeeStructure, onSuccess: invalidate })

  const heads = headsQuery.data ?? []
  const structures = structuresQuery.data ?? []

  function open(structure: FeeStructureResponse | 'new') {
    setFormError(null)
    if (structure === 'new') {
      setForm({ name: '', classId: '', campusId: '', items: [{ ...EMPTY_ROW }] })
    } else {
      setForm({
        name: structure.name,
        classId: structure.classId,
        campusId: structure.campusId ?? '',
        items: structure.items.map((item) => ({
          feeHeadId: item.feeHeadId,
          amount: item.amount,
          frequency: item.frequency,
          dueDayOfMonth: String(item.dueDayOfMonth),
        })),
      })
    }
    setEditing(structure)
  }

  function setRow(index: number, patch: Partial<ItemRow>) {
    setForm((current) => ({
      ...current,
      items: current.items.map((row, i) => (i === index ? { ...row, ...patch } : row)),
    }))
  }

  function pickHead(index: number, feeHeadId: string) {
    const head = heads.find((h) => h.id === feeHeadId)
    const row = form.items[index]
    setRow(index, {
      feeHeadId,
      // Pre-fill from the head's default, but never overwrite a typed amount.
      amount: row?.amount || head?.defaultAmount || '',
      frequency: head?.headType === 'ONE_TIME' ? 'ONE_TIME' : (row?.frequency ?? 'MONTHLY'),
    })
  }

  function problem(values: StructureForm): string | null {
    if (!values.classId) return 'Choose the class these fees are for.'
    if (!values.name.trim()) return 'Give the structure a name, e.g. "Class 5 fees 2026-27".'
    if (values.items.length === 0) return 'Add at least one fee.'
    for (const row of values.items) {
      if (!row.feeHeadId) return 'Choose a fee head on every line.'
      if (!isAmount(row.amount)) return 'Enter every amount as a number, with at most two decimals.'
      const day = Number(row.dueDayOfMonth)
      if (!Number.isInteger(day) || day < 1 || day > 28) return 'The due day must be between 1 and 28.'
    }
    return null
  }

  async function onSave() {
    const message = problem(form)
    if (message) {
      setFormError(message)
      return
    }
    setFormError(null)
    try {
      await save.mutateAsync(form)
      toast.success(`${form.name.trim()} saved.`)
      button.markSavedThen(() => setEditing(null))
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not save these fees.')
    }
  }

  async function onDeactivate(structure: FeeStructureResponse) {
    const ok = await confirm({
      title: `Stop billing ${structure.className} with “${structure.name}”?`,
      description: 'New invoices will not use it. Invoices already generated are not changed.',
      confirmLabel: 'Stop using it',
      tone: 'danger',
    })
    if (!ok) return
    try {
      await deactivate.mutateAsync(structure.id)
      toast.success(`${structure.name} is no longer used for billing.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not change this structure.')
    }
  }

  const noHeads = headsQuery.isSuccess && heads.length === 0

  return (
    <Card>
      <CardHeader
        title="Class fees"
        icon={<Layers className="size-[18px]" aria-hidden="true" />}
        description="What each class pays in the current session. Invoices are generated from these."
        action={
          canManage && !noHeads ? (
            <Button size="sm" onClick={() => open('new')} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
              Set class fees
            </Button>
          ) : null
        }
      />
      <CardBody className={structures.length > 0 ? 'space-y-4' : 'p-0'}>
        {structuresQuery.isPending && <TableSkeleton rows={3} columns={3} />}
        {structuresQuery.isError && (
          <ErrorState message="Class fees could not be loaded." onRetry={() => void structuresQuery.refetch()} />
        )}

        {structuresQuery.isSuccess && structures.length === 0 && (
          <EmptyState
            title="No class fees yet"
            description={
              noHeads
                ? 'First add fee heads such as tuition and admission, then set what each class pays.'
                : 'Set what each class pays. Until then, generating invoices bills nobody.'
            }
            icon={<Layers className="size-6" aria-hidden="true" />}
            action={
              canManage ? (
                noHeads ? (
                  <Button onClick={onNeedHeads}>Add fee heads</Button>
                ) : (
                  <Button onClick={() => open('new')}>Set class fees</Button>
                )
              ) : undefined
            }
          />
        )}

        {structures.map((structure) => (
          <section key={structure.id} className="rounded-lg border border-ink-200">
            <header className="flex flex-wrap items-start gap-3 border-b border-ink-100 px-4 py-3">
              <div className="min-w-0 flex-1">
                <p className="flex flex-wrap items-center gap-2 font-medium text-ink-900">
                  {structure.className}
                  {structure.campusName && <Badge tone="neutral">{structure.campusName}</Badge>}
                  {!structure.active && <Badge tone="warning">not in use</Badge>}
                </p>
                <p className="mt-0.5 text-sm text-ink-500">
                  {structure.name} · {formatMoney(structure.monthlyTotal)} a month
                </p>
              </div>
              {canManage && structure.active && (
                <div className="flex gap-1">
                  <Button size="sm" variant="ghost" aria-label={`Edit ${structure.name}`} onClick={() => open(structure)}
                    leftIcon={<Pencil className="size-4" aria-hidden="true" />}>
                    Edit
                  </Button>
                  <Button size="sm" variant="dangerGhost" aria-label={`Stop using ${structure.name}`}
                    onClick={() => void onDeactivate(structure)}
                    leftIcon={<PowerOff className="size-4" aria-hidden="true" />}>
                    Stop using
                  </Button>
                </div>
              )}
            </header>
            <ul className="divide-y divide-ink-100">
              {structure.items.map((item) => (
                <li key={item.id} className="flex items-center justify-between gap-3 px-4 py-2.5 text-sm">
                  <span className="min-w-0">
                    <span className="text-ink-900">{item.feeHeadName}</span>
                    <span className="block text-xs text-ink-500">
                      {FREQUENCY_LABELS[item.frequency]} · due on day {item.dueDayOfMonth}
                    </span>
                  </span>
                  <span className="shrink-0 font-medium text-ink-900 tabular">{formatMoney(item.amount)}</span>
                </li>
              ))}
            </ul>
          </section>
        ))}
      </CardBody>

      <Modal
        open={editing !== null}
        onClose={() => setEditing(null)}
        size="md"
        title={editing === 'new' ? 'Set class fees' : 'Edit class fees'}
        description="Each fee head may appear once. Due days run 1–28 so every month has them."
        footer={
          <>
            <Button variant="secondary" onClick={() => setEditing(null)}>Cancel</Button>
            <Button isLoading={save.isPending} onClick={() => void onSave()} saved={button.saved}>Save</Button>
          </>
        }
      >
        <div className="space-y-4">
          {formError && <Alert tone="danger">{formError}</Alert>}

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="structure-class" className="mb-1.5 block text-sm font-medium text-ink-700">
                Class <span className="text-danger-600">*</span>
              </label>
              <select
                id="structure-class"
                className={fieldStyles}
                value={form.classId}
                // Class and campus are fixed once saved: invoices already
                // generated point at this structure.
                disabled={editing !== 'new'}
                onChange={(e) => setForm({ ...form, classId: e.target.value })}
              >
                <option value="">Choose a class</option>
                {classesQuery.data?.map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </select>
            </div>
            <div>
              <label htmlFor="structure-campus" className="mb-1.5 block text-sm font-medium text-ink-700">
                Campus
              </label>
              <select
                id="structure-campus"
                className={fieldStyles}
                value={form.campusId}
                disabled={editing !== 'new'}
                onChange={(e) => setForm({ ...form, campusId: e.target.value })}
              >
                <option value="">All campuses</option>
                {campusesQuery.data?.map((c) => (
                  <option key={c.id} value={c.id}>{c.name}</option>
                ))}
              </select>
            </div>
          </div>

          <Input
            label="Name"
            required
            maxLength={120}
            placeholder="e.g. Class 5 fees 2026-27"
            value={form.name}
            onChange={(e) => setForm({ ...form, name: e.target.value })}
          />

          <fieldset className="space-y-3">
            <legend className="text-sm font-medium text-ink-700">Fees</legend>
            {form.items.map((row, index) => (
              <div key={index} className="grid gap-2 rounded-md border border-ink-200 p-3 sm:grid-cols-[1.4fr_1fr_1fr_0.7fr_auto] sm:items-end">
                <div>
                  <label htmlFor={`item-head-${index}`} className="mb-1 block text-xs font-medium text-ink-600">Fee head</label>
                  <select
                    id={`item-head-${index}`}
                    className={fieldStyles}
                    value={row.feeHeadId}
                    onChange={(e) => pickHead(index, e.target.value)}
                  >
                    <option value="">Choose</option>
                    {heads.map((h) => (
                      <option key={h.id} value={h.id}>{h.name}</option>
                    ))}
                  </select>
                </div>
                <Input
                  label="Amount"
                  inputMode="decimal"
                  value={row.amount}
                  onChange={(e) => setRow(index, { amount: e.target.value })}
                />
                <div>
                  <label htmlFor={`item-frequency-${index}`} className="mb-1 block text-xs font-medium text-ink-600">How often</label>
                  <select
                    id={`item-frequency-${index}`}
                    className={fieldStyles}
                    value={row.frequency}
                    onChange={(e) => setRow(index, { frequency: e.target.value as FeeFrequency })}
                  >
                    {(Object.keys(FREQUENCY_LABELS) as FeeFrequency[]).map((f) => (
                      <option key={f} value={f}>{FREQUENCY_LABELS[f]}</option>
                    ))}
                  </select>
                </div>
                <Input
                  label="Due day"
                  type="number"
                  min={1}
                  max={28}
                  value={row.dueDayOfMonth}
                  onChange={(e) => setRow(index, { dueDayOfMonth: e.target.value })}
                />
                <Button
                  type="button"
                  size="sm"
                  variant="dangerGhost"
                  aria-label={`Remove fee line ${index + 1}`}
                  disabled={form.items.length === 1}
                  onClick={() => setForm({ ...form, items: form.items.filter((_, i) => i !== index) })}
                  leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
                >
                  <span className="sm:sr-only">Remove</span>
                </Button>
              </div>
            ))}
            <Button
              type="button"
              size="sm"
              variant="secondary"
              onClick={() => setForm({ ...form, items: [...form.items, { ...EMPTY_ROW }] })}
              leftIcon={<Plus className="size-4" aria-hidden="true" />}
            >
              Add a fee
            </Button>
          </fieldset>
        </div>
      </Modal>
    </Card>
  )
}
