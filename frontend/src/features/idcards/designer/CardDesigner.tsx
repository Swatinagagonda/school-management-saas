import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  AlignCenter, AlignLeft, AlignRight, ArrowDown, ArrowUp, Bold, Copy, Eye, EyeOff, Italic, Lock, Redo2, RotateCw,
  Trash2, Underline, Undo2, Unlock,
} from 'lucide-react'
import { useCallback, useEffect, useRef, useState, type PointerEvent as ReactPointerEvent, type ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  changeIdCardStyle, fetchIdCardDesign, fetchTemplateLayout, previewIdCardStyle, saveAndUseIdCardStyle, MAX_CARD_DETAILS,
  type CardLayer, type CardLayerType, type CardLayout, type IdCardDesignView, type IdCardStyle, type IdCardStyleOptions,
} from '@/api/endpoints/idCardDesign'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'
import { errorText } from '@/features/students/useStudentPdfs'
import { designable, FIELD_LABELS, FIELDS, ICON_LABELS, itemLabel, newId, newLayer, round, SCALE, snap, TYPE_LABELS } from './designerModel'
import { mergeTemplate } from './templateMerge'
import { ColourMenu } from './ColourMenu'
import { CARD_THEMES } from '../cardThemes'
import { startOf, useStyleDraft } from '../useStyleDraft'

type Side = 'FRONT' | 'BACK'
type Snap = { layout: CardLayout; opts: IdCardStyleOptions }
type Gesture = { mode: 'move' | 'rotate' | string; id: string; px: number; py: number; start: CardLayer }

const SWATCHES = ['#111827', '#FFFFFF', '#0D2B54', '#7A1F2B', '#1F4E3D', '#F2B705', '#B91C1C', '#6B7280']
const HANDLES = ['nw', 'n', 'ne', 'e', 'se', 's', 'sw', 'w'] as const

/**
 * The free card designer (owner, 2026-12-11, like sdev's ID card maker): every item placed by hand. Drag to move,
 * handles to resize and turn, double-click text to type, snap to the card's edges and middle; an Add menu, the
 * selected item's own font, size, bold/italic/underline, colour, alignment, fill and border; layers, front and back,
 * undo and redo. The picture under the handles is the server's own drawing of the card, so what is seen prints.
 */
