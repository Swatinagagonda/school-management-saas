import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, ChevronDown, Copy, ImageUp, Move, Pencil, Plus, Printer, RotateCcw, Search, Trash2, X } from 'lucide-react'
import { useId, useState, type MouseEvent, type ReactNode } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { ApiError, fetchImageDataUrl } from '@/api/client'
import {
  contrastWithWhite,
  fetchIdCardDesign,
  MIN_CONTRAST,
  changeIdCardStyle,
  createIdCardStyle,
  fetchDesignerStart,
  fetchDesignerStartPreview,
  fetchDesignerTemplates,
  type DesignerTemplate,
  type DesignerStart,
  deleteIdCardStyle,
  fetchIdCardStyles,
  makeIdCardLookDefault,
  makeIdCardStyleDefault,
  previewIdCardDesign,
  removeIdCardBackPicture,
  removeIdCardPicture,
  resetIdCardDesign,
  saveIdCardDesign,
  tryPrintIdCardDesign,
  tryPrintIdCardStyle,
  uploadIdCardBackPicture,
  uploadIdCardPicture,
  type IdCardDesignChoice,
  type IdCardDesignView,
  MAX_CARD_DETAILS,
  PRIVATE_DETAILS,
  type IdCardField,
  type IdCardKind,
  type IdCardLook,
  type IdCardStyle,
  type IdCardStyleOptions,
  type LogoCheck,
} from '@/api/endpoints/idCardDesign'
import { fetchStaff } from '@/api/endpoints/staff'
import { fetchStudents } from '@/api/endpoints/students'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Input } from '@/components/ui/Input'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { newStyleName, startingOptions } from '@/features/idcards/newStyle'
import { useToast } from '@/components/ui/ToastProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'
import { showDateTime } from '@/lib/dates'
import { printPdf } from '@/lib/printPdf'
import { useSaved } from '@/lib/useSaved'

const FIELD_LABELS: Record<IdCardField, string> = {
  CLASS_SECTION: 'Class and section',
  ROLL_NUMBER: 'Roll number',
  EMPLOYEE_ID: 'Employee ID',
  DEPARTMENT: 'Department',
  JOINING_DATE: 'Date of joining',
  BLOOD_GROUP: 'Blood group',
  VALID_TILL: 'Valid till',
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

type Person = { id: string; name: string }

const HEX = /^#[0-9A-Fa-f]{6}$/

function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback
}

/** What the page says about the logo, which prints on every card. */
export function LogoWarning({ check, linked = true }: { check: LogoCheck; linked?: boolean }) {
  if (check === 'OK') return null
  const where = linked
    ? <> Upload one on <Link to="/settings/school" className="font-medium underline">School profile</Link>.</>
    : null
  return check === 'MISSING' ? (
    <Alert tone="warning" title="Your school has no logo">
      It appears on every ID card.{where}
    </Alert>
  ) : (
    <Alert tone="warning" title="The logo is small and may print blurry">
      Use a larger picture, at least 200 pixels on its shorter side.{where}
    </Alert>
  )
}

/**
 * ID cards › Design (owner, 2026-11-30): how student cards and, on their own tab, staff cards look. For each: the
 * look (Classic, Modern upright, Modern sideways), the colour, the logo corner, the details, and whether the back
 * prints. A live preview on a real card, Save, and Try print. What may be chosen comes from the server, which
 * also checks every save. Classic stays until a school saves something else.
 */
export function IdCardDesignPage() {
  const design = useQuery({ queryKey: ['settings', 'id-card-design'], queryFn: fetchIdCardDesign })
  // Kept here, not in the form (2026-12-06): the form starts afresh after each save or upload, but the tab and the
  // open sections stay as the admin left them.
  // Opened from "Edit" in the Choose design gallery (2026-12-11): ?kind=STAFF&look=MODERN_UPRIGHT.
  const [params] = useSearchParams()
  const [kind, setKind] = useState<IdCardKind>(params.get('kind') === 'STAFF' ? 'STAFF' : 'STUDENT')
  const asked = params.get('look') as IdCardLook | null
  const startLook = asked && ['CLASSIC', 'MODERN_UPRIGHT', 'MODERN_SIDEWAYS', 'OWN_PICTURE'].includes(asked) ? asked : null
  const [open, setOpen] = useState<Record<string, boolean>>({})

  return (
    <PageContainer>
      <PageHeader title="ID card design" description="How your student and staff ID cards look." />
      {design.isPending && <Skeleton className="h-96 w-full" />}
      {design.isError && <ErrorState message="The ID card design could not be loaded." onRetry={() => void design.refetch()} />}
      {/* Fresh from each save or reset, so the form always starts from what is saved. */}
      {design.data && (
        <DesignForm key={JSON.stringify(design.data)} saved={design.data} kind={kind} setKind={setKind} startLook={startLook}
          open={open} setOpen={(title, value) => setOpen((now) => ({ ...now, [title]: value }))} />
      )}
    </PageContainer>
  )
}

const LOOKS: { look: IdCardLook; label: string; note: string }[] = [
  { look: 'CLASSIC', label: 'Classic', note: 'The card printed until now. Front only.' },
  { look: 'MODERN_UPRIGHT', label: 'Modern upright', note: 'A colour band and a large photo, standing.' },
  { look: 'MODERN_SIDEWAYS', label: 'Modern sideways', note: 'Lying flat, the photo on the left.' },
  { look: 'OWN_PICTURE', label: 'My own picture', note: 'Your picture fills the card; the photo and details print on top.' },
]

/** The same choices with another look for this kind; Classic has no back. */
function withLook(choice: IdCardDesignChoice, kind: IdCardKind, look: IdCardLook): IdCardDesignChoice {
  const keys = KEYS[kind]
  return { ...choice, [keys.look]: look, [keys.back]: look === 'CLASSIC' ? false : choice[keys.back] }
}

/** Where each choice lives for student cards and for staff cards. */
const KEYS = {
  STUDENT: { colour: 'brandColour', logo: 'logoPosition', look: 'look', back: 'back', fields: 'fields',
    shape: 'photoShape', size: 'textSize', name: 'schoolName' },
  STAFF: { colour: 'staffBrandColour', logo: 'staffLogoPosition', look: 'staffLook', back: 'staffBack', fields: 'staffFields',
    shape: 'staffPhotoShape', size: 'staffTextSize', name: 'staffSchoolName' },
} as const

function choiceOf(view: IdCardDesignView): IdCardDesignChoice {
  return {
    brandColour: view.brandColour, logoPosition: view.logoPosition, fields: view.fields, staffFields: view.staffFields,
    look: view.look, staffLook: view.staffLook, staffBrandColour: view.staffBrandColour,
    staffLogoPosition: view.staffLogoPosition, back: view.back, staffBack: view.staffBack,
    photoShape: view.photoShape ?? 'SQUARE', staffPhotoShape: view.staffPhotoShape ?? 'SQUARE',
    textSize: view.textSize ?? 'NORMAL', staffTextSize: view.staffTextSize ?? 'NORMAL',
    schoolName: view.schoolName ?? 'BESIDE', staffSchoolName: view.staffSchoolName ?? 'BESIDE',
  }
}

