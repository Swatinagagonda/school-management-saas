import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  changeIdCardStyle,
  fetchIdCardDesign,
  fetchIdCardStyles,
  previewIdCardStyle,
  type IdCardField,
  type IdCardStyle,
  type IdCardStyleOptions,
} from '@/api/endpoints/idCardDesign'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'

type Tab = 'COLOURS' | 'DETAILS' | 'PHOTO' | 'BACK'
const TABS: { id: Tab; label: string }[] = [
  { id: 'COLOURS', label: 'Colours' },
  { id: 'DETAILS', label: 'Details' },
  { id: 'PHOTO', label: 'Photo and logo' },
  { id: 'BACK', label: 'Back side' },
]

const FIELD_LABELS: Record<IdCardField, string> = {
  CLASS_SECTION: 'Class and section',
  ROLL_NUMBER: 'Roll number',
  BLOOD_GROUP: 'Blood group',
  VALID_TILL: 'Valid till',
  EMPLOYEE_ID: 'Employee ID',
  DEPARTMENT: 'Department',
  JOINING_DATE: 'Joining date',
}

function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback
}

/**
 * ID cards › Design › a saved style (owner, 2026-12-03, step 3): one page with four tabs of options -- Colours,
 * Details, Photo and logo, Back side -- and a live preview of the front and back on a sample card. Options only: no
 * free positions. Nothing is saved until Save. Student cards never get a QR code or barcode. Steps 4 to 7 add the
 * rest of each tab's choices.
 */
export function IdCardStyleEditorPage() {
  const { id = '' } = useParams()
  const styles = useQuery({ queryKey: ['settings', 'id-card-styles'], queryFn: fetchIdCardStyles })
  const style = styles.data?.find((s) => s.id === id)
  return (
    <PageContainer>
      <PageHeader title={style ? `Edit "${style.name}"` : 'Edit card style'}
        description="Choose from the options; the preview shows a sample card as it will print." />
      {styles.isPending ? <Skeleton className="h-96 w-full" />
        : styles.isError ? <ErrorState message={errorText(styles.error, 'The card styles could not be loaded.')} onRetry={() => void styles.refetch()} />
          : !style ? <ErrorState message="This card style is not there any more." />
            : <Editor key={style.id} style={style} />}
    </PageContainer>
  )
}

