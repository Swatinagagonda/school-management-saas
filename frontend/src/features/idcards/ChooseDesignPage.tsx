import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, FileClock, Pencil, Trash2, Undo2 } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  createIdCardStyle, deleteIdCardStyle, discardIdCardStyleDraft, fetchDesignerStartPreview, previewIdCardStyle, fetchDesignerTemplates,
  fetchIdCardDesign, fetchIdCardStyles, fetchLookPreview, makeIdCardLookDefault, makeIdCardStyleDefault, LOOK_LABELS,
  type DesignerTemplate, type IdCardDesignView, type IdCardKind, type IdCardLook,
} from '@/api/endpoints/idCardDesign'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { useAuth } from '@/features/auth/AuthProvider'
import { errorText } from '@/features/students/useStudentPdfs'
import { cn } from '@/lib/cn'

const READY: { look: IdCardLook; note: string }[] = [
  { look: 'CLASSIC', note: 'The card printed until now.' },
  { look: 'MODERN_UPRIGHT', note: 'A colour band and a large photo, standing.' },
  { look: 'MODERN_SIDEWAYS', note: 'Lying flat, the photo on the left.' },
  { look: 'OWN_PICTURE', note: 'Your picture fills the card.' },
]

/**
 * ID card management › Choose design (owner, 2026-12-11: arranged around what a school does): every design in one
 * gallery, as pictures -- the ready-made designs, the school's own cards and the twenty templates -- each with "Use for
 * student cards" (or staff cards) and Edit. What prints now is marked. The detailed options of a ready-made design are
 * behind its Edit.
 */