/** Two choices side by side, as a small switch between them (Layer 2, 2026-12-03). */
function Pair<T extends string>({ label, value, options, disabled, onChange }: {
  label: string
  value: T
  options: { value: T; label: string }[]
  disabled: boolean
  onChange: (value: T) => void
}) {
  return (
    <div>
      <span className="mb-1.5 block text-sm font-medium text-ink-800">{label}</span>
      <div role="radiogroup" aria-label={label} className="inline-flex rounded-lg border border-ink-200 bg-white p-1">
        {options.map((o) => (
          <button key={o.value} type="button" role="radio" aria-checked={value === o.value} disabled={disabled}
            onClick={() => onChange(o.value)}
            className={cn('rounded-md px-3 py-1.5 text-sm font-medium disabled:cursor-not-allowed',
              value === o.value ? 'bg-brand-600 text-white' : 'text-ink-700 hover:bg-ink-50')}>
            {o.label}
          </button>
        ))}
      </div>
    </div>
  )
}

/** A copy starts from the design on screen for this kind (Copy and edit, 2026-12-03). */
function optionsFrom(choice: IdCardDesignChoice, kind: IdCardKind): IdCardStyleOptions {
  const keys = KEYS[kind]
  const look = choice[keys.look]
  return {
    orientation: look === 'MODERN_SIDEWAYS' ? 'SIDEWAYS' : 'UPRIGHT',
    mainColour: choice[keys.colour],
    background: look === 'OWN_PICTURE' ? 'PICTURE' : 'PLAIN',
    details: choice[keys.fields],
    photoShape: choice[keys.shape] === 'ROUND' ? 'ROUND' : 'ROUNDED',
    logoPosition: choice[keys.logo] === 'HEADER_LEFT' ? 'LEFT' : 'RIGHT',
    back: choice[keys.back],
    // The copy keeps this design's layout (owner, 2026-12-11, "ok a"): Classic stays Classic.
    base: look,
    schoolName: choice[keys.name],
  }
}

/** One template in the gallery: its picture (made on the server, in the school's colour) and its name. */
function TemplateThumb({ kind, template, disabled, onPick }: {
  kind: IdCardKind
  template: DesignerTemplate
  disabled: boolean
  onPick: () => void
}) {
  const picture = useQuery({
    queryKey: ['settings', 'id-card-template-picture', kind, template.id],
    queryFn: () => fetchDesignerStartPreview(kind, template.id),
    staleTime: 10 * 60_000,
    retry: false,
  })
  return (
    <button type="button" role="listitem" disabled={disabled} onClick={onPick} aria-label={`Use the template ${template.name}`}
      className="flex flex-col items-center gap-1 rounded-lg border border-ink-200 bg-white p-2 hover:border-brand-400 hover:bg-brand-50 disabled:opacity-60">
      <span data-fixed-colors className={cn('flex items-center justify-center', template.sideways ? 'h-24 w-full' : 'h-32 w-full')}>
        {picture.data
          ? <img src={picture.data} alt="" className="max-h-full max-w-full rounded shadow-sm" />
          : <span className={cn('animate-pulse rounded bg-ink-100', template.sideways ? 'h-16 w-24' : 'h-28 w-[4.5rem]')} />}
      </span>
      <span className="text-center text-xs font-medium text-ink-800">{template.name}</span>
    </button>
  )
}

/**
 * "Your card styles" (owner, 2026-12-03): the school's saved copies for this kind, each with Default, Try print,
 * Make default, Copy and edit (2026-12-06), Rename and Delete. At most 20 per school; the server says so too.
 */
