import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, RotateCcw, Search, X } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  contrastWithWhite,
  fetchIdCardDesign,
  MIN_CONTRAST,
  previewIdCardDesign,
  resetIdCardDesign,
  saveIdCardDesign,
  type IdCardDesignChoice,
  type IdCardDesignView,
  type IdCardField,
  type LogoCheck,
} from '@/api/endpoints/idCardDesign'
import { fetchStudents } from '@/api/endpoints/students'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Input } from '@/components/ui/Input'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'
import { showDateTime } from '@/lib/dates'
import { useSaved } from '@/lib/useSaved'

const FIELD_LABELS: Record<IdCardField, string> = {
  CLASS_SECTION: 'Class & section',
  ROLL_NUMBER: 'Roll number',
  BLOOD_GROUP: 'Blood group',
  VALID_TILL: 'Valid till',
}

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
 * The school's own ID card design: colour, logo corner, which details
 * print, and a preview on a real student before saving. What may be chosen
 * comes from the server, which also checks every save.
 */
export function IdCardDesignPage() {
  const design = useQuery({ queryKey: ['settings', 'id-card-design'], queryFn: fetchIdCardDesign })

  return (
    <PageContainer>
      <PageHeader
        title="ID card design"
        description="How your school's student ID cards look. Every card uses it."
      />
      {design.isPending && <Skeleton className="h-96 w-full" />}
      {design.isError && <ErrorState message="The ID card design could not be loaded." onRetry={() => void design.refetch()} />}
      {/* Fresh from each save or reset, so the form always starts from what is saved. */}
      {design.data && <DesignForm key={JSON.stringify(design.data)} saved={design.data} />}
    </PageContainer>
  )
}