function Editor({ style }: { style: IdCardStyle }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const design = useQuery({ queryKey: ['settings', 'id-card-design'], queryFn: fetchIdCardDesign })
  const [tab, setTab] = useState<Tab>('COLOURS')
  const [name, setName] = useState(style.name)
  const [options, setOptions] = useState<IdCardStyleOptions>(style.options)
  const [error, setError] = useState<string | null>(null)
  const changed = name !== style.name || JSON.stringify(options) !== JSON.stringify(style.options)
  const set = (patch: Partial<IdCardStyleOptions>) => setOptions((o) => ({ ...o, ...patch }))

  const debounced = useDebounced(options, 350)
  const front = useQuery({
    queryKey: ['settings', 'id-card-styles', 'preview', style.kind, debounced, 'FRONT'],
    queryFn: () => previewIdCardStyle(style.kind, debounced, 'FRONT'),
    placeholderData: keepPreviousData,
    retry: false,
  })
  const back = useQuery({
    queryKey: ['settings', 'id-card-styles', 'preview', style.kind, debounced, 'BACK'],
    queryFn: () => previewIdCardStyle(style.kind, debounced, 'BACK'),
    enabled: Boolean(debounced.back),
    placeholderData: keepPreviousData,
    retry: false,
  })

  const save = useMutation({
    mutationFn: () => changeIdCardStyle(style.id, name, options),
    onSuccess: (saved) => {
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
      toast.success(`"${saved.name}" is saved.`)
      navigate('/id-cards/design')
    },
    onError: (err) => setError(errorText(err, 'The style could not be saved.')),
  })

  async function onCancel() {
    if (changed && !(await confirm({
      title: 'Leave without saving?',
      description: 'Your changes to this style are not saved yet.',
      confirmLabel: 'Leave without saving',
    }))) return
    navigate('/id-cards/design')
  }

  const hasPicture = Boolean(style.kind === 'STAFF' ? design.data?.staffPictureUrl : design.data?.studentPictureUrl)
  const allowed = (style.kind === 'STAFF' ? design.data?.choices.staffFields : design.data?.choices.fields) ?? []
  const shown = (options.details ?? []).filter((f) => allowed.includes(f))
  const hidden = allowed.filter((f) => !shown.includes(f))
  const move = (field: IdCardField, by: number) => {
    const list = [...shown]
    const at = list.indexOf(field)
    const to = at + by
    if (to < 0 || to >= list.length) return
    ;[list[at], list[to]] = [list[to]!, list[at]!]
    set({ details: list })
  }

  return (
    <div className="space-y-4">
      {error && <Alert tone="danger">{error}</Alert>}
      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_24rem]">
        <Card>
          <CardBody className="space-y-5">
            <div className="max-w-sm">
              <label className="block">
                <span className="mb-1.5 block text-sm font-medium text-ink-800">Name</span>
                <input value={name} maxLength={60} onChange={(e) => setName(e.target.value)}
                  className="h-10 w-full rounded-lg border border-ink-200 px-3 text-sm" />
              </label>
              <p className="mt-1 text-xs text-ink-600">{style.kind === 'STAFF' ? 'Staff cards' : 'Student cards'}</p>
            </div>

            <div role="tablist" aria-label="Style options" className="flex flex-wrap gap-1 border-b border-ink-100">
              {TABS.map((t) => (
                <button key={t.id} type="button" role="tab" aria-selected={tab === t.id} onClick={() => setTab(t.id)}
                  className={cn('-mb-px border-b-2 px-3 py-2 text-sm font-medium',
                    tab === t.id ? 'border-brand-600 text-brand-700' : 'border-transparent text-ink-600 hover:text-ink-900')}>
                  {t.label}
                </button>
              ))}
            </div>

            <div role="tabpanel" aria-label={TABS.find((t) => t.id === tab)?.label} className="space-y-5">
              {tab === 'COLOURS' && (
                <>
                  <ColourField label="Main colour" note="The band, with white writing on it."
                    value={options.mainColour ?? '#0D2B54'} onChange={(v) => set({ mainColour: v })} />
                  <ColourField label="Second colour" note="The line under the band."
                    value={options.secondColour ?? '#F2B705'} onChange={(v) => set({ secondColour: v })} />
                  <ColourField label="Text colour" note="The name and details. It must be easy to read on the background."
                    value={options.textColour ?? '#111827'} onChange={(v) => set({ textColour: v })} />
                  <ColourField label="Background colour" note="The card behind the photo and details."
                    value={options.backgroundColour ?? '#FFFFFF'} onChange={(v) => set({ backgroundColour: v })} />
                  <Choice label="Background" value={options.background ?? 'PLAIN'}
                    options={[
                      { value: 'PLAIN', label: 'Plain' },
                      { value: 'GRADIENT', label: 'Gradient' },
                      ...(hasPicture || options.background === 'PICTURE' ? [{ value: 'PICTURE' as const, label: 'Own picture' }] : []),
                    ]}
                    onChange={(v) => set({ background: v })} />
                  <p className="-mt-3 text-xs text-ink-600">
                    {options.background === 'GRADIENT' ? 'Runs from the background colour at the top to the second colour at the bottom.'
                      : options.background === 'PICTURE' ? 'Your school\'s own card picture, uploaded on the Design page.'
                        : hasPicture ? 'One colour.' : 'One colour. To use your own picture, upload it on the Design page first.'}
                  </p>
                  <Choice label="Font" value={options.font ?? 'NOTO_SANS'}
                    options={[{ value: 'NOTO_SANS', label: 'Noto Sans' }, { value: 'NOTO_SERIF', label: 'Noto Serif' }]}
                    onChange={(v) => set({ font: v })} />
                  <p className="-mt-3 text-xs text-ink-600">Both write English, Kannada and Hindi names.</p>
                </>
              )}

              {tab === 'DETAILS' && (
                <>
                  <Choice label="Card shape" value={options.orientation ?? 'UPRIGHT'}
                    options={[{ value: 'UPRIGHT', label: 'Upright' }, { value: 'SIDEWAYS', label: 'Sideways' }]}
                    onChange={(v) => set({ orientation: v })} />
                  <fieldset>
                    <legend className="mb-2 text-sm font-medium text-ink-800">Details on the card, in order</legend>
                    <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200" aria-label="Details shown">
                      {shown.map((f, i) => (
                        <li key={f} className="flex items-center justify-between gap-2 px-3 py-2 text-sm">
                          <label className="flex items-center gap-2">
                            <input type="checkbox" checked onChange={() => set({ details: shown.filter((x) => x !== f) })} />
                            {FIELD_LABELS[f]}
                          </label>
                          <span className="flex gap-1">
                            <Button size="sm" variant="ghost" disabled={i === 0} onClick={() => move(f, -1)}
                              aria-label={`Move ${FIELD_LABELS[f]} up`}><ArrowUp className="size-4" aria-hidden="true" /></Button>
                            <Button size="sm" variant="ghost" disabled={i === shown.length - 1} onClick={() => move(f, 1)}
                              aria-label={`Move ${FIELD_LABELS[f]} down`}><ArrowDown className="size-4" aria-hidden="true" /></Button>
                          </span>
                        </li>
                      ))}
                      {hidden.map((f) => (
                        <li key={f} className="px-3 py-2 text-sm text-ink-600">
                          <label className="flex items-center gap-2">
                            <input type="checkbox" checked={false} onChange={() => set({ details: [...shown, f] })} />
                            {FIELD_LABELS[f]}
                          </label>
                        </li>
                      ))}
                    </ul>
                  </fieldset>
                </>
              )}

              {tab === 'PHOTO' && (
                <>
                  <Choice label="Photo shape" value={options.photoShape ?? 'ROUNDED'}
                    options={[{ value: 'ROUNDED', label: 'Rounded corners' }, { value: 'SQUARE', label: 'Square' }, { value: 'ROUND', label: 'Round' }]}
                    onChange={(v) => set({ photoShape: v })} />
                  <Choice label="Logo" value={options.logoPosition === 'LEFT' ? 'LEFT' : 'RIGHT'}
                    options={[{ value: 'LEFT', label: 'Left' }, { value: 'RIGHT', label: 'Right' }]}
                    onChange={(v) => set({ logoPosition: v })} />
                </>
              )}

              {tab === 'BACK' && (
                <label className="flex items-start gap-3 text-sm">
                  <input type="checkbox" className="mt-0.5 size-4" checked={Boolean(options.back)}
                    onChange={(e) => set({ back: e.target.checked })} />
                  <span>
                    <span className="font-medium text-ink-900">Print the back side</span>
                    <span className="block text-xs text-ink-600">
                      {style.kind === 'STAFF'
                        ? "The school's return address, a signature line, and the staff member's QR code."
                        : "The school's return address and a signature line."}
                    </span>
                  </span>
                </label>
              )}
            </div>

            <div className="flex justify-end gap-2 border-t border-ink-100 pt-4">
              <Button variant="secondary" onClick={() => void onCancel()}>Cancel</Button>
              <Button onClick={() => { setError(null); save.mutate() }} isLoading={save.isPending} disabled={!changed || !name.trim()}>
                Save
              </Button>
            </div>
          </CardBody>
        </Card>

        <Card className="h-fit">
          <CardHeader title="Preview" description="A sample card, never a real person." />
          <CardBody>
            <div data-fixed-colors className="flex flex-wrap items-start justify-center gap-3 rounded-lg border border-ink-200 bg-white p-3">
              <Picture query={front} side="Front" />
              {options.back && <Picture query={back} side="Back" />}
            </div>
          </CardBody>
        </Card>
      </div>
    </div>
  )
}