function SavedStyles({ kind, styles, total, starting, defaultStyle, hasPicture, hasBackPicture, onChanged, onError }: {
  /** Whether this kind's own front and back pictures are there (2026-12-06): a style needing a missing one says so. */
  hasPicture: boolean
  hasBackPicture: boolean
  kind: IdCardKind
  styles: IdCardStyle[]
  /** What "New style" starts from (step 8). */
  starting: IdCardStyleOptions
  /** Every saved style the school has, student and staff: the limit of 20 counts them all. */
  total: number
  defaultStyle: string | null
  onChanged: (view: IdCardDesignView) => void
  onError: (message: string | null) => void
}) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const [renaming, setRenaming] = useState<string | null>(null)
  const [name, setName] = useState('')
  const navigate = useNavigate()
  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })

  const tryPrint = useMutation({
    mutationFn: (id: string) => tryPrintIdCardStyle(id),
    onSuccess: (pdf) => printPdf(pdf),
    onError: (err) => onError(errorText(err, 'The sample card could not be made.')),
  })
  const makeDefault = useMutation({
    mutationFn: (style: IdCardStyle) => makeIdCardStyleDefault(style.id),
    onSuccess: (view, style) => {
      toast.success(`"${style.name}" now prints on ${kind === 'STAFF' ? 'staff' : 'student'} cards.`)
      onChanged(view)
    },
    onError: (err) => onError(errorText(err, 'Could not make this style the default.')),
  })
  const rename = useMutation({
    mutationFn: (style: IdCardStyle) => changeIdCardStyle(style.id, name, style.options),
    onSuccess: () => {
      setRenaming(null)
      refresh()
    },
    onError: (err) => onError(errorText(err, 'Could not rename this style.')),
  })
  const pictureMissing = (style: IdCardStyle) => (style.options.background === 'PICTURE' && !hasPicture)
    || (Boolean(style.options.back) && style.options.backBackground === 'PICTURE' && !hasBackPicture)

  // Copy and edit on a saved style (2026-12-06): the same kind and options under a free name, then the editor.
  const copy = useMutation({
    mutationFn: (style: IdCardStyle) => createIdCardStyle(style.kind, copyName(style.name, styles.map((x) => x.name)),
      style.options),
    onSuccess: (made) => {
      toast.success(`Saved as "${made.name}". Change it as you like, then Save.`)
      refresh()
      navigate(`/id-cards/design/styles/${made.id}`)
    },
    onError: (err) => onError(errorText(err, 'The copy could not be saved.')),
  })

  // "New style" (easy flow step 8, 2026-12-06): good starting options under a free name, then the editor.
  const create = useMutation({
    mutationFn: () => createIdCardStyle(kind, newStyleName(kind, styles.map((x) => x.name)), starting),
    onSuccess: (made) => {
      toast.success(`Saved as "${made.name}". Change it as you like, then Save.`)
      refresh()
      navigate(`/id-cards/design/styles/${made.id}`)
    },
    onError: (err) => onError(errorText(err, 'The new style could not be saved.')),
  })

  // "Design by hand" (owner, 2026-12-11, like sdev's maker): a card to start from, then the free designer.
  const [starting2, setStarting2] = useState(false)
  const templates = useQuery({ queryKey: ['settings', 'id-card-templates'], queryFn: fetchDesignerTemplates, enabled: starting2 })
  const byHand = useMutation({
    mutationFn: async (from: DesignerStart | string) => {
      const layout = await fetchDesignerStart(kind, from)
      const name = copyName(kind === 'STAFF' ? 'Staff card by hand' : 'Student card by hand', styles.map((x) => x.name))
      return createIdCardStyle(kind, name, { ...starting, layout })
    },
    onSuccess: (made) => {
      setStarting2(false)
      toast.success(`Saved as "${made.name}". Place everything as you like, then Save.`)
      refresh()
      navigate(`/id-cards/design/styles/${made.id}`)
    },
    onError: (err) => onError(errorText(err, 'The new card could not be started.')),
  })

  function onNew() {
    if (total >= MAX_STYLES) {
      onError(TOO_MANY_STYLES)
      return
    }
    onError(null)
    create.mutate()
  }

  function onCopy(style: IdCardStyle) {
    if (total >= MAX_STYLES) {
      onError(TOO_MANY_STYLES)
      return
    }
    onError(null)
    copy.mutate(style)
  }

  const remove = useMutation({
    mutationFn: (style: IdCardStyle) => deleteIdCardStyle(style.id),
    onSuccess: (_, style) => {
      toast.success(`"${style.name}" is deleted.`)
      refresh()
      // The design may have changed: a deleted default puts the look back.
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-design'] })
    },
    onError: (err) => onError(errorText(err, 'Could not delete this style.')),
  })

  async function onDelete(style: IdCardStyle) {
    if (!(await confirm({
      title: `Delete "${style.name}"?`,
      description: style.id === defaultStyle
        ? 'It prints at the moment: the chosen look prints again instead.'
        : 'This card style is removed for good.',
      confirmLabel: 'Delete',
      tone: 'danger',
    }))) return
    onError(null)
    remove.mutate(style)
  }

  return (
    <fieldset>
      <legend className="mb-2 flex w-full items-center justify-between gap-2 text-sm font-medium text-ink-800">
        <span>Your card styles</span>
        <span className="flex gap-2">
          <Button size="sm" variant="secondary" onClick={() => {
            if (total >= MAX_STYLES) { onError(TOO_MANY_STYLES); return }
            onError(null)
            setStarting2(true)
          }} leftIcon={<Move className="size-3.5" aria-hidden="true" />}>
            Design by hand
          </Button>
          <Button size="sm" variant="secondary" onClick={onNew} isLoading={create.isPending}
            leftIcon={<Plus className="size-3.5" aria-hidden="true" />} aria-label={`New ${kind === 'STAFF' ? 'staff' : 'student'} style`}>
            New style
          </Button>
        </span>
      </legend>
      {starting2 && (
        <Modal open onClose={() => setStarting2(false)} title="Design a card by hand" size="lg"
          description="Pick a template, a design or a blank card; then move, resize and turn anything on it.">
          {/* Twenty ready templates (owner, 2026-12-11), drawn in your colour on a made-up sample card. */}
          <p className="mb-2 text-sm font-semibold text-ink-900">Templates</p>
          <div className="mb-4 grid max-h-[50vh] grid-cols-2 gap-2 overflow-y-auto sm:grid-cols-4 lg:grid-cols-6" role="list" aria-label="Templates">
            {(templates.data ?? []).map((t) => (
              <TemplateThumb key={t.id} kind={kind} template={t} disabled={byHand.isPending} onPick={() => byHand.mutate(t.id)} />
            ))}
          </div>
          <p className="mb-2 text-sm font-semibold text-ink-900">Or start from</p>
          <div className="grid gap-2 sm:grid-cols-3" role="list" aria-label="Start from">
            {([
              ['MODERN_UPRIGHT', 'Modern upright', 'A colour band and a large photo, standing.'],
              ['MODERN_SIDEWAYS', 'Modern sideways', 'Lying flat, the photo on the left.'],
              ...(hasPicture ? [['OWN_PICTURE', 'My own picture', 'Your picture fills the card.']] : []),
              ['BLANK_UPRIGHT', 'Blank, standing', 'Just the photo and the name.'],
              ['BLANK_SIDEWAYS', 'Blank, lying flat', 'Just the photo and the name.'],
            ] as [DesignerStart, string, string][]).map(([from, label, note]) => (
              <button key={from} type="button" role="listitem" disabled={byHand.isPending} onClick={() => byHand.mutate(from)}
                className="rounded-lg border border-ink-200 p-3 text-left hover:border-brand-400 hover:bg-brand-50 disabled:opacity-60">
                <span className="block text-sm font-semibold text-ink-900">{label}</span>
                <span className="block text-xs text-ink-600">{note}</span>
              </button>
            ))}
          </div>
          <p className="mt-3 text-xs text-ink-600">Classic cannot be moved about by hand; use Copy and edit on it instead.</p>
        </Modal>
      )}
      {styles.length === 0 && (
        <p className="text-sm text-ink-600">No card styles yet. Start a new one, or use Copy and edit on a design above.</p>
      )}
      {styles.length > 0 && (
      <ul className="grid gap-2 sm:grid-cols-2" aria-label="Your card styles">
        {styles.map((style) => {
          const isDefault = style.id === defaultStyle
          return (
            <li key={style.id} data-testid={`style-card-${style.id}`}
              className={cn('rounded-lg border border-ink-200 p-3', renaming !== style.id && 'cursor-pointer hover:border-ink-300')}
              onClick={(e) => { if (renaming !== style.id && onCardItself(e)) navigate(`/id-cards/design/styles/${style.id}`) }}>
              {renaming === style.id ? (
                <form className="flex items-center gap-2" onSubmit={(e) => { e.preventDefault(); onError(null); rename.mutate(style) }}>
                  <input aria-label={`New name for ${style.name}`} value={name} maxLength={60}
                    onChange={(e) => setName(e.target.value)} className="h-9 flex-1 rounded-md border border-ink-200 px-2 text-sm" />
                  <Button size="sm" type="submit" isLoading={rename.isPending}>Save</Button>
                  <Button size="sm" variant="ghost" type="button" onClick={() => setRenaming(null)}>Cancel</Button>
                </form>
              ) : (
                <span className="flex items-center justify-between gap-2">
                  <Link to={`/id-cards/design/styles/${style.id}`} aria-label={`Open ${style.name} in the editor`}
                    className="text-sm font-semibold text-ink-900 hover:underline focus-visible:underline">
                    {style.name}
                  </Link>
                  <span className="flex flex-wrap justify-end gap-1">
                    {pictureMissing(style) && (
                      <span className="rounded-full bg-warning-50 px-2 py-0.5 text-xs font-semibold text-warning-700 ring-1 ring-warning-200">
                        Picture missing
                      </span>
                    )}
                    {isDefault && (
                      <span className="rounded-full bg-success-50 px-2 py-0.5 text-xs font-semibold text-success-700 ring-1 ring-success-200">
                        Default
                      </span>
                    )}
                  </span>
                </span>
              )}
              {pictureMissing(style) && renaming !== style.id && (
                <p className="mt-1 text-xs text-warning-700">Its own picture was removed, so it prints without it.</p>
              )}
              <div className="mt-2 flex flex-wrap gap-1">
                <Button size="sm" variant="ghost" onClick={() => { onError(null); tryPrint.mutate(style.id) }}
                  isLoading={tryPrint.isPending && tryPrint.variables === style.id}
                  leftIcon={<Printer className="size-3.5" aria-hidden="true" />} aria-label={`Try print ${style.name}`}>
                  Try print
                </Button>
                {!isDefault && (
                  <Button size="sm" variant="ghost" onClick={() => { onError(null); makeDefault.mutate(style) }}
                    isLoading={makeDefault.isPending && makeDefault.variables?.id === style.id}
                    aria-label={`Make ${style.name} the default`}>
                    Make default
                  </Button>
                )}
                <Link to={`/id-cards/design/styles/${style.id}`} aria-label={`Edit ${style.name}`}
                  className="inline-flex h-8 items-center gap-1 rounded-md px-2.5 text-sm font-medium text-ink-700 hover:bg-ink-50">
                  <Pencil className="size-3.5" aria-hidden="true" /> Edit
                </Link>
                <Button size="sm" variant="ghost" onClick={() => onCopy(style)}
                  isLoading={copy.isPending && copy.variables?.id === style.id}
                  leftIcon={<Copy className="size-3.5" aria-hidden="true" />} aria-label={`Copy and edit ${style.name}`}>
                  Copy and edit
                </Button>
                <Button size="sm" variant="ghost" onClick={() => { setRenaming(style.id); setName(style.name) }}
                  leftIcon={<Pencil className="size-3.5" aria-hidden="true" />} aria-label={`Rename ${style.name}`}>
                  Rename
                </Button>
                <Button size="sm" variant="ghost" onClick={() => void onDelete(style)} isLoading={remove.isPending && remove.variables?.id === style.id}
                  leftIcon={<Trash2 className="size-3.5" aria-hidden="true" />} aria-label={`Delete ${style.name}`}>
                  Delete
                </Button>
              </div>
            </li>
          )
        })}
      </ul>
      )}
    </fieldset>
  )
}

