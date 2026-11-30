import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Copy, Pencil, Plus, Printer, Star, Trash2 } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  blankCardDesign,
  copyCardDesign,
  deleteCardDesign,
  fetchCardDesignPreview,
  fetchCardDesigns,
  fetchTryPrint,
  makeDefaultCardDesign,
  type CardDesignSummary,
  type CardKind,
  type CardSide,
} from '@/api/endpoints/idCardDesigns'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { printPdf } from '@/lib/printPdf'

const KINDS: { kind: CardKind; label: string }[] = [
  { kind: 'STUDENT', label: 'Student cards' },
  { kind: 'STAFF', label: 'Staff cards' },
]

function message(error: unknown, fallback: string) {
  return error instanceof ApiError ? error.message : fallback
}

/** "54 × 85.6 mm · front & back" */
export function sizeLine(d: CardDesignSummary): string {
  const mm = (v: number) => String(Math.round(v * 10) / 10)
  return `${mm(d.widthMm)} × ${mm(d.heightMm)} mm · ${d.twoSided ? 'front & back' : 'front only'}`
}

/**
 * ID cards › Design (owner, 2026-11-30, step A): the ready-made designs and the school's own, for student cards
 * and staff cards apart. Copy one to change it, start a blank card, choose the one that prints, try a print.
 * The school admin only (school:configure); the server checks.
 */
export function CardDesignsPage() {
  const [kind, setKind] = useState<CardKind>('STUDENT')
  const queryClient = useQueryClient()
  const toast = useToast()
  const query = useQuery({ queryKey: ['id-card-designs', kind], queryFn: () => fetchCardDesigns(kind) })
  const refresh = (list?: CardDesignSummary[]) => {
    if (list) queryClient.setQueryData(['id-card-designs', kind], list)
    else void queryClient.invalidateQueries({ queryKey: ['id-card-designs', kind] })
  }
  const blank = useMutation({
    mutationFn: (portrait: boolean) => blankCardDesign(kind, portrait),
    onSuccess: (d) => {
      refresh()
      toast.success(`"${d.name}" added. Open it to design the card.`)
    },
    onError: (e) => toast.error(message(e, 'The blank card could not be added.')),
  })

  return (
    <PageContainer>
      <PageHeader title="ID card designs" description="Choose the design that prints, or copy one and make it yours." />
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div role="tablist" aria-label="Whose cards" className="inline-flex rounded-lg border border-ink-200 bg-white p-1">
          {KINDS.map((k) => (
            <button key={k.kind} type="button" role="tab" aria-selected={kind === k.kind}
              className={`rounded-md px-3 py-1.5 text-sm font-medium ${kind === k.kind ? 'bg-brand-600 text-white' : 'text-ink-700 hover:bg-ink-50'}`}
              onClick={() => setKind(k.kind)}>
              {k.label}
            </button>
          ))}
        </div>
        <div className="flex flex-wrap gap-2">
          <Button variant="secondary" size="sm" leftIcon={<Plus className="size-4" aria-hidden="true" />}
            isLoading={blank.isPending && blank.variables === true} onClick={() => blank.mutate(true)}>
            Blank upright
          </Button>
          <Button variant="secondary" size="sm" leftIcon={<Plus className="size-4" aria-hidden="true" />}
            isLoading={blank.isPending && blank.variables === false} onClick={() => blank.mutate(false)}>
            Blank sideways
          </Button>
        </div>
      </div>
      <p className="mb-4 text-sm text-ink-600">The design marked Default is the one that prints, unless you choose another when printing.</p>

      {query.isPending ? (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {[0, 1, 2].map((i) => <Skeleton key={i} className="h-80 w-full" />)}
        </div>
      ) : query.isError ? (
        <ErrorState message={message(query.error, 'The designs could not be loaded.')} onRetry={() => void query.refetch()} />
      ) : (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {query.data.map((d) => <DesignCard key={d.id} kind={kind} design={d} onChanged={refresh} />)}
        </div>
      )}
    </PageContainer>
  )
}

