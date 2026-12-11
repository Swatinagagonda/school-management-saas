import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  AlignCenter, AlignLeft, AlignRight, ArrowDown, ArrowUp, Bold, Copy, Eye, EyeOff, Italic, Lock, Redo2, RotateCw,
  Trash2, Underline, Undo2, Unlock,
} from 'lucide-react'
import { useCallback, useEffect, useRef, useState, type PointerEvent as ReactPointerEvent, type ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  changeIdCardStyle, fetchIdCardDesign, previewIdCardStyle, saveAndUseIdCardStyle,
  type CardLayer, type CardLayerType, type CardLayout, type IdCardStyle,
} from '@/api/endpoints/idCardDesign'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'
import { errorText } from '@/features/students/useStudentPdfs'
import { FIELD_LABELS, FIELDS, ICON_LABELS, itemLabel, newId, newLayer, round, SCALE, snap, TYPE_LABELS } from './designerModel'

type Side = 'FRONT' | 'BACK'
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
  const [name, setName] = useState(style.name)
  const [layout, setLayout] = useState<CardLayout>(() => style.options.layout as CardLayout)
  const [past, setPast] = useState<CardLayout[]>([])
  const [future, setFuture] = useState<CardLayout[]>([])
  const [side, setSide] = useState<Side>('FRONT')
  const [selected, setSelected] = useState<string | null>(null)
  const [guides, setGuides] = useState<{ v: number[]; h: number[] }>({ v: [], h: [] })
  const [error, setError] = useState<string | null>(null)
  const [savedLayout, setSavedLayout] = useState(() => JSON.stringify(style.options.layout))
  const gesture = useRef<Gesture | null>(null)
  const textInput = useRef<HTMLInputElement>(null)
  const staff = style.kind === 'STAFF'
  const changed = JSON.stringify(layout) !== savedLayout || name !== style.name
  const layers = (side === 'BACK' ? layout.back : layout.front) ?? []
  const current = layers.find((l) => l.id === selected) ?? null

  const debounced = useDebounced(layout, 350)
  const preview = useQuery({
    queryKey: ['id-card-designer', style.id, debounced, side],
    queryFn: () => previewIdCardStyle(style.kind, { ...style.options, layout: debounced }, side),
    placeholderData: keepPreviousData,
    retry: false,
  })

  /** A change worth undoing: the layout before it goes on the undo list. */
  const commit = useCallback((next: CardLayout) => {
    setPast((p) => [...p.slice(-49), layout])
    setFuture([])
    setLayout(next)
  }, [layout])

  function withSide(next: CardLayer[], base: CardLayout = layout): CardLayout {
    return side === 'BACK' ? { ...base, back: next } : { ...base, front: next }
  }
  function change(id: string, patch: Partial<CardLayer>, live = false) {
    const next = withSide(layers.map((l) => (l.id === id ? { ...l, ...patch } : l)))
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
    setFuture((f) => [layout, ...f])
    setLayout(past[past.length - 1]!)
    setPast((p) => p.slice(0, -1))
  }
  function redo() {
    if (!future.length) return
    setPast((p) => [...p, layout])
    setLayout(future[0]!)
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
    setPast((p) => [...p.slice(-49), layout])
    setFuture([])
    gesture.current = { mode, id: layer.id, px: e.clientX, py: e.clientY, start: layer }
  }
  function onPointerMove(e: ReactPointerEvent) {
    const g = gesture.current
    if (!g) return
    const dx = (e.clientX - g.px) / SCALE
    const dy = (e.clientY - g.py) / SCALE
    const s = g.start
    if (g.mode === 'move') {
      const snapped = snap(s.x + dx, s.y + dy, s.w, s.h, layout)
      setGuides(snapped.guides)
      change(g.id, { x: round(snapped.x), y: round(snapped.y) }, true)
    } else if (g.mode === 'rotate') {
      const box = (e.currentTarget as HTMLElement).getBoundingClientRect()
      const cx = box.left + (s.x + s.w / 2) * SCALE
      const cy = box.top + (s.y + s.h / 2) * SCALE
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
    mutationFn: () => changeIdCardStyle(style.id, name.trim(), { ...style.options, layout }),
    onSuccess: () => {
      setSavedLayout(JSON.stringify(layout))
      toast.success(`"${name.trim()}" is saved.`)
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
    },
    onError: (err) => setError(errorText(err, 'The card could not be saved.')),
  })
  const use = useMutation({
    mutationFn: () => saveAndUseIdCardStyle(style.id, name.trim(), { ...style.options, layout }),
    onSuccess: (view) => {
      queryClient.setQueryData(['settings', 'id-card-design'], view)
      void queryClient.invalidateQueries({ queryKey: ['settings', 'id-card-styles'] })
      toast.success(`"${name.trim()}" now prints on ${staff ? 'staff' : 'student'} cards.`)
      navigate('/id-cards/design')
    },
    onError: (err) => setError(errorText(err, 'The card could not be saved.')),
  })

  async function onBack() {
    if (changed && !(await confirm({ title: 'Leave without saving?', description: 'Your changes to this card are not saved.',
      confirmLabel: 'Leave', tone: 'danger' }))) return
    navigate('/id-cards/design')
  }

  const hasPicture = Boolean(staff ? design.data?.staffPictureUrl : design.data?.studentPictureUrl)
  const hasBackPicture = Boolean(staff ? design.data?.staffBackPictureUrl : design.data?.studentBackPictureUrl)
  const W = layout.widthMm * SCALE
  const H = layout.heightMm * SCALE

  return (
    <div className="space-y-4">
      {error && <Alert tone="danger">{error}</Alert>}
      <div className="flex flex-wrap items-end gap-3">
        <label className="block text-sm font-medium text-ink-700">
          Name
          <input value={name} maxLength={60} onChange={(e) => setName(e.target.value)}
            className="mt-1 block h-10 w-64 rounded-lg border border-ink-200 px-3 text-sm" />
        </label>
        <span className="pb-2.5 text-xs text-ink-600">{staff ? 'Staff cards' : 'Student cards'} · drawn by hand</span>
        <span className="ml-auto flex gap-2">
          <Button variant="secondary" size="sm" onClick={undo} disabled={!past.length} aria-label="Undo"
            leftIcon={<Undo2 className="size-4" aria-hidden="true" />}>Undo</Button>
          <Button variant="secondary" size="sm" onClick={redo} disabled={!future.length} aria-label="Redo"
            leftIcon={<Redo2 className="size-4" aria-hidden="true" />}>Redo</Button>
        </span>
      </div>

      <div className="grid gap-4 xl:grid-cols-[14rem_minmax(0,1fr)_20rem]">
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
            <label className="block text-xs font-medium text-ink-700">
              Detail
              <select aria-label="Add a detail" value="" className="mt-1 block h-9 w-full rounded-lg border border-ink-200 px-2 text-sm"
                onChange={(e) => { if (e.target.value) add('FIELD', { field: e.target.value, name: FIELD_LABELS[e.target.value] }) }}>
                <option value="">Add a detail…</option>
                {FIELDS[style.kind].map((f) => <option key={f} value={f}>{FIELD_LABELS[f]}</option>)}
              </select>
            </label>
            <label className="block text-xs font-medium text-ink-700">
              Icon
              <select aria-label="Add an icon" value="" className="mt-1 block h-9 w-full rounded-lg border border-ink-200 px-2 text-sm"
                onChange={(e) => { if (e.target.value) add('ICON', { icon: e.target.value as CardLayer['icon'], name: ICON_LABELS[e.target.value as keyof typeof ICON_LABELS] }) }}>
                <option value="">Add an icon…</option>
                {Object.entries(ICON_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
              </select>
            </label>
            {!staff && <p className="text-xs text-ink-600">Student cards never carry a QR code or barcode.</p>}
            <hr className="border-ink-100" />
            <p className="text-xs font-semibold uppercase tracking-wide text-ink-600">Card</p>
            <ColourRow label="Card background" value={layout.background} onChange={(v) => commit({ ...layout, background: v })} />
            <label className="block text-xs font-medium text-ink-700">
              Card font
              <select value={layout.font} aria-label="Card font" className="mt-1 block h-9 w-full rounded-lg border border-ink-200 px-2 text-sm"
                onChange={(e) => commit({ ...layout, font: e.target.value as CardLayout['font'] })}>
                <option value="NOTO_SANS">Noto Sans</option>
                <option value="NOTO_SERIF">Noto Serif</option>
              </select>
            </label>
            <label className="flex items-center gap-2 text-sm">
              <input type="checkbox" checked={layout.back !== null} onChange={(e) => {
                commit({ ...layout, back: e.target.checked ? [] : null })
                if (!e.target.checked) setSide('FRONT')
              }} />
              Print a back side
            </label>
          </CardBody>
        </Card>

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
            <div className="flex justify-center overflow-auto rounded-lg bg-ink-100 p-4" data-fixed-colors>
              <div className="relative select-none shadow-md" style={{ width: W, height: H, borderRadius: layout.cornerMm * SCALE }}
                data-testid="designer-card" onPointerMove={onPointerMove} onPointerUp={endGesture} onPointerLeave={endGesture}
                onPointerDown={() => setSelected(null)}>
                {preview.data
                  ? <img src={preview.data} alt={`${side === 'FRONT' ? 'Front' : 'Back'} of the card as it will print`}
                      className="pointer-events-none absolute inset-0 size-full" style={{ borderRadius: layout.cornerMm * SCALE }} />
                  : <div className="absolute inset-0 bg-white" style={{ borderRadius: layout.cornerMm * SCALE }} />}
                {guides.v.map((g) => <div key={`v${g}`} className="pointer-events-none absolute inset-y-0 w-px bg-pink-500" style={{ left: g * SCALE }} />)}
                {guides.h.map((g) => <div key={`h${g}`} className="pointer-events-none absolute inset-x-0 h-px bg-pink-500" style={{ top: g * SCALE }} />)}
                {layers.map((l) => {
                  const on = l.id === selected
                  return (
                    <div key={l.id} data-testid={`item-${l.id}`} role="button" tabIndex={-1} aria-label={`${itemLabel(l)} on the card`}
                      onPointerDown={(e) => startGesture(e, l, 'move')}
                      onDoubleClick={() => { if (l.type === 'TEXT') setTimeout(() => textInput.current?.focus(), 0) }}
                      className={cn('absolute', l.hidden && 'opacity-40', on ? 'outline outline-2 outline-brand-500'
                        : 'outline-dashed outline-1 outline-transparent hover:outline-brand-300', l.locked ? 'cursor-default' : 'cursor-move')}
                      style={{ left: l.x * SCALE, top: l.y * SCALE, width: Math.max(4, l.w * SCALE), height: Math.max(4, l.h * SCALE),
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
              {current && <Inspector layer={current} kind={style.kind} textInput={textInput}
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
        <Button variant="secondary" onClick={() => { setError(null); save.mutate() }} isLoading={save.isPending}
          disabled={!changed || !name.trim() || use.isPending}>Save</Button>
        <Button onClick={() => { setError(null); use.mutate() }} isLoading={use.isPending} disabled={!name.trim() || save.isPending}>
          Use for printing
        </Button>
      </div>
    </div>
  )
}

/** The selected item's settings: place and turn; text, font and colour; fill and border; which icon or detail. */
function Inspector({ layer, kind, onChange, textInput }: {
  layer: CardLayer
  kind: IdCardStyle['kind']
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
              <input type="number" min={3} max={40} step={0.5} value={layer.size || 8} aria-label="Text size"
                onChange={(e) => onChange({ size: Math.min(40, Math.max(3, Number(e.target.value) || 8)) })}
                className="h-9 w-16 rounded-lg border border-ink-200 px-2 text-sm" />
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
            <input type="number" min={0} max={5} step={0.1} value={layer.strokeWidth} aria-label="Border thickness"
              onChange={(e) => onChange({ strokeWidth: Math.max(0, Number(e.target.value) || 0) })}
              className="h-8 w-16 rounded-lg border border-ink-200 px-2 text-sm" />
          </label>
        </>
      )}
      {(layer.type === 'RECT' || layer.type === 'PHOTO') && (
        <label className="flex items-center gap-2 text-xs text-ink-700">
          Rounded corners (mm)
          <input type="number" min={0} max={20} step={0.5} value={layer.radius} aria-label="Rounded corners"
            onChange={(e) => onChange({ radius: Math.max(0, Number(e.target.value) || 0) })}
            className="h-8 w-16 rounded-lg border border-ink-200 px-2 text-sm" />
        </label>
      )}
      {layer.type === 'PHOTO' && (
        <div className="flex gap-1.5">
          <Toggle label="Square photo" on={layer.shape !== 'CIRCLE'} onClick={() => onChange({ shape: 'RECT' })}>Square</Toggle>
          <Toggle label="Round photo" on={layer.shape === 'CIRCLE'} onClick={() => onChange({ shape: 'CIRCLE' })}>Round</Toggle>
        </div>
      )}
      <div className="grid grid-cols-2 gap-2 border-t border-ink-100 pt-3">
        {([['x', 'Left'], ['y', 'Top'], ['w', 'Width'], ['h', 'Height'], ['rotation', 'Turn °']] as const).map(([key, label]) => (
          <label key={key} className="flex items-center justify-between gap-2 text-xs text-ink-700">
            {label}
            <input type="number" step={key === 'rotation' ? 1 : 0.5} value={layer[key]} aria-label={label}
              onChange={(e) => {
                const n = Number(e.target.value)
                if (Number.isNaN(n)) return
                onChange({ [key]: key === 'rotation' ? ((Math.round(n) % 360) + 360) % 360 : key === 'w' || key === 'h' ? Math.max(0.2, round(n)) : round(n) })
              }}
              className="h-8 w-20 rounded-lg border border-ink-200 px-2 text-sm" />
          </label>
        ))}
      </div>
    </div>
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
        <input type="color" value={value} aria-label={`${label}: another colour`} onChange={(e) => onChange(e.target.value.toUpperCase())}
          className="h-6 w-8 cursor-pointer rounded border border-ink-200" />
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