function DesignForm({ saved }: { saved: IdCardDesignView }) {
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const button = useSaved()
  const [choice, setChoice] = useState<IdCardDesignChoice>({
    brandColour: saved.brandColour, logoPosition: saved.logoPosition, fields: saved.fields,
  })
  const [error, setError] = useState<string | null>(null)
  const [student, setStudent] = useState<{ id: string; name: string } | null>(null)

  const colourOk = HEX.test(choice.brandColour) && contrastWithWhite(choice.brandColour) >= MIN_CONTRAST
  const valid = colourOk && choice.fields.length > 0
  const changed = choice.brandColour.toUpperCase() !== saved.brandColour.toUpperCase()
    || choice.logoPosition !== saved.logoPosition
    || choice.fields.join() !== saved.fields.join()
  const ready = saved.choices.colours.find((c) => c.hex.toUpperCase() === choice.brandColour.toUpperCase())

  const debounced = useDebounced(choice, 350)
  const preview = useQuery({
    queryKey: ['settings', 'id-card-design', 'preview', debounced, student?.id],
    queryFn: () => previewIdCardDesign(debounced, student?.id),
    enabled: HEX.test(debounced.brandColour) && contrastWithWhite(debounced.brandColour) >= MIN_CONTRAST
      && debounced.fields.length > 0,
    placeholderData: keepPreviousData,
    retry: false,
  })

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

  async function onReset() {
    const ok = await confirm({
      title: 'Reset to the default design?',
      description: 'Classic navy, the logo top right, and every detail on the card.',
      confirmLabel: 'Reset to default',
    })
    if (ok) {
      setError(null)
      reset.mutate()
    }
  }

  function toggle(field: IdCardField, on: boolean) {
    // Kept in the order the card prints them.
    const next = saved.choices.fields.filter((f) => (f === field ? on : choice.fields.includes(f)))
    setChoice({ ...choice, fields: next })
  }

  return (
    <div className="space-y-4">
      <p className="text-sm text-ink-600" data-testid="last-changed">
        {saved.changedByName && saved.changedAt
          ? `Last changed by ${saved.changedByName} on ${showDateTime(saved.changedAt)}.`
          : 'Never changed: the default design, Classic navy.'}
      </p>
      {error && <Alert tone="danger">{error}</Alert>}

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
        <Card>
          <CardHeader title="Your design" />
          <CardBody className="space-y-6">
            <fieldset>
              <legend className="mb-2 text-sm font-medium text-ink-800">Brand colour</legend>
              <div role="radiogroup" aria-label="Brand colour" className="flex flex-wrap gap-2">
                {saved.choices.colours.map((c) => {
                  const on = c.hex.toUpperCase() === choice.brandColour.toUpperCase()
                  return (
                    <button
                      key={c.hex}
                      type="button"
                      role="radio"
                      aria-checked={on}
                      aria-label={c.name}
                      title={c.name}
                      onClick={() => setChoice({ ...choice, brandColour: c.hex })}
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
                      value={HEX.test(choice.brandColour) ? choice.brandColour : '#000000'}
                      onChange={(e) => setChoice({ ...choice, brandColour: e.target.value.toUpperCase() })}
                      className="h-10 w-12 cursor-pointer rounded border border-ink-200 bg-white"
                    />
                    {ready ? `${ready.name}, or pick your own` : 'Your own colour'}
                  </label>
                  <div className="w-32">
                    <Input
                      label="Colour code"
                      value={choice.brandColour}
                      onChange={(e) => setChoice({ ...choice, brandColour: e.target.value.trim() })}
                      maxLength={7}
                    />
                  </div>
                </div>
              )}
              {!colourOk && (
                <p className="mt-2 text-sm text-danger-700" role="alert">
                  {HEX.test(choice.brandColour)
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
                      checked={choice.logoPosition === p}
                      onChange={() => setChoice({ ...choice, logoPosition: p })}
                      className="size-4"
                    />
                    {p === 'HEADER_RIGHT' ? 'Top right' : 'Top left'}
                  </label>
                ))}
              </div>
            </fieldset>

            <fieldset>
              <legend className="mb-2 text-sm font-medium text-ink-800">Details on the card</legend>
              <p className="mb-2 text-xs text-ink-600">
                The photo and name are always there. Date of birth, admission number and parents' details never are.
              </p>
              <div className="grid gap-2 sm:grid-cols-2">
                {saved.choices.fields.map((f) => (
                  <label key={f} className="flex items-center gap-2 text-sm text-ink-700">
                    <input
                      type="checkbox"
                      checked={choice.fields.includes(f)}
                      onChange={(e) => toggle(f, e.target.checked)}
                      className="size-4"
                    />
                    {FIELD_LABELS[f]}
                  </label>
                ))}
              </div>
              {choice.fields.length === 0 && (
                <p className="mt-2 text-sm text-danger-700" role="alert">Keep at least one detail on the card.</p>
              )}
            </fieldset>

            <div className="flex flex-wrap justify-between gap-3 border-t border-ink-100 pt-4">
              <Button
                variant="secondary"
                onClick={() => void onReset()}
                isLoading={reset.isPending}
                disabled={saved.isDefault && !changed}
                leftIcon={<RotateCcw className="size-4" aria-hidden="true" />}
              >
                Reset to default
              </Button>
              <Button
                onClick={() => { setError(null); save.mutate() }}
                isLoading={save.isPending}
                saved={button.saved}
                disabled={!valid || !changed}
              >
                Save changes
              </Button>
            </div>
          </CardBody>
        </Card>

        <Card className="h-fit">
          <CardHeader title="Preview" />
          <CardBody className="space-y-3">
            <LogoWarning check={saved.logo} />
            <StudentPicker chosen={student} onChoose={setStudent} />
            <div data-fixed-colors className="flex justify-center rounded-lg border border-ink-200 bg-white p-3">
              {preview.data ? (
                <img
                  src={preview.data}
                  alt={`ID card preview${student ? ` for ${student.name}` : ''}`}
                  className={cn('max-h-[28rem] w-auto shadow-sm transition-opacity', preview.isFetching && 'opacity-60')}
                />
              ) : preview.isError ? (
                <p className="py-10 text-sm text-danger-700">{errorText(preview.error, 'The preview could not be made.')}</p>
              ) : (
                <Skeleton className="h-96 w-60" />
              )}
            </div>
            {changed && <p className="text-xs text-ink-600">Not saved yet: only this preview has changed.</p>}
          </CardBody>
        </Card>
      </div>
    </div>
  )
}

/** "Preview with": any student of the school, to see a long name or a missing photo before printing. */
function StudentPicker({ chosen, onChoose }: {
  chosen: { id: string; name: string } | null
  onChoose: (student: { id: string; name: string } | null) => void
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
