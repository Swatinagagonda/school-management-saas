import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp, Check, ChevronDown, ImageUp, Trash2 } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { ApiError, fetchImageDataUrl } from '@/api/client'
import {
  changeIdCardStyle,
  fetchIdCardDesign,
  fetchIdCardStyles,
  previewIdCardStyle,
  removeIdCardSignature,
  saveAndUseIdCardStyle,
  fetchDesignerTemplates,
  fetchTemplateLayout,
  uploadIdCardSignature,
  MAX_CARD_DETAILS,
  PRIVATE_DETAILS,
  type IdCardDesignView,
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
import { CardDesigner } from './designer/CardDesigner'
import { designable } from './designer/designerModel'
import { startOf, useStyleDraft } from './useStyleDraft'
import { CARD_THEMES, themeOf, type CardTheme } from './cardThemes'

type Tab = 'COLOURS' | 'DETAILS' | 'PHOTO' | 'BACK'
/** The ready-made designs a style can be copied from (owner, 2026-12-11). */
const BASE_LABELS: Record<string, string> = {
  CLASSIC: 'Classic', MODERN_UPRIGHT: 'Modern upright', MODERN_SIDEWAYS: 'Modern sideways', OWN_PICTURE: 'My own picture',
}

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
  JOINING_DATE: 'Date of joining',
  DATE_OF_BIRTH: 'Date of birth',
  ADMISSION_NUMBER: 'Admission number',
  GENDER: 'Gender',
  STUDENT_PHONE: "Student's phone",
  FATHER_NAME: "Father's name",
  MOTHER_NAME: "Mother's name",
  PARENT_PHONE: 'Parent phone',
  EMERGENCY_CONTACT: 'Emergency contact',
  HOME_ADDRESS: 'Home address',
  ACADEMIC_YEAR: 'Academic year',
  STAFF_PHONE: 'Phone',
  EMAIL: 'Email',
  QUALIFICATION: 'Qualification',
  STAFF_TYPE: 'Teaching or non-teaching',
}

type BackPart = 'RETURN_ADDRESS' | 'PHONE' | 'SIGNATURE_LINE' | 'RULES'
const BACK_PARTS: BackPart[] = ['RETURN_ADDRESS', 'PHONE', 'RULES', 'SIGNATURE_LINE']
const BACK_LABELS: Record<BackPart, string> = {
  RETURN_ADDRESS: "Return address (the school's name and address)",
  PHONE: 'Phone number',
  RULES: 'Card rules',
  SIGNATURE_LINE: 'Signature line',
}

/** The signature line last, the rest as they are. */
function ordered(parts: BackPart[]): BackPart[] {
  return [...parts.filter((p) => p !== 'SIGNATURE_LINE'), ...parts.filter((p) => p === 'SIGNATURE_LINE')]
}

function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback
}

/**
 * ID cards › Design › a saved style (owner, 2026-12-03, step 3): one page of options in four sections -- Colours,
 * Details, Photo and logo, Back side (one page since 2026-12-06, Colours open at the start) -- and a live preview of
 * the front and back on a sample card, always in view. Options only: no free positions. Nothing is saved until Save.
 * Student cards never get a QR code or barcode.
 */
export function IdCardStyleEditorPage() {
  const { id = '' } = useParams()
  const styles = useQuery({ queryKey: ['settings', 'id-card-styles'], queryFn: fetchIdCardStyles })
  const style = styles.data?.find((s) => s.id === id)
  return (
    <PageContainer>
      <PageHeader title={style ? `Edit "${style.name}"` : 'Edit card style'}
        description={style?.options.layout || designable(style?.options.base)
          ? 'Change its colours and details, and move, resize or turn anything; the card shows exactly how it will print.'
          : 'Choose from the options; the preview shows a sample card as it will print.'} />
      {styles.isPending ? <Skeleton className="h-96 w-full" />
        : styles.isError ? <ErrorState message={errorText(styles.error, 'The card styles could not be loaded.')} onRetry={() => void styles.refetch()} />
          : !style ? <ErrorState message="This card style is not there any more." />
            // Drawn by hand (2026-12-11): the free designer, not the options. Made from a template (2026-12-12): the
            // same designer, with the template's colours and details beside the card.
            : style.options.layout || style.draft?.options.layout ? <CardDesigner key={style.id} style={style} />
              : designable(style.options.base) ? <TemplateStart key={style.id} style={style} />
                : <Editor key={style.id} style={style} />}
    </PageContainer>
  )
}