function Picture({ query, side }: { query: { data?: string; isError: boolean; error: unknown; isPending: boolean }; side: string }) {
  if (query.isError) return <p className="text-sm text-danger-700">{errorText(query.error, `The ${side.toLowerCase()} could not be drawn.`)}</p>
  if (!query.data) return <Skeleton className="h-64 w-40" />
  return <img src={query.data} alt={`${side} of the sample card`} className="max-h-80 w-auto" />
}

function Choice<T extends string>({ label, value, options, onChange }: {
  label: string
  value: T
  options: { value: T; label: string }[]
  onChange: (value: T) => void
}): ReactNode {
  return (
    <div>
      <span className="mb-1.5 block text-sm font-medium text-ink-800">{label}</span>
      <div role="radiogroup" aria-label={label} className="inline-flex flex-wrap rounded-lg border border-ink-200 bg-white p-1">
        {options.map((o) => (
          <button key={o.value} type="button" role="radio" aria-checked={value === o.value} onClick={() => onChange(o.value)}
            className={cn('rounded-md px-3 py-1.5 text-sm font-medium',
              value === o.value ? 'bg-brand-600 text-white' : 'text-ink-700 hover:bg-ink-50')}>
            {o.label}
          </button>
        ))}
      </div>
    </div>
  )
}

function ColourField({ label, note, value, onChange }: { label: string; note: string; value: string; onChange: (v: string) => void }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-sm font-medium text-ink-800">{label}</span>
      <span className="flex items-center gap-2">
        <input type="color" value={value} onChange={(e) => onChange(e.target.value.toUpperCase())} aria-label={label}
          className="h-10 w-14 cursor-pointer rounded border border-ink-200" />
        <span className="font-mono text-sm text-ink-700">{value.toUpperCase()}</span>
      </span>
      <span className="mt-1 block text-xs text-ink-600">{note}</span>
    </label>
  )
}
