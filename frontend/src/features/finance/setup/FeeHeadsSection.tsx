import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Archive, Pencil, Plus, Tags } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { createFeeHead, deleteFeeHead, fetchFeeHeads, fetchOptionalCounts, updateFeeHead } from '@/api/endpoints/finance'
import type { FeeHeadResponse, FeeHeadType } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { useSaved } from '@/lib/useSaved'
import { formatMoney } from '../money'
import { HEAD_TYPE_LABELS, isAmount } from './labels'
import { OptionalFeeDialog } from './OptionalFeeDialog'

interface HeadForm {
  name: string
  code: string
  headType: FeeHeadType
  defaultAmount: string
  refundable: boolean
  displayOrder: string
}

const EMPTY: HeadForm = {
  name: '', code: '', headType: 'RECURRING', defaultAmount: '', refundable: false, displayOrder: '0',
}

/**
 * Ready fee heads (owner, 2026-12-07): the charges most schools make, one tap each. Only the ones the school has
 * not got yet (by code) are offered. The amount and how often are set per class, under Class fees.
 */
const READY: { name: string; code: string; headType: FeeHeadType }[] = [
  { name: 'Tuition fee', code: 'TUITION', headType: 'RECURRING' },
  { name: 'Admission fee', code: 'ADMISSION', headType: 'ONE_TIME' },
  { name: 'Service charge', code: 'SERVICE', headType: 'RECURRING' },
  { name: 'Exam fee', code: 'EXAM', headType: 'RECURRING' },
  { name: 'Transport fee', code: 'TRANSPORT', headType: 'OPTIONAL' },
]