/** The most saved styles a school may keep; the server refuses more with the same words (V75). */
const MAX_STYLES = 20
const TOO_MANY_STYLES = 'A school can keep up to 20 card styles. Delete one you no longer use, then try again.'

/**
 * A free name for a copy (2026-12-06): "X copy", then "X copy 2", "X copy 3" and on, the first one not used by a
 * style of the same kind. A copy of a copy is named from the original ("Prize day copy 2", not "... copy copy").
 * Kept within the 60 characters a name may have.
 */
function copyName(from: string, taken: string[]): string {
  const base = from.replace(/ copy( \d+)?$/i, '').trim() || 'Card'
  const used = new Set(taken.map((t) => t.toLowerCase()))
  for (let n = 1; ; n++) {
    const suffix = n === 1 ? ' copy' : ` copy ${n}`
    const name = base.slice(0, 60 - suffix.length).trimEnd() + suffix
    if (!used.has(name.toLowerCase())) return name
  }
}

/**
 * A click on a design card itself (2026-12-06), not on one of its buttons, links or boxes: those keep doing only
 * their own job (Delete, Make default, Try print, Rename and the rest).
 */
function onCardItself(event: MouseEvent<HTMLElement>) {
  const target = event.target as HTMLElement
  return !target.closest('button, a, input, select, textarea, label, form') || target === event.currentTarget
}

/** The Preview panel, brought into view when a ready-made design is chosen (on a phone it is below). */
function showPreview() {
  document.getElementById('id-card-preview')?.scrollIntoView?.({ behavior: 'smooth', block: 'nearest' })
}

const PICTURE_TYPES = ['image/png', 'image/jpeg']
const PICTURE_MAX = 2 * 1024 * 1024

/**
 * "Use my own card picture" (owner, 2026-12-03): a PNG or JPEG up to 2 MB, for student cards or staff cards apart.
 * The server checks it again, re-saves it without hidden data and keeps it with the school's own files. Once there,
 * the "My own picture" look can be chosen; removing it puts cards that used it back to Classic.
 */
export function OwnPicture({ kind, url, onChanged, onError, back = false }: {
  kind: IdCardKind
  url: string | null
  onChanged: (view: IdCardDesignView) => void
  onError: (message: string | null) => void
  /** The picture for the back of the card (2026-12-06), with the same checks. */
  back?: boolean
}) {
  const confirm = useConfirm()
  const toast = useToast()
  const whose = kind === 'STAFF' ? 'staff' : 'student'
  const what = back ? `${whose} back picture` : `${whose} card picture`
  const image = useQuery({
    queryKey: ['image', url],
    queryFn: () => fetchImageDataUrl(url!),
    enabled: Boolean(url),
    staleTime: Infinity,
    retry: false,
  })
  const upload = useMutation({
    mutationFn: (file: File) => (back ? uploadIdCardBackPicture(kind, file) : uploadIdCardPicture(kind, file)),
    onSuccess: (view) => {
      toast.success(back
        ? `Your ${what} is saved. In a card style's Back side, choose "My back picture" to use it.`
        : `Your ${what} is saved. Choose "My own picture" to use it.`)
      onChanged(view)
    },
    onError: (err) => onError(errorText(err, 'The picture could not be saved.')),
  })
  const remove = useMutation({
    mutationFn: () => (back ? removeIdCardBackPicture(kind) : removeIdCardPicture(kind)),
    onSuccess: (view) => {
      toast.success(`Your ${what} is removed.`)
      onChanged(view)
    },
    onError: (err) => onError(errorText(err, 'The picture could not be removed.')),
  })

  function onFile(file: File | undefined) {
    onError(null)
    if (!file) return
    if (!PICTURE_TYPES.includes(file.type)) {
      onError(back ? 'The back picture must be a PNG or JPEG.' : 'The card picture must be a PNG or JPEG.')
      return
    }
    if (file.size > PICTURE_MAX) {
      onError(back ? 'The back picture must be 2 MB or smaller.' : 'The card picture must be 2 MB or smaller.')
      return
    }
    upload.mutate(file)
  }

  async function onRemove() {
    if (!(await confirm({
      title: `Remove your ${what}?`,
      description: back ? 'Backs that use it print plain from now on.' : 'Cards that use it print in Classic from now on.',
      confirmLabel: 'Remove',
      tone: 'danger',
    }))) return
    onError(null)
    remove.mutate()
  }

  return (
    <fieldset>
      <legend className="mb-2 text-sm font-medium text-ink-800">{back ? 'Use my own back picture' : 'Use my own card picture'}</legend>
      <div className="flex flex-wrap items-center gap-3">
        {url && image.data && (
          <img src={image.data} alt={`Your ${what}`} className="h-24 w-auto rounded-md border border-ink-200" />
        )}
        <label className={cn('inline-flex cursor-pointer items-center gap-2 rounded-lg border border-ink-200 bg-white px-3 py-2 text-sm font-medium text-ink-700 hover:bg-ink-50',
          upload.isPending && 'pointer-events-none opacity-60')}>
          <ImageUp className="size-4" aria-hidden="true" />
          {upload.isPending ? 'Saving…' : url ? 'Change picture' : 'Upload picture'}
          <input type="file" accept="image/png,image/jpeg" className="sr-only" aria-label={`Upload your ${what}`}
            onChange={(e) => { onFile(e.target.files?.[0]); e.target.value = '' }} />
        </label>
        {url && (
          <Button size="sm" variant="ghost" onClick={() => void onRemove()} isLoading={remove.isPending}
            aria-label={back ? `Remove your ${what}` : undefined}
            leftIcon={<Trash2 className="size-4" aria-hidden="true" />}>
            Remove
          </Button>
        )}
      </div>
      <p className="mt-1.5 text-xs text-ink-600">
        {back
          ? 'PNG or JPEG, up to 2 MB, the same shape as the card. The words on the back print on a white box on top; without it, the back is plain.'
          : 'PNG or JPEG, up to 2 MB, shaped like a standing card. The photo, name and details print on top.'}
      </p>
    </fieldset>
  )
}

function colourOk(hex: string) {
  return HEX.test(hex) && contrastWithWhite(hex) >= MIN_CONTRAST
}

/** Which sections are open, by title; one not yet opened or closed has its own default. */
type OpenSections = { open: Record<string, boolean>; setOpen: (title: string, open: boolean) => void }

