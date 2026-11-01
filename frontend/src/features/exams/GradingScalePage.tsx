import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Pencil, Plus, Scale, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import {
  applyGradingPreset,
  createGradeBand,
  deleteGradeBand,
  fetchGradeBands,
  fetchGradingPresets,
  updateGradeBand,
} from '@/api/endpoints/exams'
import type { GradeBandResponse, GradingPreset } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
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
import { useAuth } from '@/features/auth/AuthProvider'
import { useSaved } from '@/lib/useSaved'

/** "90.00" -> "90", "32.50" -> "32.5": boards publish whole numbers. */
function pct(value: string): string {
  return value.replace(/\.?0+$/, '')
}

interface BandForm {
  grade: string
  minPercentage: string
  maxPercentage: string
  gradePoint: string
  remarks: string
  passing: boolean
}

const EMPTY_FORM: BandForm = {
  grade: '', minPercentage: '', maxPercentage: '', gradePoint: '', remarks: '', passing: true,
}

/**
 * The school's grading scale (EXM-6).
 *
 * A school can start from a board's scale and then change any band, or build
 * its own. Results read the scale when they are shown, so a change here is
 * reflected on every result screen straight away.
 */
export function GradingScalePage() {
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManage = can('exam:manage')
  const confirm = useConfirm()
  const toast = useToast()

  const [editing, setEditing] = useState<GradeBandResponse | 'new' | null>(null)
  const [form, setForm] = useState<BandForm>(EMPTY_FORM)
  const [formError, setFormError] = useState<string | null>(null)

  const bandsQuery = useQuery({ queryKey: ['exams', 'grade-bands'], queryFn: fetchGradeBands })
  const presetsQuery = useQuery({
    queryKey: ['exams', 'grading-presets'],
    queryFn: fetchGradingPresets,
    enabled: canManage,
    staleTime: Infinity,
  })

  // Results show grades, so they refresh with the scale.
  const invalidate = () => void queryClient.invalidateQueries({ queryKey: ['exams'] })

  const applyPreset = useMutation({ mutationFn: applyGradingPreset, onSuccess: invalidate })
  const remove = useMutation({ mutationFn: deleteGradeBand, onSuccess: invalidate })
  const button = useSaved()
  const save = useMutation({
    mutationFn: (values: BandForm) => {
      const payload = {
        grade: values.grade.trim(),
        minPercentage: values.minPercentage,
        maxPercentage: values.maxPercentage,
        gradePoint: values.gradePoint || undefined,
        remarks: values.remarks.trim() || undefined,
        passing: values.passing,
      }
      return editing && editing !== 'new'
        ? updateGradeBand(editing.id, payload)
        : createGradeBand(payload)
    },
    onSuccess: invalidate,
  })

  const bands = bandsQuery.data ?? []

  function openForm(band: GradeBandResponse | 'new') {
    setFormError(null)
    setForm(
      band === 'new'
        ? EMPTY_FORM
        : {
            grade: band.grade,
            minPercentage: pct(band.minPercentage),
            maxPercentage: pct(band.maxPercentage),
            gradePoint: band.gradePoint ? pct(band.gradePoint) : '',
            remarks: band.remarks ?? '',
            passing: band.passing,
          },
    )
    setEditing(band)
  }

  async function onSave() {
    setFormError(null)
    try {
      await save.mutateAsync(form)
      button.markSaved()
      toast.success(`Grade ${form.grade.trim().toUpperCase()} saved.`)
      setEditing(null)
    } catch (err) {
      // Overlaps and duplicate codes come back as plain messages.
      setFormError(err instanceof ApiError ? err.message : 'Could not save this grade.')
    }
  }

  async function onApply(preset: GradingPreset) {
    const ok = await confirm({
      title: `Use the ${preset.name} scale?`,
      description:
        bands.length > 0
          ? `This replaces all ${bands.length} grades you have now. You can edit the new grades afterwards.`
          : 'You can edit any of the grades afterwards.',
      confirmLabel: 'Use this scale',
      tone: bands.length > 0 ? 'danger' : 'default',
    })
    if (!ok) return
    try {
      await applyPreset.mutateAsync(preset.code)
      toast.success(`${preset.name} scale applied.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not apply that scale.')
    }
  }

  async function onRemove(band: GradeBandResponse) {
    const ok = await confirm({
      title: `Remove grade ${band.grade}?`,
      description: `Percentages from ${pct(band.minPercentage)}% will fall to the next grade down.`,
      confirmLabel: 'Remove grade',
      tone: 'danger',
    })
    if (!ok) return
    try {
      await remove.mutateAsync(band.id)
      toast.success(`Grade ${band.grade} removed.`)
    } catch (err) {
      toast.error(err instanceof ApiError ? err.message : 'Could not remove this grade.')
    }
  }

  const lowestStart = bands.length > 0 ? bands[bands.length - 1]!.minPercentage : null

  return (
    <PageContainer>
      <PageHeader
        title="Grading scale"
        description="How percentages become grades on results and report cards."
        action={
          canManage && bands.length > 0 ? (
            <Button onClick={() => openForm('new')} leftIcon={<Plus className="size-4" aria-hidden="true" />}>
              Add grade
            </Button>
          ) : undefined
        }
      />

      {canManage && presetsQuery.data && (
        <Card className="mb-6">
          <CardHeader
            title="Start from a board's scale"
            description="Copies the board's grades into your scale. You can change any of them afterwards."
          />
          <CardBody className="grid gap-4 md:grid-cols-2">
            {presetsQuery.data.map((preset) => (
              <div key={preset.code} className="flex flex-col rounded-lg border border-ink-200 p-4">
                <p className="font-medium text-ink-900">{preset.name}</p>
                <p className="mt-1 text-sm text-ink-500">{preset.description}</p>
                <p className="mt-2 text-xs text-ink-500">
                  {preset.bands.map((b) => `${b.grade} ${pct(b.minPercentage)}+`).join(' · ')}
                </p>
                <div className="mt-3">
                  <Button
                    size="sm"
                    variant="secondary"
                    isLoading={applyPreset.isPending && applyPreset.variables === preset.code}
                    onClick={() => void onApply(preset)}
                  >
                    Use this scale
                  </Button>
                </div>
              </div>
            ))}
          </CardBody>
        </Card>
      )}

      <Card>
        <CardHeader
          title="Your grades"
          icon={<Scale className="size-[18px]" aria-hidden="true" />}
          description="A result gets the highest grade whose starting percentage it reaches, so 90.5% on a scale of 81–90 and 91–100 gets the 81 grade."
        />
        <CardBody className="p-0">
          {bandsQuery.isPending && <TableSkeleton rows={5} columns={5} />}

          {bandsQuery.isError && (
            <ErrorState
              message="The grading scale could not be loaded."
              onRetry={() => void bandsQuery.refetch()}
            />
          )}

          {bandsQuery.isSuccess && bands.length === 0 && (
            <EmptyState
              title="No grades yet"
              description={
                canManage
                  ? 'Results show percentages without grades until you set a scale. Start from a board scale above, or add your own grades.'
                  : 'Results show percentages without grades until the school sets a scale.'
              }
              icon={<Scale className="size-6" aria-hidden="true" />}
              action={canManage ? <Button onClick={() => openForm('new')}>Add grade</Button> : undefined}
            />
          )}

          {bandsQuery.isSuccess && bands.length > 0 && (
            <>
              {lowestStart !== null && Number(lowestStart) > 0 && (
                <div className="px-5 pt-4">
                  <Alert tone="warning">
                    Percentages below {pct(lowestStart)}% get no grade. Add a grade starting at 0 if every
                    result should have one.
                  </Alert>
                </div>
              )}

              {/* Phones and tablets: one row per grade. The table needs a laptop's width: below 1280px
                  it scrolled sideways and pushed Edit and Delete out of view (owner, 2026-11-01). */}
              <ul className="divide-y divide-ink-100 xl:hidden">
                {bands.map((band) => (
                  <li key={band.id} className="flex items-start gap-3 px-5 py-3.5">
                    <div className="min-w-0 flex-1">
                      <p className="flex items-center gap-2 font-medium text-ink-900">
                        {band.grade}
                        {!band.passing && <Badge tone="danger">not passed</Badge>}
                      </p>
                      <p className="mt-0.5 text-sm text-ink-500">
                        {pct(band.minPercentage)}–{pct(band.maxPercentage)}%
                        {band.gradePoint && ` · ${pct(band.gradePoint)} points`}
                        {band.remarks && ` · ${band.remarks}`}
                      </p>
                    </div>
                    {canManage && <RowActions band={band} onEdit={openForm} onRemove={onRemove} />}
                  </li>
                ))}
              </ul>

              <div className="hidden xl:block">
                <Table>
                  <THead>
                    <Th>Grade</Th>
                    <Th align="right">From %</Th>
                    <Th align="right">To %</Th>
                    <Th align="right">Grade point</Th>
                    <Th>Remark</Th>
                    <Th>Result</Th>
                    {canManage && <Th align="right"><span className="sr-only">Actions</span></Th>}
                  </THead>
                  <TBody>
                    {bands.map((band) => (
                      <Tr key={band.id}>
                        <Td className="font-medium text-ink-900">{band.grade}</Td>
                        <Td align="right" className="tabular">{pct(band.minPercentage)}</Td>
                        <Td align="right" className="tabular">{pct(band.maxPercentage)}</Td>
                        <Td align="right" className="tabular">{band.gradePoint ? pct(band.gradePoint) : '—'}</Td>
                        <Td>{band.remarks ?? '—'}</Td>
                        <Td>
                          {band.passing ? <Badge tone="success">Pass</Badge> : <Badge tone="danger">Not passed</Badge>}
                        </Td>
                        {canManage && (
                          <Td align="right">
                            <RowActions band={band} onEdit={openForm} onRemove={onRemove} />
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
      </Card>

      <Modal
        open={editing !== null}
        onClose={() => setEditing(null)}
        title={editing === 'new' ? 'Add a grade' : `Edit grade ${editing ? (editing as GradeBandResponse).grade : ''}`}
        description="Ranges may not overlap another grade."
        footer={
          <>
            <Button variant="secondary" onClick={() => setEditing(null)}>Cancel</Button>
            <Button isLoading={save.isPending} onClick={() => void onSave()} saved={button.saved}>Save grade</Button>
          </>
        }
      >
        <div className="space-y-4">
          {formError && <Alert tone="danger">{formError}</Alert>}
          <div className="grid gap-4 sm:grid-cols-2">
            <Input
              label="Grade"
              required
              maxLength={5}
              value={form.grade}
              onChange={(e) => setForm({ ...form, grade: e.target.value })}
            />
            <Input
              label="Grade point"
              type="number"
              min={0}
              step="0.1"
              hint="Optional"
              value={form.gradePoint}
              onChange={(e) => setForm({ ...form, gradePoint: e.target.value })}
            />
            <Input
              label="From %"
              required
              type="number"
              min={0}
              max={100}
              step="0.01"
              value={form.minPercentage}
              onChange={(e) => setForm({ ...form, minPercentage: e.target.value })}
            />
            <Input
              label="To %"
              required
              type="number"
              min={0}
              max={100}
              step="0.01"
              value={form.maxPercentage}
              onChange={(e) => setForm({ ...form, maxPercentage: e.target.value })}
            />
          </div>
          <Input
            label="Remark"
            maxLength={60}
            hint="Printed beside the grade, e.g. “Very good”."
            value={form.remarks}
            onChange={(e) => setForm({ ...form, remarks: e.target.value })}
          />
          <label className="flex items-center gap-2.5 text-sm text-ink-700">
            <input
              type="checkbox"
              className="size-4 rounded border-ink-300 text-brand-600"
              checked={form.passing}
              onChange={(e) => setForm({ ...form, passing: e.target.checked })}
            />
            This grade is a pass
          </label>
        </div>
      </Modal>
    </PageContainer>
  )
}

function RowActions({
  band,
  onEdit,
  onRemove,
}: {
  band: GradeBandResponse
  onEdit: (band: GradeBandResponse) => void
  onRemove: (band: GradeBandResponse) => Promise<void>
}) {
  return (
    <div className="flex justify-end gap-1">
      <Button
        size="sm"
        variant="ghost"
        aria-label={`Edit grade ${band.grade}`}
        onClick={() => onEdit(band)}
        leftIcon={<Pencil className="size-4" aria-hidden="true" />}
      >
        Edit
      </Button>
      <Button
        size="sm"
        variant="dangerGhost"
        aria-label={`Remove grade ${band.grade}`}
        onClick={() => void onRemove(band)}
        leftIcon={<Trash2 className="size-4" aria-hidden="true" />}
      >
        Remove
      </Button>
    </div>
  )
}