/** The kinds of charge the school makes: tuition, admission, exam fee and so on. */
export function FeeHeadsSection() {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('fee:manage')
  const confirm = useConfirm()
  const toast = useToast()

  const [editing, setEditing] = useState<FeeHeadResponse | 'new' | null>(null)
  const [form, setForm] = useState<HeadForm>(EMPTY)
  const [formError, setFormError] = useState<string | null>(null)

  const headsQuery = useQuery({ queryKey: ['fees', 'heads'], queryFn: fetchFeeHeads })
  // Optional fees: who takes them (owner, 2026-12-07).
  const countsQuery = useQuery({ queryKey: ['fees', 'optional', 'counts'], queryFn: fetchOptionalCounts })
  const [takersOf, setTakersOf] = useState<FeeHeadResponse | null>(null)
  const takersButton = (head: FeeHeadResponse) => head.headType === 'OPTIONAL' && (
    <Button size="sm" variant="secondary" className="ml-2" onClick={() => setTakersOf(head)}
      aria-label={`Who takes ${head.name}`}>
      {countsQuery.data?.[head.id] ?? 0} students
    </Button>
  )
  const invalidate = () => void queryClient.invalidateQueries({ queryKey: ['fees'] })

  const button = useSaved()
  const save = useMutation({
    mutationFn: (values: HeadForm) => {
      const payload = {
        name: values.name.trim(),
        code: values.code.trim(),
        headType: values.headType,
        defaultAmount: values.defaultAmount.trim() || undefined,
        refundable: values.refundable,
        displayOrder: Number(values.displayOrder) || 0,
      }
      return editing && editing !== 'new' ? updateFeeHead(editing.id, payload) : createFeeHead(payload)
    },
    onSuccess: invalidate,
  })
  const archive = useMutation({ mutationFn: deleteFeeHead, onSuccess: invalidate })
  const addReady = useMutation({
    mutationFn: (head: (typeof READY)[number]) =>
      createFeeHead({ name: head.name, code: head.code, headType: head.headType, refundable: false, displayOrder: 0 }),
    onSuccess: (_saved, head) => {
      toast.success(`${head.name} added.`)
      invalidate()
    },
    onError: (err) => toast.error(err instanceof ApiError ? err.message : 'Could not add this fee head.'),
  })

  function open(head: FeeHeadResponse | 'new') {
    setFormError(null)
    setForm(
      head === 'new'
        ? EMPTY
        : {
            name: head.name,
            code: head.code,
            headType: head.headType,
            defaultAmount: head.defaultAmount ?? '',
            refundable: head.refundable,
            displayOrder: String(head.displayOrder),
          },
    )
    setEditing(head)
  }

  async function onSave() {
    if (!form.name.trim() || !form.code.trim()) {
      setFormError('Enter a name and a short code.')
      return
    }
    if (form.defaultAmount.trim() && !isAmount(form.defaultAmount)) {
      setFormError('Enter the default amount as a number, with at most two decimals.')
      return
    }
    setFormError(null)
    try {
      await save.mutateAsync(form)
      toast.success(`${form.name.trim()} saved.`)
      button.markSavedThen(() => setEditing(null))
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Could not save this fee head.')
    }
  }

  async function onArchive(head: FeeHeadResponse) {
    const ok = await confirm({
      title: `Archive ${head.name}?`,
      description: 'It stops appearing in new fee structures. Fee bills that already charged it keep showing it.',
      confirmLabel: 'Archive',
      tone: 'danger',
    })
    if (!ok) return
    try {
      await archive.mutateAsync(head.id)
      toast.success(`${head.name} archived.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not archive this fee head.')
    }
  }

  const heads = headsQuery.data ?? []
  const have = new Set(heads.map((h) => h.code.toUpperCase()))
  const ready = READY.filter((r) => !have.has(r.code))

  return (
    <Card>
      <CardHeader
        title="Fee heads"
        icon={<Tags className="size-[18px]" aria-hidden="true" />}
        description="Each kind of charge, like tuition or admission. Class fees are built from these."
        action={
          canManage ? (
            <Button size="sm" onClick={() => open('new')} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
              Add fee head
            </Button>
          ) : null
        }
      />
      <CardBody className="p-0">
        {canManage && headsQuery.isSuccess && ready.length > 0 && (
          <div className="flex flex-wrap items-center gap-2 border-b border-ink-100 px-5 py-3">
            <span className="text-sm text-ink-600">Add in one tap:</span>
            {ready.map((r) => (
              <Button key={r.code} size="sm" variant="secondary" onClick={() => addReady.mutate(r)}
                disabled={addReady.isPending} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
                {r.name}
              </Button>
            ))}
          </div>
        )}
        {headsQuery.isPending && <TableSkeleton rows={4} columns={4} />}
        {headsQuery.isError && (
          <ErrorState message="Fee heads could not be loaded." onRetry={() => void headsQuery.refetch()} />
        )}
        {headsQuery.isSuccess && heads.length === 0 && (
          <EmptyState
            title="No fee heads yet"
            description="Start with the charges every student pays, such as tuition and admission."
            icon={<Tags className="size-6" aria-hidden="true" />}
            action={canManage ? <Button onClick={() => open('new')}>Add fee head</Button> : undefined}
          />
        )}
        {headsQuery.isSuccess && heads.length > 0 && (
          <>
            <ul className="divide-y divide-ink-100 sm:hidden">
              {heads.map((head) => (
                <li key={head.id} className="flex items-start gap-3 px-5 py-3.5">
                  <div className="min-w-0 flex-1">
                    <p className="font-medium text-ink-900">{head.name}</p>
                    <p className="mt-0.5 text-sm text-ink-500">
                      {head.code} · {HEAD_TYPE_LABELS[head.headType].label}
                      {head.defaultAmount && ` · ${formatMoney(head.defaultAmount)}`}
                    </p>
                    {takersButton(head)}
                  </div>
                  {canManage && <HeadActions head={head} onEdit={open} onArchive={onArchive} />}
                </li>
              ))}
            </ul>
            <div className="hidden sm:block">
              <Table>
                <THead>
                  <Th>Name</Th>
                  <Th>Code</Th>
                  <Th>Type</Th>
                  <Th align="right">Default amount</Th>
                  {canManage && <Th align="right"><span className="sr-only">Actions</span></Th>}
                </THead>
                <TBody>
                  {heads.map((head) => (
                    <Tr key={head.id}>
                      <Td className="font-medium text-ink-900">
                        {head.name}
                        {head.refundable && <Badge tone="info" className="ml-2">refundable</Badge>}
                      </Td>
                      <Td className="font-mono text-xs">{head.code}</Td>
                      <Td>{HEAD_TYPE_LABELS[head.headType].label}{takersButton(head)}</Td>
                      <Td align="right" className="tabular">
                        {head.defaultAmount ? formatMoney(head.defaultAmount) : '—'}
                      </Td>
                      {canManage && (
                        <Td align="right">
                          <HeadActions head={head} onEdit={open} onArchive={onArchive} />
                        </Td>
                      )}
                    </Tr>
                  ))}
                </TBody>
              </Table>
            </div>
          </>
        )}
      </CardBody>

      {takersOf && <OptionalFeeDialog head={takersOf} canManage={canManage} onClose={() => setTakersOf(null)} />}

      <Modal
        open={editing !== null}
        onClose={() => setEditing(null)}
        title={editing === 'new' ? 'Add a fee head' : 'Edit fee head'}
        footer={
          <>
            <Button variant="secondary" onClick={() => setEditing(null)}>Cancel</Button>
            <Button isLoading={save.isPending} onClick={() => void onSave()} saved={button.saved}>Save</Button>
          </>
        }
      >
        <div className="space-y-4">
          {formError && <Alert tone="danger">{formError}</Alert>}
          <Input
            label="Name"
            required
            maxLength={100}
            placeholder="e.g. Tuition fee"
            value={form.name}
            onChange={(e) => setForm({ ...form, name: e.target.value })}
          />
          <div className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Code"
              required
              maxLength={20}
              hint="Short, shown on fee bills. Letters and digits."
              value={form.code}
              onChange={(e) => setForm({ ...form, code: e.target.value.toUpperCase() })}
            />
            <Input
              label="Default amount"
              inputMode="decimal"
              hint="Optional. Pre-fills class fees."
              value={form.defaultAmount}
              onChange={(e) => setForm({ ...form, defaultAmount: e.target.value })}
            />
          </div>
          <div>
            <label htmlFor="head-type" className="mb-1.5 block text-sm font-medium text-ink-700">
              Type <span className="text-danger-600">*</span>
            </label>
            <select
              id="head-type"
              className={fieldStyles}
              value={form.headType}
              onChange={(e) => setForm({ ...form, headType: e.target.value as FeeHeadType })}
            >
              {(Object.keys(HEAD_TYPE_LABELS) as FeeHeadType[]).map((type) => (
                <option key={type} value={type}>{HEAD_TYPE_LABELS[type].label}</option>
              ))}
            </select>
            <p className="mt-1.5 text-xs text-ink-500">{HEAD_TYPE_LABELS[form.headType].hint}</p>
          </div>
          <label className="flex items-center gap-2.5 text-sm text-ink-700">
            <input
              type="checkbox"
              className="size-4 rounded border-ink-300 text-brand-600"
              checked={form.refundable}
              onChange={(e) => setForm({ ...form, refundable: e.target.checked })}
            />
            Refundable (for example a security deposit)
          </label>
        </div>
      </Modal>
    </Card>
  )
}

function HeadActions({
  head,
  onEdit,
  onArchive,
}: {
  head: FeeHeadResponse
  onEdit: (head: FeeHeadResponse) => void
  onArchive: (head: FeeHeadResponse) => Promise<void>
}) {
  return (
    <div className="flex justify-end gap-1">
      <Button size="sm" variant="ghost" aria-label={`Edit ${head.name}`} onClick={() => onEdit(head)}
        leftIcon={<Pencil className="size-4" aria-hidden="true" />}>
        Edit
      </Button>
      <Button size="sm" variant="dangerGhost" aria-label={`Archive ${head.name}`} onClick={() => void onArchive(head)}
        leftIcon={<Archive className="size-4" aria-hidden="true" />}>
        Archive
      </Button>
    </div>
  )
}