function DesignForm({ saved, kind, setKind, open, setOpen, startLook = null }: {
  saved: IdCardDesignView
  kind: IdCardKind
  setKind: (kind: IdCardKind) => void
  /** The ready-made design chosen with "Edit" in the gallery, shown to start with (2026-12-11). */
  startLook?: IdCardLook | null
} & OpenSections) {
  const sections: OpenSections = { open, setOpen }
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const button = useSaved()
  const { can } = useAuth()
  const [choice, setChoice] = useState<IdCardDesignChoice>(() => startLook ? withLook(choiceOf(saved), kind, startLook) : choiceOf(saved))
  const [error, setError] = useState<string | null>(null)
  const [student, setStudent] = useState<Person | null>(null)
  const [member, setMember] = useState<Person | null>(null)
  const person = kind === 'STAFF' ? member : student
  const keys = KEYS[kind]
  const colour = choice[keys.colour]
  const look = choice[keys.look]
  const back = choice[keys.back]

  const valid = colourOk(choice.brandColour) && colourOk(choice.staffBrandColour)
    && choice.fields.length > 0 && choice.staffFields.length > 0
  const changed = JSON.stringify(choice) !== JSON.stringify(choiceOf(saved))
  const ready = saved.choices.colours.find((c) => c.hex.toUpperCase() === colour.toUpperCase())

  const debounced = useDebounced(choice, 350)
  const previewable = colourOk(debounced.brandColour) && colourOk(debounced.staffBrandColour)
    && debounced.fields.length > 0 && debounced.staffFields.length > 0
  const front = useQuery({
    queryKey: ['settings', 'id-card-design', 'preview', debounced, kind, person?.id, 'FRONT'],
    queryFn: () => previewIdCardDesign(debounced, { kind, id: person?.id, side: 'FRONT' }),
    enabled: previewable,
    placeholderData: keepPreviousData,
    retry: false,
  })
  const showBack = debounced[KEYS[kind].back] && debounced[KEYS[kind].look] !== 'CLASSIC'
  const backPicture = useQuery({
    queryKey: ['settings', 'id-card-design', 'preview', debounced, kind, person?.id, 'BACK'],
    queryFn: () => previewIdCardDesign(debounced, { kind, id: person?.id, side: 'BACK' }),
    enabled: previewable && showBack,
    placeholderData: keepPreviousData,
    retry: false,
  })

  function set(patch: Partial<IdCardDesignChoice>) {
    setChoice((c) => ({ ...c, ...patch }))
  }

  function updated(view: IdCardDesignView) {
    queryClient.setQueryData(['settings', 'id-card-design'], view)
  }

  const save = useMutation({
    mutationFn: () => saveIdCardDesign(choice),
    onSuccess: (view) => button.markSavedThen(() => updated(view)),
    onError: (err) => setError(errorText(err, 'Could not save the design.')),
  })
  const reset = useMutation({
    mutationFn: resetIdCardDesign,
    onSuccess: (view) => {
      toast.success('Back to the default design: Classic navy.')
      updated(view)
    },
    onError: (err) => setError(errorText(err, 'Could not reset the design.')),
  })
  const tryPrint = useMutation({
    mutationFn: (only?: IdCardLook) => tryPrintIdCardDesign(only ? withLook(choice, kind, only) : choice, kind),
    onSuccess: (pdf) => printPdf(pdf),
    onError: (err) => setError(errorText(err, 'The sample card could not be made.')),
  })
  // "Make default" (2026-12-03): this look prints from now on; everything else stays as saved.
  const makeDefault = useMutation({
    mutationFn: (only: IdCardLook) => makeIdCardLookDefault(kind, only),
    onSuccess: (view, only) => {
      toast.success(`${LOOKS.find((l) => l.look === only)?.label} now prints on ${kind === 'STAFF' ? 'staff' : 'student'} cards.`)
      updated(view)
    },
    onError: (err) => setError(errorText(err, 'Could not make this design the default.')),
  })
  const pictureUrl = kind === 'STAFF' ? saved.staffPictureUrl : saved.studentPictureUrl
  // A saved style that prints for this kind (2026-12-03): then no ready-made look carries the Default badge.
  const defaultStyle = (kind === 'STAFF' ? saved.staffStyle : saved.studentStyle) ?? null
  const styles = useQuery({ queryKey: ['settings', 'id-card-styles'], queryFn: fetchIdCardStyles })
  const navigate = useNavigate()
  const copy = useMutation({
    mutationFn: (from: IdCardLook) => {
      const label = LOOKS.find((l) => l.look === from)?.label ?? 'Card'
      const name = copyName(label, (styles.data ?? []).filter((x) => x.kind === kind).map((x) => x.name))
      return createIdCardStyle(kind, name, optionsFrom(withLook(choice, kind, from), kind))
    },
    onSuccess: (style) => {
      toast.success(`Saved as "${style.name}". Change it as you like, then Save.`)
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
      // Copy and edit opens the copy in the style editor (step 3).
      navigate(`/id-cards/design/styles/${style.id}`)
    },
    onError: (err) => setError(errorText(err, 'The copy could not be saved.')),
  })
  const looks = LOOKS.filter((l) => l.look !== 'OWN_PICTURE' || pictureUrl)
  // One of the school's own styles prints (owner, 2026-12-11): the ready-made options below would not change it, and
  // touching them switched the screen to a ready-made design. So they are hidden, and the page says how to change it.
  const styleOn = Boolean(defaultStyle)
  const styleName = (styles.data ?? []).find((x) => x.id === defaultStyle)?.name ?? 'your own style'

  async function onMakeDefault(only: IdCardLook) {
    if (changed && !(await confirm({
      title: 'Make this the default?',
      description: 'Your other changes on this page are not saved yet and will be undone.',
      confirmLabel: 'Make default',
    }))) return
    setError(null)
    makeDefault.mutate(only)
  }

  async function onReset() {
    const ok = await confirm({
      title: 'Reset to the default design?',
      description: 'Classic navy, the logo top right, every detail, front only, on student and staff cards.',
      confirmLabel: 'Reset to default',
    })
    if (ok) {
      setError(null)
      reset.mutate()
    }
  }

  function toggle(field: IdCardField, on: boolean) {
    const which = keys.fields
    // Kept in the order the card prints them.
    const next = saved.choices[which].filter((f) => (f === field ? on : choice[which].includes(f)))
    set({ [which]: next })
  }

  return (
    <div className="space-y-4">
      <div role="tablist" aria-label="Whose cards" className="inline-flex rounded-lg border border-ink-200 bg-white p-1">
        {(['STUDENT', 'STAFF'] as const).map((k) => (
          <button key={k} type="button" role="tab" aria-selected={kind === k} onClick={() => setKind(k)}
            className={cn('rounded-md px-4 py-1.5 text-sm font-medium',
              kind === k ? 'bg-brand-600 text-white' : 'text-ink-700 hover:bg-ink-50')}>
            {k === 'STUDENT' ? 'Student cards' : 'Staff cards'}
          </button>
        ))}
      </div>
      <p className="text-sm text-ink-600" data-testid="last-changed">
        {saved.changedByName && saved.changedAt
          ? `Last changed by ${saved.changedByName} on ${showDateTime(saved.changedAt)}.`
          : 'Never changed: the default design, Classic navy.'}
      </p>
      {error && <Alert tone="danger">{error}</Alert>}

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_24rem]">
        <Card>
          <CardHeader title={kind === 'STUDENT' ? 'Student cards' : 'Staff cards'} />
          <CardBody className="space-y-3">
            <Section {...sections} title="Design" summary={looks.find((l) => l.look === look)?.label ?? ''}>
            <fieldset>
              <legend className="sr-only">Design</legend>
              <div role="radiogroup" aria-label="Design" className="grid gap-2 sm:grid-cols-2">
                {looks.map((l) => {
                  const on = !styleOn && look === l.look
                  const isDefault = !defaultStyle && saved[keys.look] === l.look
                  return (
                    <div key={l.look} data-testid={`look-card-${l.look}`} className={cn('cursor-pointer rounded-lg border',
                      on ? 'border-brand-500 bg-brand-50 ring-1 ring-brand-500' : 'border-ink-200 hover:border-ink-300')}
                      onClick={(e) => { if (!styleOn && onCardItself(e)) { set(withLook(choice, kind, l.look)); showPreview() } }}>
                      <button type="button" role="radio" aria-checked={on}
                        onClick={() => { if (!styleOn) { set(withLook(choice, kind, l.look)); showPreview() } }}
                        className="w-full p-3 pb-2 text-left">
                        <span className="flex items-center justify-between gap-2">
                          <span className="text-sm font-semibold text-ink-900">{l.label}</span>
                          {isDefault && (
                            <span className="rounded-full bg-success-50 px-2 py-0.5 text-xs font-semibold text-success-700 ring-1 ring-success-200">
                              Default
                            </span>
                          )}
                        </span>
                        <span className="mt-0.5 block text-xs text-ink-600">{l.note}</span>
                      </button>
                      <div className="flex flex-wrap gap-1 px-2 pb-2">
                        {!isDefault && (
                          <Button size="sm" variant="ghost" onClick={() => void onMakeDefault(l.look)}
                            isLoading={makeDefault.isPending && makeDefault.variables === l.look}
                            aria-label={`Make ${l.label} the default`}>
                            Make default
                          </Button>
                        )}
                        <Button size="sm" variant="ghost" onClick={() => { setError(null); tryPrint.mutate(l.look) }}
                          isLoading={tryPrint.isPending && tryPrint.variables === l.look} disabled={!valid}
                          leftIcon={<Printer className="size-3.5" aria-hidden="true" />} aria-label={`Try print ${l.label}`}>
                          Try print
                        </Button>
                        <Button size="sm" variant="ghost" onClick={() => { setError(null); copy.mutate(l.look) }}
                          isLoading={copy.isPending && copy.variables === l.look} disabled={!valid}
                          leftIcon={<Copy className="size-3.5" aria-hidden="true" />} aria-label={`Copy and edit ${l.label}`}>
                          Copy and edit
                        </Button>
                      </div>
                    </div>
                  )
                })}
              </div>
            </fieldset>

            <SavedStyles kind={kind} styles={(styles.data ?? []).filter((x) => x.kind === kind)}
              total={styles.data?.length ?? 0} starting={startingOptions(saved, kind)} defaultStyle={defaultStyle}
              hasPicture={Boolean(pictureUrl)}
              hasBackPicture={Boolean(kind === 'STAFF' ? saved.staffBackPictureUrl : saved.studentBackPictureUrl)}
              onChanged={updated} onError={setError} />
            {styleOn && (
              <Alert tone="info" title={`"${styleName}" prints on ${kind === 'STAFF' ? 'staff' : 'student'} cards`}>
                Change it with Edit under Your card styles. To print a ready-made design instead, press Make default on it above.
              </Alert>
            )}
            </Section>

            {!styleOn && (<>
            <Section {...sections} title="Colour and logo"
              summary={`${ready?.name ?? colour} · logo ${choice[keys.logo] === 'HEADER_LEFT' ? 'top left' : 'top right'}`}>
            <fieldset>
              <legend className="mb-2 text-sm font-medium text-ink-800">Colour</legend>
              <div role="radiogroup" aria-label="Colour" className="flex flex-wrap gap-2">
                {saved.choices.colours.map((c) => {
                  const on = c.hex.toUpperCase() === colour.toUpperCase()
                  return (
                    <button
                      key={c.hex}
                      type="button"
                      role="radio"
                      aria-checked={on}
                      aria-label={c.name}
                      title={c.name}
                      onClick={() => set({ [keys.colour]: c.hex })}
                      className={cn('flex size-10 items-center justify-center rounded-full ring-offset-2 ring-offset-white',
                        on ? 'ring-2 ring-ink-900' : 'ring-1 ring-ink-200 hover:ring-ink-400')}
                      style={{ backgroundColor: c.hex }}
                      data-fixed-colors
                    >
                      {on && <Check className="size-5 text-white" aria-hidden="true" />}
                    </button>
                  )
                })}
              </div>
              {saved.choices.customColour && (
                <div className="mt-3 flex flex-wrap items-end gap-3">
                  <label className="flex items-center gap-2 text-sm text-ink-700">
                    <input
                      type="color"
                      aria-label="Pick a custom colour"
                      value={HEX.test(colour) ? colour : '#000000'}
                      onChange={(e) => set({ [keys.colour]: e.target.value.toUpperCase() })}
                      className="h-10 w-12 cursor-pointer rounded border border-ink-200 bg-white"
                    />
                    {ready ? `${ready.name}, or pick your own` : 'Your own colour'}
                  </label>
                  <div className="w-32">
                    <Input
                      label="Colour code"
                      value={colour}
                      onChange={(e) => set({ [keys.colour]: e.target.value.trim() })}
                      maxLength={7}
                    />
                  </div>
                </div>
              )}
              {!colourOk(colour) && (
                <p className="mt-2 text-sm text-danger-700" role="alert">
                  {HEX.test(colour)
                    ? 'This colour is too light: the white writing on the band would be hard to read. Choose a darker colour.'
                    : 'Enter a colour code such as #0D2B54.'}
                </p>
              )}
            </fieldset>

            <fieldset>
              <legend className="mb-2 text-sm font-medium text-ink-800">Logo</legend>
              <div className="flex flex-wrap gap-4">
                {saved.choices.logoPositions.map((p) => (
                  <label key={p} className="flex items-center gap-2 text-sm text-ink-700">
                    <input
                      type="radio"
                      name="logo-position"
                      checked={choice[keys.logo] === p}
                      onChange={() => set({ [keys.logo]: p })}
                      className="size-4"
                    />
                    {p === 'HEADER_RIGHT' ? 'Top right' : 'Top left'}
                  </label>
                ))}
              </div>
            </fieldset>
            <fieldset>
              <legend className="sr-only">School name</legend>
              {/* Shown only where it applies, not greyed out (owner, 2026-12-11). */}
              {look === 'MODERN_UPRIGHT' && (
                <Pair label="School name" value={choice[keys.name] ?? 'BESIDE'} disabled={false}
                  options={[{ value: 'BESIDE', label: 'Beside the logo' }, { value: 'OWN_LINE', label: 'On its own line, larger' }]}
                  onChange={(v) => set({ [keys.name]: v })} />
              )}
              <p className="mt-1.5 text-xs text-ink-600">
                {look === 'MODERN_UPRIGHT'
                  ? 'On its own line, a long school name prints larger and in full, on up to two lines.'
                  : 'For Modern upright. Sideways cards already give the name room; Classic keeps its own.'}
              </p>
            </fieldset>
            </Section>

            <Section {...sections} title="Details" summary={`${(kind === 'STUDENT' ? choice.fields : choice.staffFields).length} of ${MAX_CARD_DETAILS} chosen`}>
            {kind === 'STUDENT' ? (
              <DetailBoxes
                legend="Details"
                note="The photo and name are always there."
                options={saved.choices.fields}
                chosen={choice.fields}
                groups={STUDENT_GROUPS}
                onToggle={toggle}
              />
            ) : (
              <DetailBoxes
                legend="Details"
                note="The photo, name and designation are always there. Never salary or Aadhaar."
                options={saved.choices.staffFields}
                chosen={choice.staffFields}
                groups={STAFF_GROUPS}
                onToggle={toggle}
              />
            )}
            </Section>

            <Section {...sections} title="Photo and text" summary={look === 'CLASSIC' ? "Classic's own"
              : `${choice[keys.shape] === 'ROUND' ? 'Round' : 'Square'} photo · ${choice[keys.size] === 'LARGE' ? 'large' : 'normal'} text`}>
            <fieldset>
              <legend className="sr-only">Photo and text</legend>
              {look !== 'CLASSIC' && (
              <div className="flex flex-wrap gap-6">
                <Pair label="Photo shape" value={choice[keys.shape] ?? 'SQUARE'} disabled={false}
                  options={[{ value: 'SQUARE', label: 'Square' }, { value: 'ROUND', label: 'Round' }]}
                  onChange={(v) => set({ [keys.shape]: v })} />
                <Pair label="Text size" value={choice[keys.size] ?? 'NORMAL'} disabled={false}
                  options={[{ value: 'NORMAL', label: 'Normal' }, { value: 'LARGE', label: 'Large' }]}
                  onChange={(v) => set({ [keys.size]: v })} />
              </div>
              )}
              {look === 'CLASSIC' && (
                <p className="mt-1.5 text-xs text-ink-600">Classic keeps its own photo and text. Choose a Modern design above to change these.</p>
              )}
            </fieldset>
            </Section>

            <Section {...sections} title="Back side" summary={back && look !== 'CLASSIC' ? 'Printed' : 'Front only'}>
            <fieldset>
              <legend className="sr-only">Back side</legend>
              <label className="flex items-start gap-3 text-sm">
                {look !== 'CLASSIC' && (
                  <input type="checkbox" className="mt-0.5 size-4" checked={back}
                    onChange={(e) => set({ [keys.back]: e.target.checked })} />
                )}
                <span>
                  <span className="font-medium text-ink-900">Print the back side</span>
                  <span className="block text-xs text-ink-600">
                    {look === 'CLASSIC'
                      ? 'Classic prints the front only. Choose a Modern design above to print a back.'
                      : kind === 'STAFF'
                        ? "The school's return address, a signature line, and the staff member's QR code."
                        : "The school's return address and a signature line."}
                  </span>
                </span>
              </label>
            </fieldset>
            </Section>

            </>)}

            <Section {...sections} title="Your pictures" defaultOpen={false}
              summary={`Front: ${pictureUrl ? 'uploaded' : 'none'} · back: ${(kind === 'STAFF' ? saved.staffBackPictureUrl : saved.studentBackPictureUrl) ? 'uploaded' : 'none'}`}>
              <OwnPicture kind={kind} url={pictureUrl ?? null} onChanged={updated} onError={setError} />
              <OwnPicture back kind={kind} url={(kind === 'STAFF' ? saved.staffBackPictureUrl : saved.studentBackPictureUrl) ?? null}
                onChanged={updated} onError={setError} />
            </Section>

            {/* Always in reach (2026-12-06): Reset, Try print and Save stay at the bottom of the screen while scrolling. */}
            {!styleOn && (
            <div className="sticky bottom-0 z-10 -mx-1 flex flex-wrap items-center justify-between gap-3 border-t border-ink-100 bg-white/95 px-1 py-3 backdrop-blur">
              <Button
                variant="secondary"
                onClick={() => void onReset()}
                isLoading={reset.isPending}
                disabled={saved.isDefault && !changed}
                leftIcon={<RotateCcw className="size-4" aria-hidden="true" />}
              >
                Reset to default
              </Button>
              <div className="flex flex-wrap items-center gap-2">
                {changed && <span className="text-xs font-medium text-warning-700">Not saved yet</span>}
                <Button
                  variant="secondary"
                  onClick={() => { setError(null); tryPrint.mutate(undefined) }}
                  isLoading={tryPrint.isPending}
                  disabled={!valid}
                  leftIcon={<Printer className="size-4" aria-hidden="true" />}
                >
                  Try print
                </Button>
                <Button
                  onClick={() => { setError(null); save.mutate() }}
                  isLoading={save.isPending}
                  saved={button.saved}
                  disabled={!valid || !changed}
                >
                  Save
                </Button>
              </div>
            </div>
            )}
          </CardBody>
        </Card>

        <Card className="h-fit" id="id-card-preview">
          <CardHeader title="Preview" />
          <CardBody className="space-y-3">
            <LogoWarning check={saved.logo} />
            {kind === 'STAFF'
              ? (can('staff:read') && <StaffPicker chosen={member} onChoose={setMember} />)
              : <StudentPicker chosen={student} onChoose={setStudent} />}
            {styleOn ? (
              <p className="rounded-lg border border-ink-200 bg-ink-50 p-3 text-sm text-ink-700">
                &quot;{styleName}&quot; prints on these cards. See it with Try print or Edit under Your card styles.
              </p>
            ) : (
            <div data-fixed-colors className="flex flex-wrap items-start justify-center gap-3 rounded-lg border border-ink-200 bg-white p-3">
              <PreviewPicture query={front} side="Front" kind={kind} person={person} />
              {showBack && <PreviewPicture query={backPicture} side="Back" kind={kind} person={person} />}
            </div>
            )}
            {changed && <p className="text-xs text-ink-600">Not saved yet: only this preview has changed.</p>}
          </CardBody>
        </Card>
      </div>
    </div>
  )
}