const TEMPLATE_ID = /^T\d\d$/

/** A template card not yet placed by hand: the template is laid out item by item, then opens in the designer. */
function TemplateStart({ style }: { style: IdCardStyle }) {
  const layout = useQuery({ queryKey: ['id-card-template-layout', style.id], queryFn: () => fetchTemplateLayout(style.kind, style.options), retry: false })
  if (layout.isPending) return <Skeleton className="h-96 w-full" />
  if (layout.isError) return <ErrorState message={errorText(layout.error, 'The template could not be opened.')} onRetry={() => void layout.refetch()} />
  return <CardDesigner style={{ ...style, options: { ...style.options, layout: layout.data } }} />
}

function Editor({ style }: { style: IdCardStyle }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const design = useQuery({ queryKey: ['settings', 'id-card-design'], queryFn: fetchIdCardDesign })
  // One page of sections (easy flow step 4, 2026-12-06): Colours open at the start, the rest a tap away.
  const [open, setOpen] = useState<Set<Tab>>(() => new Set<Tab>(['COLOURS']))
  const toggle = (id: Tab) => setOpen((now) => {
    const next = new Set(now)
    if (next.has(id)) next.delete(id)
    else next.add(id)
    return next
  })
  const [name, setName] = useState(() => startOf(style).name)
  const [options, setOptions] = useState<IdCardStyleOptions>(() => startOf(style).options)
  const [error, setError] = useState<string | null>(null)
  const draft = useStyleDraft(style, { name, options }, (saved) => { setName(saved.name); setOptions(saved.options) }, setError)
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

  // "Use for printing" (easy flow step 6, 2026-12-06): save and make this style the default, in one server call.
  const whose = style.kind === 'STAFF' ? 'staff' : 'student'
  const use = useMutation({
    mutationFn: () => saveAndUseIdCardStyle(style.id, name, options),
    onSuccess: (view) => {
      queryClient.setQueryData(['settings', 'id-card-design'], view)
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
      void queryClient.invalidateQueries({ queryKey: ['id-cards', 'looks'] })
      toast.success(`"${name.trim()}" is saved and now prints on ${whose} cards.`)
      navigate('/id-cards/design')
    },
    onError: (err) => setError(errorText(err, 'Nothing was changed: the style could not be saved and used for printing.')),
  })

  async function onUse() {
    if (!(await confirm({
      title: `Use "${name.trim()}" for printing?`,
      description: `It is saved and prints on all ${whose} cards from now on, instead of the design used now.`,
      confirmLabel: 'Save and use',
    }))) return
    setError(null)
    use.mutate()
  }

  async function onCancel() {
    if (draft.unsaved && !(await confirm({
      title: 'Leave without saving?',
      description: 'Your changes to this style are not saved yet.',
      confirmLabel: 'Leave without saving',
    }))) return
    navigate('/id-cards/design')
  }

  // Three boxes for the own lines; empty boxes are kept while typing and dropped by the server on save.
  const lineAt = (i: number) => options.customLines?.[i] ?? ''
  const setLine = (i: number, value: string) => {
    const lines = [0, 1, 2].map((j) => (j === i ? value : lineAt(j)))
    while (lines.length && !lines[lines.length - 1]) lines.pop()
    set({ customLines: lines })
  }
  // The back's parts (step 7): none saved means all of them, as styles saved before printed. The signature line
  // always prints at the bottom, so it stays last in the list.
  const backShown = ordered(options.backDetails?.length ? options.backDetails : [...BACK_PARTS])
  const lastMovable = backShown.filter((p) => p !== 'SIGNATURE_LINE').length - 1
  const moveBack = (part: BackPart, by: number) => {
    const list: BackPart[] = backShown.filter((p) => p !== 'SIGNATURE_LINE')
    const at = list.indexOf(part)
    const to = at + by
    if (to < 0 || to >= list.length) return
    ;[list[at], list[to]] = [list[to]!, list[at]!]
    set({ backDetails: ordered([...list, ...backShown.filter((p) => p === 'SIGNATURE_LINE')]) })
  }
  const backLineAt = (i: number) => options.backLines?.[i] ?? ''
  const setBackLine = (i: number, value: string) => {
    const lines = [0, 1].map((j) => (j === i ? value : backLineAt(j)))
    while (lines.length && !lines[lines.length - 1]) lines.pop()
    set({ backLines: lines })
  }
  // Cards on the school's own picture are upright (the picture is a standing card), whatever was chosen before.
  const onPicture = options.background === 'PICTURE'
  const sideways = options.orientation === 'SIDEWAYS' && !onPicture
  // Copied from a ready-made design (owner, 2026-12-11, "ok a"): it keeps that design's layout, so only the options
  // that design has are shown; the rest would change nothing.
  const base = options.base ?? null
  const fixed = base !== null
  const classic = base === 'CLASSIC'
  // Made from one of the twenty templates (owner, 2026-12-12): the same options as a ready-made design, and a way
  // to move its items by hand.
  const template = base !== null && TEMPLATE_ID.test(base)
  const templates = useQuery({ queryKey: ['settings', 'id-card-templates'], queryFn: fetchDesignerTemplates, enabled: template })
  const baseName = template ? templates.data?.find((t) => t.id === base)?.name ?? 'a template' : BASE_LABELS[base ?? ''] ?? 'a ready-made design'
  // An upright card with more than four details has room for one own line (2026-12-06); the server says the same.
  const full = !sideways && (options.details ?? []).length > 4
  const hasBackPicture = Boolean(style.kind === 'STAFF' ? design.data?.staffBackPictureUrl : design.data?.studentBackPictureUrl)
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
      {draft.banner}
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

            {fixed && (
              <p className="rounded-lg border border-brand-100 bg-brand-50 px-3 py-2 text-sm text-ink-800" data-testid="base-note">
                Copied from {baseName}: it keeps that design&apos;s layout. These are the options {baseName} has.
              </p>
            )}
            <div className="divide-y divide-ink-100 rounded-lg border border-ink-200">
              <Section id="COLOURS" open={open} onToggle={toggle}>
                <>
                  <Themes chosen={themeOf(options)?.id ?? null}
                    onChoose={(t) => set({ mainColour: t.mainColour, secondColour: t.secondColour, textColour: t.textColour,
                      backgroundColour: t.backgroundColour })} />
                  <h4 className="pt-1 text-sm font-semibold text-ink-900">Custom colours</h4>
                  <ColourField label="Main colour" note="The band, with white writing on it."
                    value={options.mainColour ?? '#0D2B54'} onChange={(v) => set({ mainColour: v })} />
                  {template && (
                    <ColourField label="Second colour" note="The shapes and lines that go with the main colour."
                      value={options.secondColour ?? '#F2B705'} onChange={(v) => set({ secondColour: v })} />
                  )}
                  {!fixed && (<>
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
                      ...(hasPicture || options.background === 'PICTURE' ? [{ value: 'PICTURE' as const, label: 'My own picture' }] : []),
                    ]}
                    onChange={(v) => set({ background: v })} />
                  <p className="-mt-3 text-xs text-ink-600">
                    {options.background === 'GRADIENT' ? 'Runs from the background colour at the top to the second colour at the bottom.'
                      : options.background === 'PICTURE' ? (hasPicture ? 'Your school\'s own card picture, uploaded on the Design page.'
                        : 'Your own card picture was removed, so this prints without it. Upload it again on the Design page, or choose Plain.')
                        : hasPicture ? 'One colour.' : 'One colour. To use your own picture, upload it on the Design page first.'}
                  </p>
                  {options.background === 'PICTURE' && (
                    <label className="flex items-start gap-3 text-sm">
                      <input type="checkbox" className="mt-0.5 size-4" checked={Boolean(options.pictureHeader)}
                        onChange={(e) => set({ pictureHeader: e.target.checked })} />
                      <span>
                        <span className="font-medium text-ink-900">Print the school's name and logo at the top</span>
                        <span className="block text-xs text-ink-600">
                          In white, straight onto the top of your picture; your design stays as it is. Best when the top
                          of your picture is dark. Leave it off if your picture already shows the school's name.
                        </span>
                      </span>
                    </label>
                  )}
                  {options.background === 'PICTURE' && options.pictureHeader && (
                    <NameColour value={options.headerColour ?? '#FFFFFF'} main={options.mainColour ?? '#0D2B54'}
                      onChange={(v) => set({ headerColour: v })} />
                  )}
                  <Choice label="Font" value={options.font ?? 'NOTO_SANS'}
                    options={[{ value: 'NOTO_SANS', label: 'Noto Sans' }, { value: 'NOTO_SERIF', label: 'Noto Serif' }]}
                    onChange={(v) => set({ font: v })} />
                  <p className="-mt-3 text-xs text-ink-600">Both write English, Kannada and Hindi names.</p>
                  </>)}
                </>
              </Section>

              <Section id="DETAILS" open={open} onToggle={toggle}>
                <>
                  {!fixed && (<>
                  <Choice label="Card shape" value={onPicture ? 'UPRIGHT' : options.orientation ?? 'UPRIGHT'}
                    options={onPicture ? [{ value: 'UPRIGHT', label: 'Upright' }]
                      : [{ value: 'UPRIGHT', label: 'Upright' }, { value: 'SIDEWAYS', label: 'Sideways' }]}
                    onChange={(v) => set({ orientation: v })} />
                  {onPicture && (
                    <p className="-mt-3 text-xs text-ink-600">
                      Cards on your own picture are upright, like the picture. For a sideways card, choose a plain or
                      gradient background in Colours.
                    </p>
                  )}
                  </>)}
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
                            <input type="checkbox" checked={false} disabled={shown.length >= MAX_CARD_DETAILS}
                              onChange={() => set({ details: [...shown, f] })} />
                            {FIELD_LABELS[f]}
                          </label>
                        </li>
                      ))}
                    </ul>
                    {shown.length >= MAX_CARD_DETAILS && (
                      <p className="mt-1.5 text-xs text-ink-600">A card shows up to {MAX_CARD_DETAILS} details. Untick one to choose another.</p>
                    )}
                    {hidden.some((f) => PRIVATE_DETAILS.includes(f)) && (
                      <p className="mt-1 text-xs text-ink-600">Phone numbers, email and addresses start off: anyone who finds a lost card can read them.</p>
                    )}
                  </fieldset>
                  {!fixed && (<>
                  <fieldset>
                    <legend className="mb-1 text-sm font-medium text-ink-800">Your own lines</legend>
                    <p className="mb-2 text-xs text-ink-600">
                      Up to 3 short lines printed above the bottom of the card, such as a motto or an emergency number.
                      Leave a box empty to skip it.
                    </p>
                    <div className="max-w-md space-y-2">
                      {[0, 1, 2].map((i) => (
                        <input key={i} value={lineAt(i)} maxLength={60} aria-label={`Own line ${i + 1}`}
                          placeholder={i === 0 ? 'For example: Learn, lead, serve' : ''}
                          disabled={full && i > 0 && !lineAt(i)}
                          onChange={(e) => setLine(i, e.target.value)}
                          className="h-10 w-full rounded-lg border border-ink-200 px-3 text-sm disabled:bg-ink-50" />
                      ))}
                    </div>
                    {full && (
                      <p className={cn('mt-1.5 text-xs', (options.customLines ?? []).filter((l) => l.trim()).length > 1
                        ? 'text-danger-700' : 'text-ink-600')}>
                        This upright card is full: with {shown.length} details it has room for one line of your own.
                        Remove a line or a detail, or choose Sideways.
                      </p>
                    )}
                  </fieldset>
                  <Choice label="Corners" value={options.corners ?? 'ROUNDED'}
                    options={[{ value: 'ROUNDED', label: 'Rounded' }, { value: 'SQUARE', label: 'Square' }]}
                    onChange={(v) => set({ corners: v })} />
                  <Choice label="Border" value={options.border ?? 'NONE'}
                    options={[{ value: 'NONE', label: 'None' }, { value: 'THIN', label: 'Thin' }, { value: 'THICK', label: 'Thick' }]}
                    onChange={(v) => set({ border: v })} />
                  <p className="-mt-3 text-xs text-ink-600">The border is drawn in the main colour, on both sides of the card.</p>
                  </>)}
                </>
              </Section>

              <Section id="PHOTO" open={open} onToggle={toggle}>
                <>
                  {fixed ? (
                    <>
                      {!classic && (
                        <Choice label="Photo shape" value={options.photoShape === 'ROUND' ? 'ROUND' : 'SQUARE'}
                          options={[{ value: 'SQUARE', label: 'Square' }, { value: 'ROUND', label: 'Round' }]}
                          onChange={(v) => set({ photoShape: v })} />
                      )}
                      {template ? (
                        <p className="text-xs text-ink-600">This template places the logo itself. To move it, use Move items by hand.</p>
                      ) : (
                        <Choice label="Logo" value={options.logoPosition === 'LEFT' ? 'LEFT' : 'RIGHT'}
                          options={[{ value: 'LEFT', label: 'Left' }, { value: 'RIGHT', label: 'Right' }]}
                          onChange={(v) => set({ logoPosition: v })} />
                      )}
                      {/* My own picture: the school's name and logo on top of the picture (owner, 2026-12-11). */}
                      {base === 'OWN_PICTURE' && (
                        <label className="flex items-start gap-3 text-sm">
                          <input type="checkbox" className="mt-0.5 size-4" checked={Boolean(options.pictureHeader)}
                            onChange={(e) => set({ pictureHeader: e.target.checked })} />
                          <span>
                            <span className="font-medium text-ink-900">Print the school&apos;s name and logo at the top</span>
                            <span className="block text-xs text-ink-600">
                              Straight onto the top of your picture. Leave it off if your picture already shows the
                              school&apos;s name.
                            </span>
                          </span>
                        </label>
                      )}
                      {base === 'OWN_PICTURE' && options.pictureHeader && (
                        <NameColour value={options.headerColour ?? '#FFFFFF'} main={options.mainColour ?? '#0D2B54'}
                          onChange={(v) => set({ headerColour: v })} />
                      )}
                      {(base === 'MODERN_UPRIGHT' || (base === 'OWN_PICTURE' && options.pictureHeader)) && (
                        <Choice label="School name" value={options.schoolName ?? 'BESIDE'}
                          options={[{ value: 'BESIDE', label: 'Beside the logo' }, { value: 'OWN_LINE', label: 'On its own line, larger' }]}
                          onChange={(v) => set({ schoolName: v })} />
                      )}
                      {classic && <p className="text-xs text-ink-600">Classic keeps its own photo and text.</p>}
                    </>
                  ) : (<>
                  <Choice label="Photo shape" value={options.photoShape ?? 'ROUNDED'}
                    options={[{ value: 'ROUNDED', label: 'Rounded corners' }, { value: 'SQUARE', label: 'Square' }, { value: 'ROUND', label: 'Round' }]}
                    onChange={(v) => set({ photoShape: v })} />
                  <Choice label="Photo size" value={options.photoSize ?? 'MEDIUM'}
                    options={[{ value: 'SMALL', label: 'Small' }, { value: 'MEDIUM', label: 'Medium' }, { value: 'LARGE', label: 'Large' }]}
                    onChange={(v) => set({ photoSize: v })} />
                  <Choice label="Photo position" value={sideways && options.photoPosition !== 'RIGHT' ? 'LEFT' : options.photoPosition ?? 'CENTRE'}
                    options={sideways
                      ? [{ value: 'LEFT', label: 'Left' }, { value: 'RIGHT', label: 'Right' }]
                      : [{ value: 'LEFT', label: 'Left' }, { value: 'CENTRE', label: 'Centre' }, { value: 'RIGHT', label: 'Right' }]}
                    onChange={(v) => set({ photoPosition: v })} />
                  {sideways && <p className="-mt-3 text-xs text-ink-600">On a sideways card the name and details move to the other side.</p>}
                  <label className="flex items-center gap-3 text-sm">
                    <input type="checkbox" className="size-4" checked={Boolean(options.photoBorder)}
                      onChange={(e) => set({ photoBorder: e.target.checked })} />
                    <span className="font-medium text-ink-900">Bold border round the photo, in the main colour</span>
                  </label>
                  <Choice label="Logo" value={options.logoPosition === 'LEFT' ? 'LEFT' : 'RIGHT'}
                    options={[{ value: 'LEFT', label: 'Left' }, { value: 'RIGHT', label: 'Right' }]}
                    onChange={(v) => set({ logoPosition: v })} />
                  <Choice label="Logo size" value={options.logoSize ?? 'MEDIUM'}
                    options={[{ value: 'SMALL', label: 'Small' }, { value: 'MEDIUM', label: 'Medium' }, { value: 'LARGE', label: 'Large' }]}
                    onChange={(v) => set({ logoSize: v })} />
                  {!sideways && (!onPicture || options.pictureHeader) && (
                    <>
                      <Choice label="School name" value={options.schoolName ?? 'BESIDE'}
                        options={[{ value: 'BESIDE', label: 'Beside the logo' }, { value: 'OWN_LINE', label: 'On its own line, larger' }]}
                        onChange={(v) => set({ schoolName: v })} />
                      <p className="-mt-3 text-xs text-ink-600">On its own line, a long school name prints larger and in full, on up to two lines.</p>
                    </>
                  )}
                  <label className="flex items-start gap-3 text-sm">
                    <input type="checkbox" className="mt-0.5 size-4" checked={Boolean(options.signature)}
                      onChange={(e) => set({ signature: e.target.checked })} />
                    <span>
                      <span className="font-medium text-ink-900">Principal's signature on the front</span>
                      <span className="block text-xs text-ink-600">Printed above the bottom of the card, with "Principal" under it.</span>
                    </span>
                  </label>
                  <CardSignature url={design.data?.cardSignatureUrl ?? null} onError={setError} />
                  </>)}
                </>
              </Section>

              {!classic && (
              <Section id="BACK" open={open} onToggle={toggle}>
                <>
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
                {options.back && !fixed && (
                  <>
                    <Choice label="Back background" value={options.backBackground ?? 'PLAIN'}
                      options={[
                        { value: 'PLAIN', label: 'Plain' },
                        ...(hasBackPicture || options.backBackground === 'PICTURE' ? [{ value: 'PICTURE' as const, label: 'My back picture' }] : []),
                      ]}
                      onChange={(v) => set({ backBackground: v })} />
                    <p className="-mt-3 text-xs text-ink-600">
                      {options.backBackground === 'PICTURE'
                        ? (hasBackPicture
                          ? 'Your back picture fills the back; the words below print on a white box over it.'
                          : 'No back picture is uploaded now, so the back prints plain. Upload one on the Design page.')
                        : hasBackPicture ? 'A plain back in your colours.' : 'A plain back in your colours. To use your own back picture, upload it on the Design page first.'}
                    </p>
                    <fieldset>
                      <legend className="mb-2 text-sm font-medium text-ink-800">On the back, in order</legend>
                      <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200" aria-label="Back parts shown">
                        {backShown.map((p, i) => (
                          <li key={p} className="flex items-center justify-between gap-2 px-3 py-2 text-sm">
                            <label className="flex items-center gap-2">
                              <input type="checkbox" checked disabled={backShown.length === 1}
                                onChange={() => set({ backDetails: backShown.filter((x) => x !== p) })} />
                              {BACK_LABELS[p]}
                            </label>
                            {p !== 'SIGNATURE_LINE' && (
                              <span className="flex gap-1">
                                <Button size="sm" variant="ghost" disabled={i === 0} onClick={() => moveBack(p, -1)}
                                  aria-label={`Move ${BACK_LABELS[p]} up`}><ArrowUp className="size-4" aria-hidden="true" /></Button>
                                <Button size="sm" variant="ghost" disabled={i === lastMovable} onClick={() => moveBack(p, 1)}
                                  aria-label={`Move ${BACK_LABELS[p]} down`}><ArrowDown className="size-4" aria-hidden="true" /></Button>
                              </span>
                            )}
                          </li>
                        ))}
                        {BACK_PARTS.filter((p) => !backShown.includes(p)).map((p) => (
                          <li key={p} className="px-3 py-2 text-sm text-ink-600">
                            <label className="flex items-center gap-2">
                              <input type="checkbox" checked={false} onChange={() => set({ backDetails: ordered([...backShown, p]) })} />
                              {BACK_LABELS[p]}
                            </label>
                          </li>
                        ))}
                      </ul>
                      <p className="mt-1.5 text-xs text-ink-600">
                        Keep at least one. The signature line always sits at the bottom of the back.
                      </p>
                    </fieldset>
                    <fieldset>
                      <legend className="mb-1 text-sm font-medium text-ink-800">Your own lines on the back</legend>
                      <p className="mb-2 text-xs text-ink-600">Up to 2 short lines, after the parts above. Leave a box empty to skip it.</p>
                      <div className="max-w-md space-y-2">
                        {[0, 1].map((i) => (
                          <input key={i} value={backLineAt(i)} maxLength={60} aria-label={`Back line ${i + 1}`}
                            placeholder={i === 0 ? 'For example: Valid only with the school stamp' : ''}
                            onChange={(e) => setBackLine(i, e.target.value)}
                            className="h-10 w-full rounded-lg border border-ink-200 px-3 text-sm" />
                        ))}
                      </div>
                    </fieldset>
                    {style.kind === 'STAFF' && (
                      <p className="text-xs text-ink-600">Staff cards always carry the staff member's check-in code on the back.</p>
                    )}
                  </>
                )}
                </>
              </Section>
              )}
            </div>

            <div className="flex justify-end gap-2 border-t border-ink-100 pt-4">
              <Button variant="secondary" onClick={() => void onCancel()}>Cancel</Button>
              {draft.button}
              <Button variant="secondary" onClick={() => { setError(null); save.mutate() }} isLoading={save.isPending}
                disabled={!changed || !name.trim() || use.isPending}>
                Save
              </Button>
              <Button onClick={() => void onUse()} isLoading={use.isPending} disabled={!name.trim() || save.isPending}>
                Use for printing
              </Button>
            </div>
          </CardBody>
        </Card>

        {/* Always in view (step 4): beside the options on a wide screen, small at the top of a phone's screen. */}
        <Card className="sticky top-0 z-10 order-first h-fit shadow-sm lg:top-4 lg:order-last" data-testid="style-preview">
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
  if (!query.data) return <Skeleton className="h-36 w-24 lg:h-64 lg:w-40" />
  return <img src={query.data} alt={`${side} of the sample card`} className="max-h-36 w-auto lg:max-h-80" />
}