export function ChooseDesignPage() {
  const { can } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const [kind, setKind] = useState<IdCardKind>('STUDENT')
  const [error, setError] = useState<string | null>(null)
  const design = useQuery({ queryKey: ['settings', 'id-card-design'], queryFn: fetchIdCardDesign })
  const styles = useQuery({ queryKey: ['settings', 'id-card-styles'], queryFn: fetchIdCardStyles })
  const templates = useQuery({ queryKey: ['settings', 'id-card-templates'], queryFn: fetchDesignerTemplates })
  const word = kind === 'STAFF' ? 'staff' : 'student'

  function updated(view: IdCardDesignView) {
    queryClient.setQueryData(['settings', 'id-card-design'], view)
    void queryClient.invalidateQueries({ queryKey: ['id-cards'] })
  }
  const useLook = useMutation({
    mutationFn: (look: IdCardLook) => makeIdCardLookDefault(kind, look),
    onSuccess: (view, look) => { updated(view); toast.success(`${LOOK_LABELS[look]} now prints on ${word} cards.`) },
    onError: (err) => setError(errorText(err, 'Could not change the design.')),
  })
  const useStyle = useMutation({
    mutationFn: (style: { id: string; name: string }) => makeIdCardStyleDefault(style.id),
    onSuccess: (view, style) => { updated(view); toast.success(`"${style.name}" now prints on ${word} cards.`) },
    onError: (err) => setError(errorText(err, 'Could not change the design.')),
  })
  // A template becomes the school's own card the first time it is used or edited (owner, 2026-12-12): one card per
  // template and kind, edited with the same options as a ready-made design.
  const DEFAULT_DETAILS = kind === 'STAFF' ? ['EMPLOYEE_ID', 'DEPARTMENT', 'BLOOD_GROUP', 'VALID_TILL'] : ['ROLL_NUMBER', 'BLOOD_GROUP', 'VALID_TILL']
  // A template's own card stays its card after things are moved on it by hand (2026-12-12); one not yet moved first.
  const cardOf = (t: DesignerTemplate) => {
    const all = (styles.data ?? []).filter((s) => s.kind === kind && s.options.base === t.id)
    return all.find((s) => !s.options.layout) ?? all[0]
  }
  async function ensureCard(t: DesignerTemplate) {
    const had = cardOf(t)
    if (had) return had
    const made = await createIdCardStyle(kind, `${t.name} (${word})`, {
      base: t.id, mainColour: t.mainColour, secondColour: t.secondColour, details: DEFAULT_DETAILS as never,
    })
    await queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
    return made
  }
  // A ready-made design is edited the same way (owner, 2026-12-12): its own card, drawn by that design.
  const lookCardOf = (look: IdCardLook) => (styles.data ?? []).find((s) => s.kind === kind && s.options.base === look && !s.options.layout)
  const fromLook = useMutation({
    mutationFn: async ({ look, then }: { look: IdCardLook; then: 'use' | 'edit' }) => {
      let card = lookCardOf(look)
      if (!card && then === 'use') {
        updated(await makeIdCardLookDefault(kind, look))
        return { card: null, look, then }
      }
      if (!card) {
        const d = saved!
        const staff = kind === 'STAFF'
        const logo = staff ? d.staffLogoPosition : d.logoPosition
        card = await createIdCardStyle(kind, `${LOOK_LABELS[look]} (${word})`, {
          base: look,
          orientation: look === 'MODERN_SIDEWAYS' ? 'SIDEWAYS' : 'UPRIGHT',
          background: look === 'OWN_PICTURE' ? 'PICTURE' : 'PLAIN',
          mainColour: staff ? d.staffBrandColour : d.brandColour,
          details: staff ? d.staffFields : d.fields,
          logoPosition: logo === 'HEADER_LEFT' ? 'LEFT' : 'RIGHT',
          photoShape: (staff ? d.staffPhotoShape : d.photoShape) === 'ROUND' ? 'ROUND' : 'SQUARE',
          back: look !== 'CLASSIC' && Boolean(staff ? d.staffBack : d.back),
        })
        await queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
      }
      if (then === 'use') updated(await makeIdCardStyleDefault(card.id))
      return { card, look, then }
    },
    onSuccess: ({ card, look, then }) => {
      if (then === 'edit' && card) navigate(`/id-cards/design/styles/${card.id}`)
      else toast.success(`${LOOK_LABELS[look]} now prints on ${word} cards.`)
    },
    onError: (err) => setError(errorText(err, 'Could not change the design.')),
  })
  const fromTemplate = useMutation({
    mutationFn: async ({ template, then }: { template: DesignerTemplate; then: 'use' | 'edit' }) => {
      const card = await ensureCard(template)
      if (then === 'use') updated(await makeIdCardStyleDefault(card.id))
      return { card, then }
    },
    onSuccess: ({ card, then }) => {
      if (then === 'edit') navigate(`/id-cards/design/styles/${card.id}`)
      else toast.success(`${card.name.replace(/ \((student|staff)\)$/, '')} now prints on ${word} cards.`)
    },
    onError: (err) => setError(errorText(err, 'The template could not be used.')),
  })
  // Drafts (owner, 2026-12-12: "should show here after clicking save as draft"): each its own tile under Your own
  // cards, in its draft look; never printed until saved.
  const discard = useMutation({
    mutationFn: (id: string) => discardIdCardStyleDraft(id),
    onSuccess: () => { void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] }); toast.success('Draft thrown away.') },
    onError: (err) => setError(errorText(err, 'Could not throw the draft away.')),
  })
  const remove = useMutation({
    mutationFn: (id: string) => deleteIdCardStyle(id),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] }),
    onError: (err) => setError(errorText(err, 'Could not delete this card.')),
  })

  const saved = design.data
  const inUseStyle = saved ? (kind === 'STAFF' ? saved.staffStyle : saved.studentStyle) ?? null : null
  const inUseLook = saved ? (kind === 'STAFF' ? saved.staffLook : saved.look) : null
  const hasPicture = Boolean(kind === 'STAFF' ? saved?.staffPictureUrl : saved?.studentPictureUrl)
  // Cards made from a template or a ready-made design show on that tile, not again here.
  const onTiles = new Set((templates.data ?? []).map((t) => cardOf(t)?.id).filter(Boolean))
  const mine = (styles.data ?? []).filter((s) => s.kind === kind && !onTiles.has(s.id)
    && !(s.options.base && !s.options.layout && !/^T\d\d$/.test(s.options.base)))
  const drafts = (styles.data ?? []).filter((s) => s.kind === kind && s.draft)
  const busy = useLook.isPending || useStyle.isPending || fromTemplate.isPending || fromLook.isPending

  return (
    <PageContainer>
      <PageHeader title="Choose design" description="Pick how your ID cards look. The one marked In use prints." />
      {error && <Alert tone="danger" className="mb-4">{error}</Alert>}
      <div role="radiogroup" aria-label="Which cards" className="mb-5 inline-flex overflow-hidden rounded-lg border border-ink-200">
        {(['STUDENT', ...(can('staff:read') ? ['STAFF' as const] : [])] as IdCardKind[]).map((k) => (
          <button key={k} type="button" role="radio" aria-checked={kind === k} onClick={() => { setKind(k); setError(null) }}
            className={cn('px-4 py-2 text-sm font-medium', kind === k ? 'bg-brand-600 text-white' : 'bg-white text-ink-800 hover:bg-ink-50')}>
            {k === 'STAFF' ? 'Staff cards' : 'Student cards'}
          </button>
        ))}
      </div>
      {design.isPending && <Skeleton className="h-96 w-full" />}
      {design.isError && <ErrorState message="The ID card designs could not be loaded." onRetry={() => void design.refetch()} />}
      {saved && (
        <div className="space-y-8">
          <Section title="Templates" note="Pick one and use it, or press Edit. On a template, Edit changes its colours and details and lets you move anything by hand.">
            {READY.filter((r) => r.look !== 'OWN_PICTURE' || hasPicture).map((r) => {
              const card = lookCardOf(r.look)
              const inUse = card ? inUseStyle === card.id : !inUseStyle && inUseLook === r.look
              return (
                <Item key={r.look} kind={kind} draft={Boolean(card?.draft)} picture={() => fetchLookPreview(kind, card ? `STYLE:${card.id}` : r.look)}
                  pictureKey={['look', r.look, card?.id ?? '', card?.changedAt ?? '']} title={LOOK_LABELS[r.look]} note={r.note} inUse={inUse}>
                  {!inUse && <Button size="sm" disabled={busy} onClick={() => fromLook.mutate({ look: r.look, then: 'use' })}>Use for {word} cards</Button>}
                  <Button size="sm" variant="secondary" disabled={busy} leftIcon={<Pencil className="size-3.5" aria-hidden="true" />}
                    onClick={() => fromLook.mutate({ look: r.look, then: 'edit' })} aria-label={`Edit ${LOOK_LABELS[r.look]}`}>
                    Edit
                  </Button>
                </Item>
              )
            })}
            {(templates.data ?? []).map((t) => {
              const card = cardOf(t)
              const inUse = Boolean(card) && inUseStyle === card!.id
              return (
                <Item key={t.id} kind={kind} draft={Boolean(card?.draft)} sideways={t.sideways} inUse={inUse} title={t.name} note={t.sideways ? 'Lying flat' : 'Standing'}
                  picture={() => (card ? fetchLookPreview(kind, `STYLE:${card.id}`) : fetchDesignerStartPreview(kind, t.id))}
                  pictureKey={['template', t.id, card?.id ?? '', card?.changedAt ?? '']}>
                  {!inUse && <Button size="sm" disabled={busy} onClick={() => fromTemplate.mutate({ template: t, then: 'use' })}>Use for {word} cards</Button>}
                  <Button size="sm" variant="secondary" disabled={busy} leftIcon={<Pencil className="size-3.5" aria-hidden="true" />}
                    onClick={() => fromTemplate.mutate({ template: t, then: 'edit' })} aria-label={`Edit ${t.name}`}>Edit</Button>
                </Item>
              )
            })}
          </Section>

          <Section title="Your own cards" note={mine.length || drafts.length
            ? 'Cards your school drew by hand or styled itself, and drafts not printed yet.' : 'None yet.'}>
            {drafts.map((s) => (
              <Item key={`draft-${s.id}`} kind={kind} draft testId={`draft-${s.draft!.name}`}
                picture={() => previewIdCardStyle(kind, s.draft!.options, 'FRONT')} pictureKey={['draft', s.id, s.draft!.savedAt]}
                sideways={s.draft!.options.layout ? s.draft!.options.layout.widthMm > s.draft!.options.layout.heightMm : s.draft!.options.orientation === 'SIDEWAYS'}
                title={s.draft!.name} note={`Draft, saved ${new Date(s.draft!.savedAt).toLocaleString()}`}>
                <Button size="sm" leftIcon={<FileClock className="size-3.5" aria-hidden="true" />}
                  onClick={() => navigate(`/id-cards/design/styles/${s.id}`)} aria-label={`Continue editing the draft ${s.draft!.name}`}>
                  Continue editing
                </Button>
                <Button size="sm" variant="dangerGhost" disabled={discard.isPending} leftIcon={<Undo2 className="size-3.5" aria-hidden="true" />}
                  aria-label={`Discard the draft ${s.draft!.name}`}
                  onClick={async () => {
                    if (await confirm({ title: `Throw away the draft "${s.draft!.name}"?`,
                      description: 'The card goes back to how it was last saved.', confirmLabel: 'Discard draft', tone: 'danger' })) discard.mutate(s.id)
                  }}>Discard draft</Button>
              </Item>
            ))}
            {mine.map((s) => {
              const inUse = inUseStyle === s.id
              return (
                <Item key={s.id} kind={kind} picture={() => fetchLookPreview(kind, `STYLE:${s.id}`)} pictureKey={['style', s.id, s.changedAt ?? '']}
                  title={s.name} note={s.options.layout ? 'Drawn by hand' : 'Your style'} inUse={inUse}>
                  {!inUse && <Button size="sm" disabled={busy} onClick={() => useStyle.mutate({ id: s.id, name: s.name })}>Use for {word} cards</Button>}
                  <Button size="sm" variant="secondary" leftIcon={<Pencil className="size-3.5" aria-hidden="true" />}
                    onClick={() => navigate(`/id-cards/design/styles/${s.id}`)} aria-label={`Edit ${s.name}`}>Edit</Button>
                  {!inUse && (
                    <Button size="sm" variant="dangerGhost" aria-label={`Delete ${s.name}`} leftIcon={<Trash2 className="size-3.5" aria-hidden="true" />}
                      onClick={async () => {
                        if (await confirm({ title: `Delete "${s.name}"?`, confirmLabel: 'Delete', tone: 'danger' })) remove.mutate(s.id)
                      }}>Delete</Button>
                  )}
                </Item>
              )
            })}
          </Section>

        </div>
      )}
    </PageContainer>
  )
}