/** One part of the form (2026-12-06): a heading that opens and closes it, showing what is chosen when closed. */
function Section({ title, summary, defaultOpen = true, children, open: opened, setOpen: setOpened }: {
  title: string
  summary: string
  defaultOpen?: boolean
  children: ReactNode
} & OpenSections) {
  const open = opened[title] ?? defaultOpen
  const setOpen = (value: boolean) => setOpened(title, value)
  const id = useId()
  return (
    <section aria-labelledby={id} className="rounded-lg border border-ink-200">
      <h3 className="m-0">
        <button id={id} type="button" aria-expanded={open} onClick={() => setOpen(!open)}
          className="flex w-full items-center justify-between gap-3 px-4 py-3 text-left hover:bg-ink-50">
          <span className="text-sm font-semibold text-ink-900">{title}</span>
          <span className="flex min-w-0 items-center gap-2">
            {!open && <span className="truncate text-xs text-ink-600">{summary}</span>}
            <ChevronDown className={cn('size-4 shrink-0 text-ink-500 transition-transform', open && 'rotate-180')} aria-hidden="true" />
          </span>
        </button>
      </h3>
      {open && <div className="space-y-5 px-4 pb-4">{children}</div>}
    </section>
  )
}

function PreviewPicture({ query, side, kind, person }: {
  query: { data?: string; isError: boolean; isFetching: boolean; error: unknown }
  side: 'Front' | 'Back'
  kind: IdCardKind
  person: Person | null
}) {
  if (query.data) {
    return (
      <figure className="space-y-1 text-center">
        <img
          src={query.data}
          alt={`${kind === 'STAFF' ? 'Staff' : 'Student'} ID card, ${side.toLowerCase()}${person ? `, for ${person.name}` : ''}`}
          className={cn('max-h-[24rem] w-auto shadow-sm transition-opacity', query.isFetching && 'opacity-60')}
        />
        <figcaption className="text-xs text-ink-500">{side}</figcaption>
      </figure>
    )
  }
  if (query.isError) return <p className="py-10 text-sm text-danger-700">{errorText(query.error, 'The preview could not be made.')}</p>
  return <Skeleton className="h-80 w-52" />
}