export function CardDesigner({ style }: { style: IdCardStyle }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()
  const design = useQuery({ queryKey: ['settings', 'id-card-design'], queryFn: fetchIdCardDesign })
  // A draft saved earlier (2026-12-12) is where editing starts again.
  const start = startOf(style)
  const [name, setName] = useState(start.name)
  const [layout, setLayout] = useState<CardLayout>(() => (start.options.layout ?? style.options.layout) as CardLayout)
  // Undo and redo take the template's colours and details back with the card (2026-12-12 check).
  const [past, setPast] = useState<Snap[]>([])
  const [future, setFuture] = useState<Snap[]>([])
  const [side, setSide] = useState<Side>('FRONT')
  const [selected, setSelected] = useState<string | null>(null)
  const [guides, setGuides] = useState<{ v: number[]; h: number[] }>({ v: [], h: [] })
  const [error, setError] = useState<string | null>(null)
  const [savedLayout, setSavedLayout] = useState(() => JSON.stringify(style.options.layout))
  // Made from a template (owner, 2026-12-12: colours and details and moving by hand in one): its colours, details,
  // photo shape and back side are changed here too; the template is drawn again and what was moved by hand stays.
  // A template, or a ready-made design (owner, 2026-12-12: "make same as template"): the same designer for both.
  const fromTemplate = designable(style.options.base)
  const readyMade = fromTemplate && !/^T\d\d$/.test(style.options.base ?? '')
  const classic = style.options.base === 'CLASSIC'
  // My own picture (owner, 2026-12-12: "only keep option that only like template"): the picture gives the colours,
  // so only what changes it is offered.
  const ownPicture = style.options.base === 'OWN_PICTURE'
  const [opts, setOpts] = useState<IdCardStyleOptions>(() => ({ ...start.options, layout: undefined }))
  const [savedOpts, setSavedOpts] = useState(() => JSON.stringify({ ...style.options, layout: undefined }))
  const redraw = useMutation({
    mutationFn: async (next: IdCardStyleOptions) => {
      const [before, after] = await Promise.all([fetchTemplateLayout(style.kind, opts), fetchTemplateLayout(style.kind, next)])
      return { next, merged: mergeTemplate(before, after, layout) }
    },
    onSuccess: ({ next, merged }) => { setOpts(next); commit(merged); if (!merged.back) setSide('FRONT') },
    onError: (err) => setError(errorText(err, 'The card could not be drawn with that choice.')),
  })
  const gesture = useRef<Gesture | null>(null)
  // The card is shown whole, never cut off (owner, 2026-12-12): smaller when the space beside the panels is narrow.
  const [room, setRoom] = useState<number | null>(null)
  const watch = useRef<ResizeObserver | null>(null)
  const area = useCallback((node: HTMLDivElement | null) => {
    watch.current?.disconnect()
    if (!node || typeof ResizeObserver === 'undefined') return
    watch.current = new ResizeObserver(([entry]) => setRoom(entry!.contentRect.width))
    watch.current.observe(node)
  }, [])
  const textInput = useRef<HTMLInputElement>(null)
  const staff = style.kind === 'STAFF'
  // Millimetres to pixels: the designer's own scale, made smaller to fit (the area's own padding leaves room for the handles).
  const k = room ? Math.max(2, Math.min(SCALE, (room - 8) / layout.widthMm)) : SCALE
  const draft = useStyleDraft(style, { name, options: { ...opts, layout } }, (saved) => {
    void (async () => {
      const back = (saved.options.layout ?? await fetchTemplateLayout(style.kind, saved.options)) as CardLayout
      setName(saved.name)
      setOpts({ ...saved.options, layout: undefined })
      setLayout(back)
      setPast([])
      setFuture([])
    })().catch((err) => setError(errorText(err, 'The card could not be drawn again.')))
  }, setError)
  const choose = (patch: Partial<IdCardStyleOptions>) => { setError(null); redraw.mutate({ ...opts, ...patch }) }
  const changed = JSON.stringify(layout) !== savedLayout || name !== style.name || JSON.stringify(opts) !== savedOpts
  const layers = (side === 'BACK' ? layout.back : layout.front) ?? []
  const current = layers.find((l) => l.id === selected) ?? null

  const debounced = useDebounced(layout, 350)
  const preview = useQuery({
    queryKey: ['id-card-designer', style.id, debounced, side],
    queryFn: () => previewIdCardStyle(style.kind, { ...opts, layout: debounced }, side),
    placeholderData: keepPreviousData,
    retry: false,
  })

  /** A change worth undoing: the layout before it goes on the undo list. */
  const commit = useCallback((next: CardLayout) => {
    setPast((p) => [...p.slice(-49), { layout, opts }])
    setFuture([])
    setLayout(next)
  }, [layout, opts])

  function withSide(next: CardLayer[], base: CardLayout = layout): CardLayout {
    return side === 'BACK' ? { ...base, back: next } : { ...base, front: next }
  }
  function change(id: string, patch: Partial<CardLayer>, live = false) {
    const moved = 'x' in patch || 'y' in patch || 'w' in patch || 'h' in patch
    const next = withSide(layers.map((l) => (l.id === id ? (moved ? keepOnCard({ ...l, ...patch }, layout) : { ...l, ...patch }) : l)))
    if (live) setLayout(next)
    else commit(next)
  }
  function add(type: CardLayerType, extra: Partial<CardLayer> = {}) {
    const item = newLayer(type, layout, extra)
    // The own picture goes underneath everything else.
    const next = type === 'PICTURE' || type === 'BACK_PICTURE' ? [item, ...layers] : [...layers, item]
    commit(withSide(next))
    setSelected(item.id)
  }
  function remove(id: string) {
    commit(withSide(layers.filter((l) => l.id !== id)))
    setSelected(null)
  }
  function duplicate(id: string) {
    const item = layers.find((l) => l.id === id)
    if (!item) return
    const copy = { ...item, id: newId(), x: round(item.x + 2), y: round(item.y + 2) }
    commit(withSide([...layers, copy]))
    setSelected(copy.id)
  }
  function move(id: string, by: number) {
    const i = layers.findIndex((l) => l.id === id)
    const j = Math.max(0, Math.min(layers.length - 1, i + by))
    if (i < 0 || i === j) return
    const next = [...layers]
    const [item] = next.splice(i, 1)
    next.splice(j, 0, item!)
    commit(withSide(next))
  }
  function undo() {
    if (!past.length) return
    const back = past[past.length - 1]!
    setFuture((f) => [{ layout, opts }, ...f])
    setLayout(back.layout)
    setOpts(back.opts)
    setPast((p) => p.slice(0, -1))
  }
  function redo() {
    if (!future.length) return
    const next = future[0]!
    setPast((p) => [...p, { layout, opts }])
    setLayout(next.layout)
    setOpts(next.opts)
    setFuture((f) => f.slice(1))
  }

  // Keys: Delete, arrows to nudge (Shift: 2 mm), Ctrl+Z / Ctrl+Y, Ctrl+D to duplicate.
  useEffect(() => {
    function onKey(e: KeyboardEvent) {
      const typing = e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement || e.target instanceof HTMLSelectElement
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'z') { e.preventDefault(); if (e.shiftKey) redo(); else undo(); return }
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'y') { e.preventDefault(); redo(); return }
      if (typing || !current || current.locked) return
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'd') { e.preventDefault(); duplicate(current.id); return }
      if (e.key === 'Delete' || e.key === 'Backspace') { e.preventDefault(); remove(current.id); return }
      const step = e.shiftKey ? 2 : 0.5
      const by = { ArrowLeft: [-step, 0], ArrowRight: [step, 0], ArrowUp: [0, -step], ArrowDown: [0, step] }[e.key]
      if (by) { e.preventDefault(); change(current.id, { x: round(current.x + by[0]!), y: round(current.y + by[1]!) }) }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  })

  function startGesture(e: ReactPointerEvent, layer: CardLayer, mode: string) {
    e.stopPropagation()
    setSelected(layer.id)
    if (layer.locked) return
    ;(e.target as Element).setPointerCapture?.(e.pointerId)
    setPast((p) => [...p.slice(-49), { layout, opts }])
    setFuture([])
    gesture.current = { mode, id: layer.id, px: e.clientX, py: e.clientY, start: layer }
  }
  function onPointerMove(e: ReactPointerEvent) {
    const g = gesture.current
    if (!g) return
    const dx = (e.clientX - g.px) / k
    const dy = (e.clientY - g.py) / k
    const s = g.start
    if (g.mode === 'move') {
      const snapped = snap(s.x + dx, s.y + dy, s.w, s.h, layout)
      setGuides(snapped.guides)
      change(g.id, { x: round(snapped.x), y: round(snapped.y) }, true)
    } else if (g.mode === 'rotate') {
      const box = (e.currentTarget as HTMLElement).getBoundingClientRect()
      const cx = box.left + (s.x + s.w / 2) * k
      const cy = box.top + (s.y + s.h / 2) * k
      let angle = (Math.atan2(e.clientY - cy, e.clientX - cx) * 180) / Math.PI + 90
      angle = ((angle % 360) + 360) % 360
      // Snaps to the nearest 15 degrees when close, so straight is easy to get back to.
      const near = Math.round(angle / 15) * 15
      if (Math.abs(angle - near) < 4) angle = near
      change(g.id, { rotation: Math.round(angle) % 360 }, true)
    } else {
      let { x, y, w, h } = s
      if (g.mode.includes('e')) w = Math.max(1, s.w + dx)
      if (g.mode.includes('s')) h = Math.max(s.type === 'LINE' ? 0.2 : 1, s.h + dy)
      if (g.mode.includes('w')) { w = Math.max(1, s.w - dx); x = s.x + (s.w - w) }
      if (g.mode.includes('n')) { h = Math.max(1, s.h - dy); y = s.y + (s.h - h) }
      change(g.id, { x: round(x), y: round(y), w: round(w), h: round(h) }, true)
    }
  }
  function endGesture() {
    gesture.current = null
    setGuides({ v: [], h: [] })
  }

  const save = useMutation({
    mutationFn: () => changeIdCardStyle(style.id, name.trim(), { ...opts, layout }),
    onSuccess: () => {
      setSavedLayout(JSON.stringify(layout))
      setSavedOpts(JSON.stringify(opts))
      draft.cleared()
      toast.success(`"${name.trim()}" is saved.`)
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
    },
    onError: (err) => setError(errorText(err, 'The card could not be saved.')),
  })
  const use = useMutation({
    mutationFn: () => saveAndUseIdCardStyle(style.id, name.trim(), { ...opts, layout }),
    onSuccess: (view) => {
      draft.cleared()
      queryClient.setQueryData(['settings', 'id-card-design'], view)
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
      toast.success(`"${name.trim()}" now prints on ${staff ? 'staff' : 'student'} cards.`)
      navigate('/id-cards/design')
    },
    onError: (err) => setError(errorText(err, 'The card could not be saved.')),
  })

  async function onBack() {
    if (draft.unsaved && !(await confirm({ title: 'Leave without saving?', description: 'Your changes to this card are not saved.',
      confirmLabel: 'Leave', tone: 'danger' }))) return
    navigate('/id-cards/design')
  }

  const hasPicture = Boolean(staff ? design.data?.staffPictureUrl : design.data?.studentPictureUrl)
  const hasBackPicture = Boolean(staff ? design.data?.staffBackPictureUrl : design.data?.studentBackPictureUrl)
  const W = layout.widthMm * k
  const H = layout.heightMm * k

  return (
    <div className="space-y-4">
      {error && <Alert tone="danger">{error}</Alert>}
      {draft.banner}
      <div className="flex flex-wrap items-end gap-3">
        <label className="block text-sm font-medium text-ink-700">
          Name
          <input value={name} maxLength={60} onChange={(e) => setName(e.target.value)}
            className="mt-1 block h-10 w-64 rounded-lg border border-ink-200 px-3 text-sm" />
        </label>
        <span className="pb-2.5 text-xs text-ink-600">{staff ? 'Staff cards' : 'Student cards'} · {readyMade ? 'from a ready-made design' : fromTemplate ? 'from a template' : 'drawn by hand'}</span>
      </div>

      {/* The ribbon, as in a word processor (owner, 2026-12-12): what changes the whole card, across the top. */}
      <div role="toolbar" aria-label="Card ribbon" aria-busy={redraw.isPending}
        className="flex flex-wrap items-stretch divide-x divide-ink-100 rounded-xl border border-ink-200 bg-white shadow-sm">
        <RibbonGroup label="Edit">
          <Button variant="secondary" size="sm" onClick={undo} disabled={!past.length} aria-label="Undo"
            leftIcon={<Undo2 className="size-4" aria-hidden="true" />}>Undo</Button>
          <Button variant="secondary" size="sm" onClick={redo} disabled={!future.length} aria-label="Redo"
            leftIcon={<Redo2 className="size-4" aria-hidden="true" />}>Redo</Button>
        </RibbonGroup>
        {fromTemplate && (
          <RibbonGroup label="Colours">
            <ColourMenu label={ownPicture ? 'Photo frame and class' : 'Main colour'} value={opts.mainColour ?? '#0D2B54'}
              disabled={redraw.isPending} onChange={(v) => choose({ mainColour: v })}
              pairs={ownPicture ? undefined : CARD_THEMES.map((t) => ({ name: t.name, main: t.mainColour, second: t.secondColour }))}
              onPair={ownPicture ? undefined : (p) => choose({ mainColour: p.main, secondColour: p.second })} />
            {!ownPicture && (
              <ColourMenu label="Second colour" value={opts.secondColour ?? '#F2B705'} disabled={redraw.isPending}
                onChange={(v) => choose({ secondColour: v })} />
            )}
          </RibbonGroup>
        )}
        <RibbonGroup label="Card">
          {!ownPicture && <ColourMenu label="Background" value={layout.background} onChange={(v) => commit({ ...layout, background: v })} />}
          <div className="flex flex-col gap-1.5">
            <select value={layout.font} aria-label="Card font" className="h-8 rounded-lg border border-ink-200 px-2 text-sm"
              onChange={(e) => commit({ ...layout, font: e.target.value as CardLayout['font'] })}>
              <option value="NOTO_SANS">Noto Sans</option>
              <option value="NOTO_SERIF">Noto Serif</option>
            </select>
            {/* Classic is printed on one side only, as it always was. */}
            {!classic && <label className="flex items-center gap-2 text-sm">
              <input type="checkbox" checked={fromTemplate ? Boolean(opts.back) : layout.back !== null} disabled={redraw.isPending}
                onChange={(e) => {
                  if (fromTemplate) { choose({ back: e.target.checked }); return }
                  commit({ ...layout, back: e.target.checked ? [] : null })
                  if (!e.target.checked) setSide('FRONT')
                }} />
              Print a back side
            </label>}
            {ownPicture && opts.back && hasBackPicture && (
              <label className="flex items-center gap-2 text-sm">
                <input type="checkbox" checked={opts.backBackground === 'PICTURE'} disabled={redraw.isPending}
                  onChange={(e) => choose({ backBackground: e.target.checked ? 'PICTURE' : 'PLAIN' })} />
                My back picture behind it
              </label>
            )}
          </div>
        </RibbonGroup>
        {readyMade && (
          <RibbonGroup label="Header">
            {ownPicture && (
              <label className="flex items-center gap-2 text-sm">
                <input type="checkbox" checked={Boolean(opts.pictureHeader)} disabled={redraw.isPending}
                  onChange={(e) => choose({ pictureHeader: e.target.checked })} />
                School name and logo on the picture
              </label>
            )}
            {(!ownPicture || opts.pictureHeader) && (<>
            <select aria-label="Logo" disabled={redraw.isPending} className="h-8 rounded-lg border border-ink-200 px-2 text-sm"
              value={opts.logoPosition === 'LEFT' ? 'LEFT' : 'RIGHT'}
              onChange={(e) => choose({ logoPosition: e.target.value as 'LEFT' | 'RIGHT' })}>
              <option value="LEFT">Logo on the left</option>
              <option value="RIGHT">Logo on the right</option>
            </select>
            {!classic && (
              <select aria-label="School name" disabled={redraw.isPending} className="h-8 rounded-lg border border-ink-200 px-2 text-sm"
                value={opts.schoolName === 'OWN_LINE' ? 'OWN_LINE' : 'BESIDE_LOGO'}
                onChange={(e) => choose({ schoolName: e.target.value === 'OWN_LINE' ? 'OWN_LINE' : undefined })}>
                <option value="BESIDE_LOGO">Name beside the logo</option>
                <option value="OWN_LINE">Name on its own line</option>
              </select>
            )}
            {ownPicture && (
              <ColourMenu label="Name colour" value={opts.headerColour ?? '#FFFFFF'} disabled={redraw.isPending}
                onChange={(v) => choose({ headerColour: v })} />
            )}
            </>)}
          </RibbonGroup>
        )}
        {fromTemplate && !classic && (
          <RibbonGroup label="Photo">
            <select aria-label="Photo shape" disabled={redraw.isPending} className="h-8 rounded-lg border border-ink-200 px-2 text-sm"
              value={opts.photoShape === 'ROUND' || opts.photoShape === 'SQUARE' ? opts.photoShape : 'TEMPLATE'}
              onChange={(e) => choose({ photoShape: e.target.value === 'TEMPLATE' ? undefined : e.target.value as 'ROUND' | 'SQUARE' })}>
              <option value="TEMPLATE">{readyMade ? 'Square' : <>Template&apos;s own shape</>}</option>
              <option value="ROUND">Round</option>
              {!readyMade && <option value="SQUARE">Square</option>}
            </select>
          </RibbonGroup>
        )}
      </div>

      <div className="grid gap-4 xl:grid-cols-[16rem_minmax(0,1fr)_20rem]">
        <div className="h-fit space-y-4">
        {fromTemplate && <TemplateDetails kind={style.kind} design={design.data} options={opts} busy={redraw.isPending} onChange={choose}
          rows={readyMade ? MAX_CARD_DETAILS : layout.widthMm > layout.heightMm ? 4 : 3} classLine={readyMade} />}
        {/* Add, and the card's own settings. */}
        <Card className="h-fit">
          <CardHeader title="Add" />
          <CardBody className="space-y-3">
            <div className="grid grid-cols-2 gap-1.5">
              <AddButton onClick={() => add('TEXT')}>Text</AddButton>
              <AddButton onClick={() => add('FIELD', { field: 'SCHOOL_NAME', name: 'School name', size: 10, bold: true })}>School name</AddButton>
              <AddButton onClick={() => add('PHOTO')}>Photo</AddButton>
              <AddButton onClick={() => add('LOGO')}>Logo</AddButton>
              <AddButton onClick={() => add('SIGNATURE')}>Signature</AddButton>
              <AddButton onClick={() => add('RECT')}>Box</AddButton>
              <AddButton onClick={() => add('CIRCLE')}>Circle</AddButton>
              <AddButton onClick={() => add('LINE')}>Line</AddButton>
              {staff && <AddButton onClick={() => add('QR')}>QR code</AddButton>}
              {staff && <AddButton onClick={() => add('BARCODE')}>Barcode</AddButton>}
              {side === 'FRONT' && hasPicture && <AddButton onClick={() => add('PICTURE')}>Own picture</AddButton>}
              {side === 'BACK' && hasBackPicture && <AddButton onClick={() => add('BACK_PICTURE')}>Back picture</AddButton>}
            </div>
            {!fromTemplate && <label className="block text-xs font-medium text-ink-700">
              Detail
              <select aria-label="Add a detail" value="" className="mt-1 block h-9 w-full rounded-lg border border-ink-200 px-2 text-sm"
                onChange={(e) => { if (e.target.value) add('FIELD', { field: e.target.value, name: FIELD_LABELS[e.target.value] }) }}>
                <option value="">Add a detail…</option>
                {FIELDS[style.kind].map((f) => <option key={f} value={f}>{FIELD_LABELS[f]}</option>)}
              </select>
            </label>}
            <label className="block text-xs font-medium text-ink-700">
              Icon
              <select aria-label="Add an icon" value="" className="mt-1 block h-9 w-full rounded-lg border border-ink-200 px-2 text-sm"
                onChange={(e) => { if (e.target.value) add('ICON', { icon: e.target.value as CardLayer['icon'], name: ICON_LABELS[e.target.value as keyof typeof ICON_LABELS] }) }}>
                <option value="">Add an icon…</option>
                {Object.entries(ICON_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
              </select>
            </label>
            {!staff && <p className="text-xs text-ink-600">Student cards never carry a QR code or barcode.</p>}
          </CardBody>
        </Card>
        </div>

        {/* The card: the server's drawing, with handles on top. */}
        <Card>
          <CardBody className="space-y-3">
            <div className="flex flex-wrap items-center gap-2">
              <div role="radiogroup" aria-label="Side" className="flex overflow-hidden rounded-lg border border-ink-200">
                {(['FRONT', 'BACK'] as const).map((s) => (
                  <button key={s} type="button" role="radio" aria-checked={side === s} disabled={s === 'BACK' && layout.back === null}
                    onClick={() => { setSide(s); setSelected(null) }}
                    className={cn('px-3 py-1.5 text-sm', side === s ? 'bg-brand-600 text-white' : 'bg-white text-ink-800 disabled:text-ink-300')}>
                    {s === 'FRONT' ? 'Front' : 'Back'}
                  </button>
                ))}
              </div>
              <span className="text-xs text-ink-600">Drag to move · corners to resize · the round handle turns · double-click text to type</span>
            </div>
            {/* Clicking anywhere outside the card leaves nothing selected, so the card shows clean. */}
            <div ref={area} className="flex overflow-hidden rounded-lg bg-ink-100 px-6 py-8" data-fixed-colors
              data-testid="designer-area" onPointerDown={() => setSelected(null)}>
              {/* Nothing selected: everything is trimmed to the card's edge, so only the card shows (owner, 2026-12-12).
                  An item selected: its handles may reach past the edge, to be grabbed. */}
              <div className={cn('relative m-auto shrink-0 select-none shadow-md', !selected && 'overflow-hidden')} style={{ width: W, height: H, borderRadius: layout.cornerMm * k }}
                data-testid="designer-card" onPointerMove={onPointerMove} onPointerUp={endGesture} onPointerLeave={endGesture}
                onPointerDown={(e) => { e.stopPropagation(); setSelected(null) }}>
                {preview.data
                  ? <img src={preview.data} alt={`${side === 'FRONT' ? 'Front' : 'Back'} of the card as it will print`}
                      className="pointer-events-none absolute inset-0 size-full" style={{ borderRadius: layout.cornerMm * k }} />
                  : <div className="absolute inset-0 bg-white" style={{ borderRadius: layout.cornerMm * k }} />}
                {guides.v.map((g) => <div key={`v${g}`} className="pointer-events-none absolute inset-y-0 w-px bg-pink-500" style={{ left: g * k }} />)}
                {guides.h.map((g) => <div key={`h${g}`} className="pointer-events-none absolute inset-x-0 h-px bg-pink-500" style={{ top: g * k }} />)}
                {layers.map((l) => {
                  const on = l.id === selected
                  return (
                    <div key={l.id} data-testid={`item-${l.id}`} role="button" tabIndex={-1} aria-label={`${itemLabel(l)} on the card`}
                      onPointerDown={(e) => startGesture(e, l, 'move')}
                      onDoubleClick={() => { if (l.type === 'TEXT') setTimeout(() => textInput.current?.focus(), 0) }}
                      className={cn('absolute', l.hidden && 'opacity-40', on ? 'outline outline-2 outline-brand-500'
                        : 'outline-dashed outline-1 outline-transparent hover:outline-brand-300', l.locked ? 'cursor-default' : 'cursor-move')}
                      style={{ left: l.x * k, top: l.y * k, width: Math.max(4, l.w * k), height: Math.max(4, l.h * k),
                        transform: l.rotation ? `rotate(${l.rotation}deg)` : undefined }}>
                      {on && !l.locked && (
                        <>
                          {HANDLES.map((hd) => (
                            <span key={hd} onPointerDown={(e) => startGesture(e, l, hd)} aria-hidden="true"
                              className="absolute size-2.5 rounded-sm border border-brand-600 bg-white"
                              style={{
                                left: hd.includes('w') ? -5 : hd.includes('e') ? 'calc(100% - 5px)' : 'calc(50% - 5px)',
                                top: hd.includes('n') ? -5 : hd.includes('s') ? 'calc(100% - 5px)' : 'calc(50% - 5px)',
                                cursor: `${hd}-resize`,
                              }} />
                          ))}
                          <span onPointerDown={(e) => startGesture(e, l, 'rotate')} title="Turn"
                            className="absolute left-1/2 -top-6 flex size-4 -translate-x-1/2 cursor-grab items-center justify-center rounded-full border border-brand-600 bg-white">
                            <RotateCw className="size-2.5 text-brand-700" aria-hidden="true" />
                          </span>
                        </>
                      )}
                    </div>
                  )
                })}
              </div>
            </div>
            {preview.isError && <Alert tone="danger">{errorText(preview.error, 'The card could not be drawn.')}</Alert>}
          </CardBody>
        </Card>

        {/* The selected item, and the layers. */}
        <div className="space-y-4">
          <Card>
            <CardHeader title={current ? itemLabel(current) : 'Select an item'} />
            <CardBody className="space-y-3">
              {!current && <p className="text-sm text-ink-600">Click an item on the card, or add one.</p>}
              {current && <Inspector layer={current} kind={style.kind} textInput={textInput} shapeOnRibbon={fromTemplate}
                onChange={(patch) => change(current.id, patch)} />}
              {current && (
                <div className="flex flex-wrap gap-1.5 border-t border-ink-100 pt-3">
                  <IconButton label="Bring forward" onClick={() => move(current.id, 1)}><ArrowUp className="size-4" /></IconButton>
                  <IconButton label="Send backward" onClick={() => move(current.id, -1)}><ArrowDown className="size-4" /></IconButton>
                  <IconButton label="Duplicate" onClick={() => duplicate(current.id)}><Copy className="size-4" /></IconButton>
                  <IconButton label={current.locked ? 'Unlock' : 'Lock'} onClick={() => change(current.id, { locked: !current.locked })}>
                    {current.locked ? <Unlock className="size-4" /> : <Lock className="size-4" />}
                  </IconButton>
                  <IconButton label={current.hidden ? 'Show' : 'Hide'} onClick={() => change(current.id, { hidden: !current.hidden })}>
                    {current.hidden ? <Eye className="size-4" /> : <EyeOff className="size-4" />}
                  </IconButton>
                  <IconButton label="Delete" danger onClick={() => remove(current.id)}><Trash2 className="size-4" /></IconButton>
                </div>
              )}
            </CardBody>
          </Card>
          <Card>
            <CardHeader title="Layers" description="Top of the list is in front." />
            <CardBody className="p-0">
              <ul className="max-h-72 divide-y divide-ink-100 overflow-y-auto" aria-label="Layers">
                {[...layers].reverse().map((l) => (
                  <li key={l.id}>
                    <button type="button" onClick={() => setSelected(l.id)}
                      className={cn('flex w-full items-center justify-between px-4 py-2 text-left text-sm',
                        l.id === selected ? 'bg-brand-50 font-medium text-brand-800' : 'hover:bg-ink-50')}>
                      <span className="truncate">{itemLabel(l)}</span>
                      <span className="text-xs text-ink-500">{l.hidden ? 'hidden' : l.locked ? 'locked' : TYPE_LABELS[l.type]}</span>
                    </button>
                  </li>
                ))}
                {layers.length === 0 && <li className="px-4 py-3 text-sm text-ink-600">Nothing on this side yet.</li>}
              </ul>
            </CardBody>
          </Card>
        </div>
      </div>

      <div className="flex justify-end gap-2 border-t border-ink-100 pt-4">
        <Button variant="secondary" onClick={() => void onBack()}>Back to Design</Button>
        {draft.button}
        <Button variant="secondary" onClick={() => { setError(null); save.mutate() }} isLoading={save.isPending}
          disabled={!changed || !name.trim() || use.isPending}>Save</Button>
        <Button onClick={() => { setError(null); use.mutate() }} isLoading={use.isPending} disabled={!name.trim() || save.isPending}>
          Use for printing
        </Button>
      </div>
    </div>
  )
}

/**
 * An item moved, resized, nudged or typed into place stays on the card (owner, 2026-12-12: "dont allow cut off card
 * at grey area"): one that fits stays wholly inside; one bigger than the card (a template's big curve) keeps
 * covering it edge to edge rather than leaving a gap.
 */
function keepOnCard(l: CardLayer, card: CardLayout): CardLayer {
  const along = (at: number, size: number, room: number) => Math.min(Math.max(at, Math.min(0, room - size)), Math.max(0, room - size))
  return { ...l, x: round(along(l.x, l.w, card.widthMm)), y: round(along(l.y, l.h, card.heightMm)) }
}

/** The selected item's settings: place and turn; text, font and colour; fill and border; which icon or detail. */
function Inspector({ layer, kind, onChange, textInput, shapeOnRibbon = false }: {
  layer: CardLayer
  kind: IdCardStyle['kind']
  /** A template card's photo shape is chosen on the ribbon, once (2026-12-12 check: not in two places). */
  shapeOnRibbon?: boolean
  onChange: (patch: Partial<CardLayer>) => void
  textInput: React.RefObject<HTMLInputElement | null>
}) {
  const isText = layer.type === 'TEXT' || layer.type === 'FIELD'
  const isShape = layer.type === 'RECT' || layer.type === 'CIRCLE' || layer.type === 'LINE' || layer.type === 'PHOTO'
  return (
    <div className="space-y-3 text-sm">
      {layer.type === 'TEXT' && (
        <label className="block text-xs font-medium text-ink-700">
          Text
          <input ref={textInput} value={layer.text ?? ''} maxLength={120} aria-label="Text on the card"
            onChange={(e) => onChange({ text: e.target.value })}
            className="mt-1 block h-9 w-full rounded-lg border border-ink-200 px-2 text-sm" />
        </label>
      )}
      {layer.type === 'FIELD' && (
        <label className="block text-xs font-medium text-ink-700">
          Detail
          <select value={layer.field ?? 'NAME'} aria-label="Which detail" onChange={(e) => onChange({ field: e.target.value, name: FIELD_LABELS[e.target.value] })}
            className="mt-1 block h-9 w-full rounded-lg border border-ink-200 px-2 text-sm">
            {FIELDS[kind].map((f) => <option key={f} value={f}>{FIELD_LABELS[f]}</option>)}
          </select>
        </label>
      )}
      {layer.type === 'ICON' && (
        <label className="block text-xs font-medium text-ink-700">
          Icon
          <select value={layer.icon ?? 'STAR'} aria-label="Which icon" onChange={(e) => onChange({ icon: e.target.value as CardLayer['icon'] })}
            className="mt-1 block h-9 w-full rounded-lg border border-ink-200 px-2 text-sm">
            {Object.entries(ICON_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </label>
      )}
      {isText && (
        <>
          <div className="flex flex-wrap items-center gap-2">
            <select value={layer.font ?? ''} aria-label="Font" onChange={(e) => onChange({ font: (e.target.value || null) as CardLayer['font'] })}
              className="h-9 rounded-lg border border-ink-200 px-2 text-sm">
              <option value="">Card font</option>
              <option value="NOTO_SANS">Noto Sans</option>
              <option value="NOTO_SERIF">Noto Serif</option>
            </select>
            <label className="flex items-center gap-1 text-xs text-ink-700">
              Size
              <NumberBox min={3} max={40} step={0.5} value={layer.size || 8} label="Text size"
                onCommit={(n) => onChange({ size: n })} className="h-9 w-16" />
            </label>
          </div>
          <div className="flex flex-wrap gap-1.5">
            <Toggle label="Bold" on={layer.bold} onClick={() => onChange({ bold: !layer.bold })}><Bold className="size-4" /></Toggle>
            <Toggle label="Italic" on={layer.italic} onClick={() => onChange({ italic: !layer.italic })}><Italic className="size-4" /></Toggle>
            <Toggle label="Underline" on={layer.underline} onClick={() => onChange({ underline: !layer.underline })}><Underline className="size-4" /></Toggle>
            <span className="w-2" />
            <Toggle label="Align left" on={layer.align === 'LEFT'} onClick={() => onChange({ align: 'LEFT' })}><AlignLeft className="size-4" /></Toggle>
            <Toggle label="Centre" on={layer.align === 'CENTER'} onClick={() => onChange({ align: 'CENTER' })}><AlignCenter className="size-4" /></Toggle>
            <Toggle label="Align right" on={layer.align === 'RIGHT'} onClick={() => onChange({ align: 'RIGHT' })}><AlignRight className="size-4" /></Toggle>
          </div>
          <ColourRow label="Text colour" value={layer.color ?? '#111827'} onChange={(v) => onChange({ color: v })} />
        </>
      )}
      {(isShape || layer.type === 'ICON') && layer.type !== 'LINE' && layer.type !== 'PHOTO' && (
        <ColourRow label={layer.type === 'ICON' ? 'Colour' : 'Fill'} value={layer.fill ?? '#FFFFFF'} onChange={(v) => onChange({ fill: v })} />
      )}
      {isShape && (
        <>
          <ColourRow label={layer.type === 'LINE' ? 'Line colour' : 'Border'} value={layer.stroke ?? '#111827'} onChange={(v) => onChange({ stroke: v })} />
          <label className="flex items-center gap-2 text-xs text-ink-700">
            {layer.type === 'LINE' ? 'Thickness (mm)' : 'Border (mm)'}
            <NumberBox min={0} max={5} step={0.1} value={layer.strokeWidth} label="Border thickness"
              onCommit={(n) => onChange({ strokeWidth: n })} className="h-8 w-16" />
          </label>
        </>
      )}
      {(layer.type === 'RECT' || layer.type === 'PHOTO') && (
        <label className="flex items-center gap-2 text-xs text-ink-700">
          Rounded corners (mm)
          <NumberBox min={0} max={20} step={0.5} value={layer.radius} label="Rounded corners"
            onCommit={(n) => onChange({ radius: n })} className="h-8 w-16" />
        </label>
      )}
      {layer.type === 'PHOTO' && shapeOnRibbon && <p className="text-xs text-ink-600">Photo shape: on the ribbon above.</p>}
      {layer.type === 'PHOTO' && !shapeOnRibbon && (
        <div className="flex gap-1.5">
          <Toggle label="Square photo" on={layer.shape !== 'CIRCLE'} onClick={() => onChange({ shape: 'RECT' })}>Square</Toggle>
          <Toggle label="Round photo" on={layer.shape === 'CIRCLE'} onClick={() => onChange({ shape: 'CIRCLE' })}>Round</Toggle>
        </div>
      )}
      <div className="grid grid-cols-2 gap-2 border-t border-ink-100 pt-3">
        {([['x', 'Left'], ['y', 'Top'], ['w', 'Width'], ['h', 'Height'], ['rotation', 'Turn °']] as const).map(([key, label]) => (
          <label key={key} className="flex items-center justify-between gap-2 text-xs text-ink-700">
            {label}
            <NumberBox step={key === 'rotation' ? 1 : 0.5} value={layer[key]} label={label} className="h-8 w-20"
              min={key === 'w' || key === 'h' ? 0.2 : undefined}
              onCommit={(n) => onChange({ [key]: key === 'rotation' ? ((Math.round(n) % 360) + 360) % 360 : round(n) })} />
          </label>
        ))}
      </div>
    </div>
  )
}

/**
 * A number box that can be cleared and typed into (2026-12-12 check: clearing a box used to jump back to a default
 * at once, so typing 12 into Size gave 812). Only a number in range is taken; leaving the box shows the value in use.
 */
function NumberBox({ value, label, min, max, step, className, onCommit }: {
  value: number
  label: string
  min?: number
  max?: number
  step: number
  className: string
  onCommit: (n: number) => void
}) {
  const [text, setText] = useState<string | null>(null)
  return (
    <input type="number" inputMode="decimal" min={min} max={max} step={step} aria-label={label}
      value={text ?? String(value)}
      onFocus={() => setText(String(value))}
      onBlur={() => setText(null)}
      onChange={(e) => {
        setText(e.target.value)
        const n = Number(e.target.value)
        if (e.target.value.trim() === '' || Number.isNaN(n)) return
        if ((min !== undefined && n < min) || (max !== undefined && n > max)) return
        onCommit(n)
      }}
      className={cn('rounded-lg border border-ink-200 px-2 text-sm', className)} />
  )
}

function ColourRow({ label, value, onChange }: { label: string; value: string; onChange: (v: string) => void }) {
  return (
    <div>
      <p className="mb-1 text-xs font-medium text-ink-700">{label}</p>
      <div role="radiogroup" aria-label={label} className="flex flex-wrap items-center gap-1">
        {SWATCHES.map((c) => (
          <button key={c} type="button" role="radio" aria-checked={value.toUpperCase() === c} aria-label={`${label} ${c}`}
            onClick={() => onChange(c)} data-fixed-colors
            className={cn('size-6 rounded-full border', value.toUpperCase() === c ? 'ring-2 ring-brand-500 ring-offset-1' : 'border-ink-300')}
            style={{ backgroundColor: c }} />
        ))}
        <ColourMenu label="More" value={value} onChange={onChange} />
      </div>
    </div>
  )
}

function AddButton({ onClick, children }: { onClick: () => void; children: ReactNode }) {
  return (
    <button type="button" onClick={onClick}
      className="rounded-lg border border-ink-200 bg-white px-2 py-1.5 text-left text-xs font-medium text-ink-800 hover:border-brand-300 hover:bg-brand-50">
      {children}
    </button>
  )
}

function Toggle({ label, on, onClick, children }: { label: string; on: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button type="button" aria-pressed={on} aria-label={label} title={label} onClick={onClick}
      className={cn('flex h-8 min-w-8 items-center justify-center rounded-lg border px-2 text-xs',
        on ? 'border-brand-600 bg-brand-600 text-white' : 'border-ink-200 bg-white text-ink-700 hover:bg-ink-50')}>
      {children}
    </button>
  )
}

function IconButton({ label, onClick, danger = false, children }: { label: string; onClick: () => void; danger?: boolean; children: ReactNode }) {
  return (
    <button type="button" aria-label={label} title={label} onClick={onClick}
      className={cn('flex size-8 items-center justify-center rounded-lg border border-ink-200 bg-white hover:bg-ink-50',
        danger ? 'text-danger-700' : 'text-ink-700')}>
      {children}
    </button>
  )
}

/**
 * A template card's details, at the left of the card (owner, 2026-12-12: "details at left side"). Each change draws
 * the template again; what was moved by hand stays.
 */
function TemplateDetails({ kind, design, options, busy, onChange, rows, classLine = false }: {
  kind: IdCardStyle['kind']
  /** A ready-made design shows the class as its own line when ticked; a template always has it on its pill. */
  classLine?: boolean
  /** How many detail rows the template has: 3 on a standing card, 4 lying flat. */
  rows: number
  design: IdCardDesignView | undefined
  options: IdCardStyleOptions
  busy: boolean
  onChange: (patch: Partial<IdCardStyleOptions>) => void
}) {
  // The name and the class (or designation) are always on a template card, on its own line and pill: not rows.
  const always = kind === 'STAFF' ? 'Name and designation' : classLine ? 'The name' : 'Name and class'
  const allowed = ((kind === 'STAFF' ? design?.choices.staffFields : design?.choices.fields) ?? [])
    .filter((f) => !ON_EVERY_TEMPLATE.includes(f) || (classLine && f === 'CLASS_SECTION'))
  const shown = (options.details ?? []).filter((f) => allowed.includes(f)).slice(0, rows)
  const one = always === 'The name'
  return (
    <Card className="h-fit" aria-busy={busy}>
      <CardHeader title="Details" description={`On the card: ${shown.length} of ${rows}. ${always} ${one ? 'is' : 'are'} always there.`} />
      {/* Full (owner, 2026-12-12: "why details button not working"): the others stay clickable; ticking one swaps out
          the last chosen, and the note says so. */}
      {shown.length >= rows && (
        <p className="mx-4 mt-3 rounded-lg bg-brand-50 px-3 py-2 text-xs text-ink-700" data-testid="details-full">
          This card has room for {rows}. Tick another to swap it for {FIELD_LABELS[shown[shown.length - 1]!] ?? 'the last one'}, or untick one first.
        </p>
      )}
      <CardBody className={cn('max-h-80 space-y-1 overflow-y-auto', busy && 'opacity-60')}>
        {allowed.map((f) => {
          const on = shown.includes(f)
          return (
            <label key={f} className="flex items-center gap-2 text-sm">
              <input type="checkbox" checked={on} disabled={busy}
                onChange={() => onChange({ details: on ? shown.filter((x) => x !== f)
                  : shown.length >= rows ? [...shown.slice(0, rows - 1), f] : [...shown, f] })} />
              {FIELD_LABELS[f] ?? f}
            </label>
          )
        })}
      </CardBody>
    </Card>
  )
}

const ON_EVERY_TEMPLATE = ['NAME', 'CLASS_SECTION', 'DESIGNATION']

/** One group of the ribbon: its controls, and its name underneath, as in a word processor. */
function RibbonGroup({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div role="group" aria-label={label} className="flex flex-col justify-between gap-1.5 px-4 py-2">
      <div className="flex flex-wrap items-center gap-3">{children}</div>
      <span className="text-center text-[11px] font-medium uppercase tracking-wide text-ink-500">{label}</span>
    </div>
  )
}