/** One section of options: its heading opens and closes it; closed, its options are kept as chosen. */
function Section({ id, open, onToggle, children }: {
  id: Tab
  open: Set<Tab>
  onToggle: (id: Tab) => void
  children: ReactNode
}) {
  const label = TABS.find((t) => t.id === id)!.label
  const shown = open.has(id)
  const heading = `section-${id}`
  return (
    <section aria-labelledby={heading}>
      <h3 className="m-0">
        <button id={heading} type="button" aria-expanded={shown} aria-controls={`${heading}-body`} onClick={() => onToggle(id)}
          className="flex w-full items-center justify-between gap-2 px-4 py-3 text-left text-sm font-semibold text-ink-900 hover:bg-ink-50">
          {label}
          <ChevronDown className={cn('size-4 text-ink-500 transition-transform', shown && 'rotate-180')} aria-hidden="true" />
        </button>
      </h3>
      {shown && <div id={`${heading}-body`} className="space-y-5 px-4 pb-4 pt-1">{children}</div>}
    </section>
  )
}

/**
 * The colour themes (easy flow step 3, 2026-12-06): one tap sets the four colours; any can be changed after. A theme
 * shows as chosen only while all four colours are exactly its own.
 */
function Themes({ chosen, onChoose }: { chosen: string | null; onChoose: (theme: CardTheme) => void }) {
  return (
    <div>
      <span className="mb-1.5 block text-sm font-medium text-ink-800">Colour theme</span>
      <div role="radiogroup" aria-label="Colour theme" className="grid grid-cols-2 gap-2 sm:grid-cols-4">
        {CARD_THEMES.map((t) => {
          const on = chosen === t.id
          return (
            <button key={t.id} type="button" role="radio" aria-checked={on} onClick={() => onChoose(t)}
              className={cn('flex items-center gap-2 rounded-lg border p-2 text-left text-sm',
                on ? 'border-brand-500 bg-brand-50 ring-1 ring-brand-500' : 'border-ink-200 hover:border-ink-300')}>
              <span data-fixed-colors aria-hidden="true" className="flex h-8 w-6 shrink-0 flex-col overflow-hidden rounded border border-ink-200">
                <span className="h-1/3" style={{ backgroundColor: t.mainColour }} />
                <span className="h-1" style={{ backgroundColor: t.secondColour }} />
                <span className="flex flex-1 items-center justify-center text-[8px] font-bold"
                  style={{ backgroundColor: t.backgroundColour, color: t.textColour }}>Aa</span>
              </span>
              <span className="font-medium text-ink-900">{t.name}</span>
              {on && <Check className="ml-auto size-4 text-brand-700" aria-hidden="true" />}
            </button>
          )
        })}
      </div>
      <p className="mt-1.5 text-xs text-ink-600">One tap sets all four colours below; change any of them after if you like.</p>
    </div>
  )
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

/**
 * The school name's colour on a picture (owner, 2026-12-11: "not working"): one tap on a ready colour, because the
 * browser's picker starts on white in the corner of its box, where moving the rainbow bar changes nothing.
 */
function NameColour({ value, main, onChange }: { value: string; main: string; onChange: (v: string) => void }) {
  const ready = [
    { name: 'White', hex: '#FFFFFF' }, { name: 'Black', hex: '#111111' }, { name: 'Navy', hex: '#0D2B54' },
    { name: 'Maroon', hex: '#7A1F2B' }, { name: 'Main colour', hex: main.toUpperCase() },
  ].filter((c, i, all) => all.findIndex((x) => x.hex === c.hex) === i)
  return (
    <div>
      <p className="mb-1.5 text-sm font-medium text-ink-800">School name colour</p>
      <div role="radiogroup" aria-label="School name colour" className="flex flex-wrap items-center gap-2">
        {ready.map((c) => {
          const on = value.toUpperCase() === c.hex
          return (
            <button key={c.hex} type="button" role="radio" aria-checked={on} aria-label={c.name} title={c.name}
              onClick={() => onChange(c.hex)} data-fixed-colors
              className={cn('flex h-9 items-center gap-2 rounded-lg border px-2.5 text-sm',
                on ? 'border-brand-500 ring-1 ring-brand-500' : 'border-ink-200 hover:border-ink-300')}>
              <span className="size-5 rounded-full border border-ink-300" style={{ backgroundColor: c.hex }} />
              {c.name}
            </button>
          )
        })}
        <label className="flex h-9 items-center gap-2 rounded-lg border border-ink-200 px-2.5 text-sm">
          <input type="color" value={value} onChange={(e) => onChange(e.target.value.toUpperCase())}
            aria-label="Another school name colour" className="h-6 w-8 cursor-pointer rounded border border-ink-200" />
          Other
        </label>
      </div>
      <p className="mt-1 text-xs text-ink-600">White suits a dark picture; on a light picture choose Black, Navy or Maroon.</p>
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

const SIGNATURE_TYPES = ['image/png', 'image/jpeg']
const SIGNATURE_MAX = 2 * 1024 * 1024

/**
 * A signature for ID cards only (step 6, 2026-12-05): uploaded once for the school, used by every card. Without one,
 * the cards print the principal's signature from the school's profile.
 */
export function CardSignature({ url, onError }: { url: string | null; onError: (message: string | null) => void }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const image = useQuery({
    queryKey: ['image', url],
    queryFn: () => fetchImageDataUrl(url!),
    enabled: Boolean(url),
    staleTime: Infinity,
    retry: false,
  })
  const changed = (view: IdCardDesignView) => {
    queryClient.setQueryData(['settings', 'id-card-design'], view)
    void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles', 'preview'] })
  }
  const upload = useMutation({
    mutationFn: (file: File) => uploadIdCardSignature(file),
    onSuccess: (view) => { toast.success('The ID card signature is saved.'); changed(view) },
    onError: (err) => onError(errorText(err, 'The signature could not be saved.')),
  })
  const remove = useMutation({
    mutationFn: () => removeIdCardSignature(),
    onSuccess: (view) => { toast.success('The ID card signature is removed.'); changed(view) },
    onError: (err) => onError(errorText(err, 'The signature could not be removed.')),
  })

  function onFile(file: File | undefined) {
    onError(null)
    if (!file) return
    if (!SIGNATURE_TYPES.includes(file.type)) {
      onError('The signature must be a PNG or JPEG.')
      return
    }
    if (file.size > SIGNATURE_MAX) {
      onError('The signature must be 2 MB or smaller.')
      return
    }
    upload.mutate(file)
  }

  async function onRemove() {
    if (!(await confirm({
      title: 'Remove the ID card signature?',
      description: "The cards print the principal's signature from the school's profile instead.",
      confirmLabel: 'Remove',
      tone: 'danger',
    }))) return
    onError(null)
    remove.mutate()
  }

  return (
    <fieldset>
      <legend className="mb-1 text-sm font-medium text-ink-800">Signature for ID cards (optional)</legend>
      <p className="mb-2 text-xs text-ink-600">
        Used on all your ID cards, front and back. Without one, the cards use the principal's signature from the
        school's profile.
      </p>
      <div className="flex flex-wrap items-center gap-3">
        {url && image.data && (
          <img src={image.data} alt="The ID card signature" className="h-12 w-auto rounded-md border border-ink-200 bg-white p-1" />
        )}
        <label className={cn('inline-flex cursor-pointer items-center gap-2 rounded-lg border border-ink-200 bg-white px-3 py-2 text-sm font-medium text-ink-700 hover:bg-ink-50',
          upload.isPending && 'pointer-events-none opacity-60')}>
          <ImageUp className="size-4" aria-hidden="true" />
          {upload.isPending ? 'Saving…' : url ? 'Change signature' : 'Upload signature'}
          <input type="file" accept="image/png,image/jpeg" className="sr-only" aria-label="Upload a signature for ID cards"
            onChange={(e) => { onFile(e.target.files?.[0]); e.target.value = '' }} />
        </label>
        {url && (
          <Button size="sm" variant="ghost" onClick={() => void onRemove()} isLoading={remove.isPending}
            leftIcon={<Trash2 className="size-4" aria-hidden="true" />}>
            Remove
          </Button>
        )}
      </div>
      <p className="mt-1.5 text-xs text-ink-600">PNG or JPEG, up to 2 MB. Saved as the ink only, on a see-through background.</p>
    </fieldset>
  )
}