/** The details in short groups (2026-12-06), so the one wanted is quick to find. */
type DetailGroup = { title: string; fields: IdCardField[] }
const STUDENT_GROUPS: DetailGroup[] = [
  { title: 'Usual', fields: ['CLASS_SECTION', 'ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL'] },
  { title: "From the student's record", fields: ['DATE_OF_BIRTH', 'ADMISSION_NUMBER', 'GENDER', 'ACADEMIC_YEAR'] },
  { title: 'Parents and contacts', fields: ['FATHER_NAME', 'MOTHER_NAME', 'PARENT_PHONE', 'EMERGENCY_CONTACT', 'STUDENT_PHONE', 'HOME_ADDRESS'] },
]
const STAFF_GROUPS: DetailGroup[] = [
  { title: 'Usual', fields: ['EMPLOYEE_ID', 'DEPARTMENT', 'BLOOD_GROUP', 'JOINING_DATE', 'VALID_TILL'] },
  { title: 'From the staff record', fields: ['DATE_OF_BIRTH', 'QUALIFICATION', 'STAFF_TYPE', 'ACADEMIC_YEAR'] },
  { title: 'Contacts', fields: ['STAFF_PHONE', 'EMAIL', 'HOME_ADDRESS'] },
]

function DetailBoxes({ legend, note, options, chosen, groups, onToggle }: {
  legend: string
  note: string
  options: IdCardField[]
  chosen: IdCardField[]
  groups: DetailGroup[]
  onToggle: (field: IdCardField, on: boolean) => void
}) {
  // Every offered detail is in a group; one the groups do not name joins the first.
  const grouped = groups.map((g, i) => ({
    ...g,
    fields: [...g.fields, ...(i === 0 ? options.filter((f) => !groups.some((x) => x.fields.includes(f))) : [])]
      .filter((f) => options.includes(f)),
  })).filter((g) => g.fields.length > 0)
  return (
    <fieldset>
      <legend className="sr-only">{legend}</legend>
      <p className="mb-2 text-xs text-ink-600">
        {note} <span className="font-medium text-ink-800">{chosen.length} of {MAX_CARD_DETAILS} chosen.</span>
      </p>
      <div className="space-y-3">
        {grouped.map((g) => (
          <div key={g.title}>
            <p className="mb-1.5 text-xs font-semibold uppercase tracking-wide text-ink-500">{g.title}</p>
            <div className="grid gap-2 sm:grid-cols-2">
              {g.fields.map((f) => (
                <label key={f} className="flex items-center gap-2 text-sm text-ink-700">
                  <input
                    type="checkbox"
                    checked={chosen.includes(f)}
                    disabled={!chosen.includes(f) && chosen.length >= MAX_CARD_DETAILS}
                    onChange={(e) => onToggle(f, e.target.checked)}
                    className="size-4"
                  />
                  {FIELD_LABELS[f]}
                </label>
              ))}
            </div>
          </div>
        ))}
      </div>
      {chosen.length === 0 && (
        <p className="mt-2 text-sm text-danger-700" role="alert">Keep at least one detail on the card.</p>
      )}
      {chosen.length >= MAX_CARD_DETAILS && (
        <p className="mt-2 text-xs text-ink-600">A card shows up to {MAX_CARD_DETAILS} details. Untick one to choose another.</p>
      )}
      {options.some((f) => PRIVATE_DETAILS.includes(f)) && (
        <p className="mt-1 text-xs text-ink-600">Phone numbers, email and addresses start off: anyone who finds a lost card can read them.</p>
      )}
    </fieldset>
  )
}