function DesignCard({ kind, design, onChanged }: {
  kind: CardKind
  design: CardDesignSummary
  onChanged: (list?: CardDesignSummary[]) => void
}) {
  const toast = useToast()
  const confirm = useConfirm()
  const copy = useMutation({
    mutationFn: () => copyCardDesign(kind, design.id),
    onSuccess: (d) => {
      onChanged()
      toast.success(`"${d.name}" added. You can change it in the designer.`)
    },
    onError: (e) => toast.error(message(e, 'The design could not be copied.')),
  })
  const makeDefault = useMutation({
    mutationFn: () => makeDefaultCardDesign(kind, design.id),
    onSuccess: (list) => {
      onChanged(list)
      toast.success(`"${design.name}" now prints for ${kind === 'STAFF' ? 'staff' : 'student'} cards.`)
    },
    onError: (e) => toast.error(message(e, 'The default could not be changed.')),
  })
  const tryPrint = useMutation({
    mutationFn: () => fetchTryPrint(kind, design.id),
    onSuccess: (pdf) => printPdf(pdf),
    onError: (e) => toast.error(message(e, 'The sample card could not be made.')),
  })
  const remove = useMutation({
    mutationFn: () => deleteCardDesign(kind, design.id),
    onSuccess: (list) => {
      onChanged(list)
      toast.success(`"${design.name}" deleted.`)
    },
    onError: (e) => toast.error(message(e, 'The design could not be deleted.')),
  })

  async function askDelete() {
    const ok = await confirm({
      title: `Delete "${design.name}"?`,
      description: design.isDefault ? 'It is the design that prints now. Classic will print instead.' : 'This cannot be undone.',
      confirmLabel: 'Delete design',
      tone: 'danger',
    })
    if (ok) remove.mutate()
  }

  return (
    <Card>
      <CardBody className="space-y-3">
        <div className={`flex min-h-48 items-center justify-center gap-3 rounded-lg bg-ink-50 p-3 ${design.portrait ? '' : 'flex-col sm:flex-row'}`}>
          <SidePicture kind={kind} design={design} side="FRONT" />
          {design.twoSided && <SidePicture kind={kind} design={design} side="BACK" />}
        </div>
        <div className="flex items-start justify-between gap-2">
          <div className="min-w-0">
            <h3 className="truncate font-semibold text-ink-900">{design.name}</h3>
            <p className="text-xs text-ink-500">{sizeLine(design)}</p>
          </div>
          <div className="flex shrink-0 gap-1">
            {design.isDefault && <Badge tone="brand">Default</Badge>}
            {design.builtIn && <Badge tone="neutral">Ready-made</Badge>}
          </div>
        </div>
        {design.description && <p className="text-xs text-ink-600">{design.description}</p>}
        <div className="flex flex-wrap gap-2">
          {design.classic ? (
            <Link to="/id-cards/design/classic"
              className="inline-flex min-h-9 items-center gap-1.5 rounded-lg bg-ink-900 px-3 text-sm font-medium text-white hover:bg-ink-800">
              <Pencil className="size-4" aria-hidden="true" /> Change colour and details
            </Link>
          ) : (
            <Button size="sm" leftIcon={<Copy className="size-4" aria-hidden="true" />} isLoading={copy.isPending}
              onClick={() => copy.mutate()}>
              Copy and edit
            </Button>
          )}
          {!design.isDefault && (
            <Button size="sm" variant="secondary" leftIcon={<Star className="size-4" aria-hidden="true" />}
              isLoading={makeDefault.isPending} onClick={() => makeDefault.mutate()}>
              Make default
            </Button>
          )}
          <Button size="sm" variant="secondary" leftIcon={<Printer className="size-4" aria-hidden="true" />}
            isLoading={tryPrint.isPending} onClick={() => tryPrint.mutate()}>
            Try print
          </Button>
          {!design.builtIn && (
            <Button size="sm" variant="dangerGhost" aria-label={`Delete ${design.name}`} isLoading={remove.isPending}
              onClick={() => void askDelete()}>
              <Trash2 className="size-4" aria-hidden="true" />
            </Button>
          )}
        </div>
      </CardBody>
    </Card>
  )
}

/** One side of a design on a sample card, fetched as a picture. */
function SidePicture({ kind, design, side }: { kind: CardKind; design: CardDesignSummary; side: CardSide }) {
  const query = useQuery({
    queryKey: ['id-card-designs', kind, design.id, 'preview', side],
    queryFn: () => fetchCardDesignPreview(kind, design.id, side),
    staleTime: 5 * 60_000,
  })
  const url = query.data
  useEffect(() => () => {
    if (url) URL.revokeObjectURL(url)
  }, [url])
  const box = design.portrait ? 'h-44 w-28' : 'h-28 w-44'
  if (query.isPending) return <Skeleton className={box} />
  if (query.isError || !url) return <div className={`${box} rounded-md border border-dashed border-ink-200`} />
  return (
    <img src={url} alt={`${design.name}, ${side === 'BACK' ? 'back' : 'front'}, on a sample card`}
      className={`${box} rounded-md object-contain shadow-sm`} />
  )
}