function Section({ title, note, children }: { title: string; note: string; children: ReactNode }) {
  return (
    <section aria-label={title}>
      <h2 className="text-base font-semibold text-ink-900">{title}</h2>
      <p className="mb-3 text-sm text-ink-600">{note}</p>
      <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5">{children}</ul>
    </section>
  )
}

/** One design in the gallery: its picture on a sample card, its name, In use when it prints, and its buttons. */
function Item({ kind, picture, pictureKey, title, note, inUse = false, sideways = false, draft = false, testId, children }: {
  kind: IdCardKind
  picture: () => Promise<string>
  pictureKey: readonly unknown[]
  title: string
  note: string
  inUse?: boolean
  sideways?: boolean
  /** Changes saved as a draft, not printed yet (2026-12-12). */
  draft?: boolean
  testId?: string
  children: ReactNode
}) {
  const image = useQuery({ queryKey: ['id-card-gallery', kind, ...pictureKey], queryFn: picture, staleTime: 5 * 60_000, retry: false })
  return (
    <li className={cn('flex flex-col rounded-xl border bg-white p-3', inUse ? 'border-success-400 ring-1 ring-success-300' : 'border-ink-200')}
      data-testid={testId ?? `gallery-${title}`}>
      <div data-fixed-colors className={cn('flex items-center justify-center rounded-lg bg-ink-50 p-2', sideways ? 'h-32' : 'h-44')}>
        {image.data
          ? <img src={image.data} alt={`${title}, a sample card`} className="max-h-full max-w-full rounded shadow-sm" />
          : image.isError ? <span className="text-xs text-ink-500">No picture</span>
            : <span className="h-full w-2/3 animate-pulse rounded bg-ink-100" />}
      </div>
      <div className="mt-2 flex items-start justify-between gap-2">
        <div className="min-w-0">
          <p className="truncate text-sm font-semibold text-ink-900">{title}</p>
          <p className="text-xs text-ink-600">{note}</p>
        </div>
        <span className="flex shrink-0 flex-col items-end gap-1">
        {draft && (
          <span className="inline-flex items-center rounded-full bg-warning-50 px-2 py-0.5 text-xs font-semibold text-warning-700 ring-1 ring-warning-200"
            title="Changes saved as a draft; printing uses the card as last saved.">
            Draft
          </span>
        )}
        {inUse && (
          <span className="inline-flex shrink-0 items-center gap-1 rounded-full bg-success-50 px-2 py-0.5 text-xs font-semibold text-success-700 ring-1 ring-success-200">
            <CheckCircle2 className="size-3" aria-hidden="true" /> In use
          </span>
        )}
        </span>
      </div>
      <div className="mt-auto flex flex-wrap gap-1.5 pt-2">{children}</div>
    </li>
  )
}