/** "Preview with": anyone working here, to see a long name or designation before printing. */
function StaffPicker({ chosen, onChoose }: { chosen: Person | null; onChoose: (member: Person | null) => void }) {
  const [search, setSearch] = useState('')
  const term = useDebounced(search.trim(), 300)
  const results = useQuery({
    queryKey: ['staff', 'id-card-preview-picker', term],
    queryFn: () => fetchStaff({ search: term, status: 'ACTIVE', size: 6 }),
    enabled: term.length >= 2,
  })

  if (chosen) {
    return (
      <div className="flex items-center justify-between gap-2 rounded-lg bg-ink-50 px-3 py-2 text-sm">
        <span className="min-w-0 truncate">Preview with <span className="font-medium text-ink-900">{chosen.name}</span></span>
        <Button size="sm" variant="ghost" onClick={() => onChoose(null)} leftIcon={<X className="size-4" aria-hidden="true" />}>
          Change
        </Button>
      </div>
    )
  }
  return (
    <div>
      <Input
        label="Preview with a staff member"
        placeholder="Type a name"
        leftIcon={<Search className="size-4" aria-hidden="true" />}
        hint="Or leave it: someone with a photo is picked for you."
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />
      {results.data && results.data.content.length > 0 && (
        <ul className="mt-1 divide-y divide-ink-100 rounded-lg border border-ink-200" aria-label="Staff found">
          {results.data.content.map((s) => (
            <li key={s.id}>
              <button
                type="button"
                className="w-full px-3 py-2 text-left text-sm hover:bg-ink-50"
                onClick={() => { onChoose({ id: s.id, name: s.fullName }); setSearch('') }}
              >
                <span className="font-medium text-ink-900">{s.fullName}</span>
                <span className="text-ink-600"> · {s.designation}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {results.data && results.data.content.length === 0 && (
        <p className="mt-1 text-xs text-ink-600">No one working here by that name.</p>
      )}
    </div>
  )
}

/** "Preview with": any student of the school, to see a long name or a missing photo before printing. */
function StudentPicker({ chosen, onChoose }: {
  chosen: Person | null
  onChoose: (student: Person | null) => void
}) {
  const [search, setSearch] = useState('')
  const term = useDebounced(search.trim(), 300)
  const results = useQuery({
    queryKey: ['students', 'id-card-preview-picker', term],
    queryFn: () => fetchStudents({ search: term, status: 'ACTIVE', size: 6 }),
    enabled: term.length >= 2,
  })

  if (chosen) {
    return (
      <div className="flex items-center justify-between gap-2 rounded-lg bg-ink-50 px-3 py-2 text-sm">
        <span className="min-w-0 truncate">Preview with <span className="font-medium text-ink-900">{chosen.name}</span></span>
        <Button size="sm" variant="ghost" onClick={() => onChoose(null)} leftIcon={<X className="size-4" aria-hidden="true" />}>
          Change
        </Button>
      </div>
    )
  }
  return (
    <div>
      <Input
        label="Preview with a student"
        placeholder="Type a name"
        leftIcon={<Search className="size-4" aria-hidden="true" />}
        hint="Or leave it: a student with a photo is picked for you."
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />
      {results.data && results.data.content.length > 0 && (
        <ul className="mt-1 divide-y divide-ink-100 rounded-lg border border-ink-200" aria-label="Students found">
          {results.data.content.map((s) => (
            <li key={s.id}>
              <button
                type="button"
                className="w-full px-3 py-2 text-left text-sm hover:bg-ink-50"
                onClick={() => { onChoose({ id: s.id, name: s.fullName }); setSearch('') }}
              >
                <span className="font-medium text-ink-900">{s.fullName}</span>
                {s.className && <span className="text-ink-600"> · {s.className}{s.sectionName ? ` ${s.sectionName}` : ''}</span>}
              </button>
            </li>
          ))}
        </ul>
      )}
      {results.data && results.data.content.length === 0 && (
        <p className="mt-1 text-xs text-ink-600">No student at school by that name.</p>
      )}
    </div>
  )
}
