import { useQuery } from '@tanstack/react-query'
import { Download, IdCard, Printer } from 'lucide-react'
import { useRef, useState } from 'react'
import { fetchClasses } from '@/api/endpoints/academics'
import { saveBlob } from '@/api/endpoints/reports'
import {
  fetchAllStaffIdCards,
  fetchAllStaffIdCardsPreview,
  fetchSectionIdCards,
  fetchSectionIdCardsPreview,
  fetchStaffIdCard,
  fetchStaffIdCardPreview,
  fetchStudentIdCard,
  fetchStudentIdCardPreview,
  type IdCardPreview,
  type PdfFile,
  fetchAllStaffIdCardCheck,
  fetchWholeSchoolIdCards,
  fetchWholeSchoolIdCardsPreview,
  fetchSectionIdCardCheck,
  type IdCardCheck,
  type IdCardOutput,
} from '@/api/endpoints/studentPdfs'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { Skeleton } from '@/components/ui/States'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useToast } from '@/components/ui/ToastProvider'
import { LogoWarning } from '@/features/settings/IdCardDesignPage'
import { printPdf } from '@/lib/printPdf'
import { errorText } from './useStudentPdfs'

/** Whose cards: one child, everyone studying in a section, one member of staff, or all the staff. */
export type IdCardTarget =
  | { kind: 'student'; id: string; name: string }
  | { kind: 'section'; id: string; label: string; look?: string; validFor?: string }
  | { kind: 'staff'; id: string; name: string }
  | { kind: 'allStaff'; look?: string; validFor?: string }
  /** Every student, class by class (owner, 2026-12-11). */
  | { kind: 'school'; look?: string; validFor?: string }

const OUTPUTS: { value: IdCardOutput; label: string; note: string }[] = [
  { value: 'SHEETS', label: 'A4 sheets', note: 'Nine cards to an A4 page, with cut marks.' },
  { value: 'PVC', label: 'PVC card printer', note: 'One card to a page, exactly card size, for a PVC card printer.' },
  { value: 'PNG', label: 'PNG pictures', note: 'A zip with one picture per card side, sharp enough to print (300 dpi).' },
  { value: 'JPG', label: 'JPG pictures', note: 'A zip with one smaller picture per card side, easy to send on WhatsApp.' },
  { value: 'PDF_EACH', label: 'One PDF per card', note: 'A zip with a separate PDF for each card.' },
]

/** Where each kind of target's picture and PDF come from, and what to call them. */
function about(target: IdCardTarget): {
  preview: () => Promise<IdCardPreview>
  pdf: (output?: IdCardOutput) => Promise<PdfFile>
  /** For a section or all staff (owner, 2026-12-11): the cards that will not print as they should. */
  check?: () => Promise<IdCardCheck[]>
  /** One card, standing, rather than a page of them. */
  single: boolean
  title: string
  saved: string
  alt: string
} {
  switch (target.kind) {
    case 'student':
      return {
        preview: () => fetchStudentIdCardPreview(target.id),
        pdf: () => fetchStudentIdCard(target.id),
        single: true,
        title: `ID card for ${target.name}`,
        saved: `${target.name}'s ID card is in your downloads.`,
        alt: `ID card for ${target.name}`,
      }
    case 'staff':
      return {
        preview: () => fetchStaffIdCardPreview(target.id),
        pdf: () => fetchStaffIdCard(target.id),
        single: true,
        title: `Staff ID card for ${target.name}`,
        saved: `${target.name}'s ID card is in your downloads.`,
        alt: `Staff ID card for ${target.name}`,
      }
    case 'section':
      return {
        preview: () => fetchSectionIdCardsPreview(target.id, target.look, target.validFor),
        pdf: (output) => fetchSectionIdCards(target.id, target.look, target.validFor, output),
        check: () => fetchSectionIdCardCheck(target.id, target.look),
        single: false,
        title: `ID cards for ${target.label}`,
        saved: `ID cards for ${target.label} are in your downloads.`,
        alt: `First page of the ID cards for ${target.label}`,
      }
    case 'school':
      return {
        preview: () => fetchWholeSchoolIdCardsPreview(target.look, target.validFor),
        pdf: (output) => fetchWholeSchoolIdCards(target.look, target.validFor, output),
        single: false,
        title: 'ID cards for the whole school',
        saved: "The whole school's ID cards are in your downloads.",
        alt: "First page of the whole school's ID cards",
      }
    case 'allStaff':
      return {
        preview: () => fetchAllStaffIdCardsPreview(target.look, target.validFor),
        pdf: (output) => fetchAllStaffIdCards(target.look, target.validFor, output),
        check: () => fetchAllStaffIdCardCheck(target.look),
        single: false,
        title: 'Staff ID cards',
        saved: 'The staff ID cards are in your downloads.',
        alt: 'First page of the staff ID cards',
      }
  }
}

/**
 * The cards as they will print, with Print and Download PDF.
 *
 * The picture is drawn by the server from the very PDF that prints, so what
 * is seen is what comes out. The PDF itself is fetched once, the first time
 * either button is pressed.
 */
export function IdCardPreviewDialog({ target, onClose, onBack }: {
  target: IdCardTarget
  onClose: () => void
  /** For a section: back to choosing the class and section. */
  onBack?: () => void
}) {
  const toast = useToast()
  const info = about(target)
  const preview = useQuery({
    queryKey: ['id-cards', 'preview', target.kind, 'id' in target ? target.id : 'all', 'look' in target ? target.look ?? '' : '',
      'validFor' in target ? target.validFor ?? '' : ''],
    queryFn: info.preview,
    staleTime: 0,
    gcTime: 0,
    retry: false,
  })
  // One file per output, fetched the first time it is wanted (2026-12-11: PVC, pictures, a PDF per card).
  const files = useRef(new Map<IdCardOutput, Promise<PdfFile>>())
  const [busy, setBusy] = useState<'print' | 'download' | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [output, setOutput] = useState<IdCardOutput>('SHEETS')
  const many = !info.single
  const printable = output === 'SHEETS' || output === 'PVC'
  const check = useQuery({
    queryKey: ['id-cards', 'check', target.kind, 'id' in target ? target.id : 'all', 'look' in target ? target.look ?? '' : ''],
    queryFn: info.check ?? (() => Promise.resolve([])),
    enabled: Boolean(info.check),
    staleTime: 0,
    gcTime: 0,
    retry: false,
  })

  function file(): Promise<PdfFile> {
    let made = files.current.get(output)
    if (!made) {
      made = info.pdf(output)
      files.current.set(output, made)
      // A failed fetch is not kept: the next press asks again.
      const kept = output
      made.catch(() => { files.current.delete(kept) })
    }
    return made
  }

  async function act(what: 'print' | 'download') {
    setError(null)
    setBusy(what)
    try {
      const { blob, fileName } = await file()
      if (what === 'print') {
        printPdf(blob)
      } else {
        saveBlob(blob, fileName)
        toast.success(info.saved)
      }
    } catch (err) {
      setError(errorText(err, 'Could not make the ID cards.'))
    } finally {
      setBusy(null)
    }
  }

  const title = info.title
  const ready = preview.isSuccess
  const caption = preview.data && !info.single
    ? `${preview.data.cards} ${preview.data.cards === 1 ? 'card' : 'cards'} on ${preview.data.pages} A4 ${preview.data.pages === 1 ? 'page' : 'pages'}${preview.data.pages > 1 ? '. Page 1 shown.' : '.'} Cut along the thin lines.`
    : 'Bank-card size. Print on card or thick paper, then cut along the thin line.'

  return (
    <Modal
      open
      onClose={onClose}
      size="md"
      title={title}
      description={ready ? caption : undefined}
      footer={
        <>
          {onBack ? (
            <Button variant="secondary" onClick={onBack}>Change section</Button>
          ) : (
            <Button variant="secondary" onClick={onClose}>Close</Button>
          )}
          <Button
            variant="secondary"
            disabled={!ready || !printable}
            isLoading={busy === 'print'}
            onClick={() => void act('print')}
            leftIcon={<Printer className="size-4" aria-hidden="true" />}
          >
            Print
          </Button>
          <Button
            disabled={!ready}
            isLoading={busy === 'download'}
            onClick={() => void act('download')}
            leftIcon={<Download className="size-4" aria-hidden="true" />}
          >
            {printable ? 'Download PDF' : 'Download zip'}
          </Button>
        </>
      }
    >
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        {/* The logo prints on every card: say so before anyone prints a section's worth. */}
        {preview.data && <LogoWarning check={preview.data.logo} linked={false} />}
        {Boolean(preview.data?.withoutPhoto) && (
          <Alert tone="warning">
            {target.kind === 'allStaff'
              ? `${preview.data!.withoutPhoto} ${preview.data!.withoutPhoto === 1 ? 'staff member has' : 'staff members have'} no photo`
              : `${preview.data!.withoutPhoto} ${preview.data!.withoutPhoto === 1 ? 'student has' : 'students have'} no photo`}
            : their {preview.data!.withoutPhoto === 1 ? 'card shows' : 'cards show'} an empty Photo box. Add the photos first if you can.
          </Alert>
        )}
        {preview.data?.twoSided && (
          <Alert tone="info">
            These cards have a back. Fronts and backs are on alternate pages: print on both sides of the paper, flipping
            on the long edge, so each back lands behind its own front.
          </Alert>
        )}
        {/* Check before printing (owner, 2026-12-11, from sdev's "Check every row"). */}
        {many && check.data && (check.data.length === 0 ? (
          <p className="text-sm text-success-700" data-testid="check-ok">✓ Every card has its photo and details.</p>
        ) : (
          <div className="rounded-lg border border-warning-200 bg-warning-50 p-3" data-testid="check-list">
            <p className="text-sm font-medium text-warning-900">
              {check.data.length} {check.data.length === 1 ? 'card needs' : 'cards need'} a look before printing
            </p>
            <ul className="mt-2 max-h-40 space-y-1 overflow-y-auto text-sm">
              {check.data.map((c) => (
                <li key={c.id} className="flex flex-wrap items-baseline justify-between gap-2">
                  <a href={target.kind === 'allStaff' ? `/staff/${c.id}` : `/students/${c.id}`} target="_blank" rel="noopener"
                    className="font-medium text-brand-700 hover:underline">{c.name}</a>
                  <span className="text-xs text-ink-700">{c.problems.join(' · ')}</span>
                </li>
              ))}
            </ul>
          </div>
        ))}
        {/* How the cards come out (owner, 2026-12-11). */}
        {many && (
          <div role="radiogroup" aria-label="How the cards come out" className="flex flex-wrap gap-1.5">
            {OUTPUTS.map((o) => (
              <button key={o.value} type="button" role="radio" aria-checked={output === o.value} title={o.note}
                onClick={() => setOutput(o.value)}
                className={output === o.value
                  ? 'rounded-lg border border-brand-600 bg-brand-600 px-3 py-1.5 text-sm font-medium text-white'
                  : 'rounded-lg border border-ink-200 bg-white px-3 py-1.5 text-sm text-ink-800 hover:bg-ink-50'}>
                {o.label}
              </button>
            ))}
          </div>
        )}
        {many && output !== 'SHEETS' && (
          <p className="text-xs text-ink-600">{OUTPUTS.find((o) => o.value === output)?.note}</p>
        )}
        {preview.isError && <Alert tone="danger">{errorText(preview.error, 'Could not make the ID cards.')}</Alert>}
        {preview.isPending && <Skeleton className={info.single ? 'mx-auto h-80 w-52' : 'mx-auto h-96 w-72'} />}
        {preview.data && (
          // On white, as it prints, in both themes.
          <div data-fixed-colors className="flex justify-center rounded-lg border border-ink-200 bg-white p-3">
            <img
              src={preview.data.image}
              alt={info.alt}
              className={info.single ? 'max-h-[60vh] w-auto shadow-sm' : 'max-h-[62vh] w-auto'}
            />
          </div>
        )}
      </div>
    </Modal>
  )
}

/** "ID card" on a student's page: opens the preview. */
export function StudentIdCardButton({ studentId, name }: { studentId: string; name: string }) {
  const [open, setOpen] = useState(false)
  return (
    <>
      <Button
        variant="secondary"
        onClick={() => setOpen(true)}
        leftIcon={<IdCard className="size-4" aria-hidden="true" />}
      >
        ID card
      </Button>
      {open && <IdCardPreviewDialog target={{ kind: 'student', id: studentId, name }} onClose={() => setOpen(false)} />}
    </>
  )
}

/** "Staff ID card" on a staff member's page: opens the preview. */
export function StaffIdCardButton({ staffId, name }: { staffId: string; name: string }) {
  const [open, setOpen] = useState(false)
  return (
    <>
      <Button
        variant="secondary"
        onClick={() => setOpen(true)}
        leftIcon={<IdCard className="size-4" aria-hidden="true" />}
      >
        Staff ID card
      </Button>
      {open && <IdCardPreviewDialog target={{ kind: 'staff', id: staffId, name }} onClose={() => setOpen(false)} />}
    </>
  )
}

/**
 * A whole section's ID cards: choose the class and section (the list's
 * filter, if one is set), then see the cards with Print and Download PDF.
 */
export function SectionIdCardsDialog({ initial, onClose, look }: {
  initial: { classId: string; sectionId: string }
  onClose: () => void
  /** A look picked on the Print tab; none for the saved look. */
  look?: string
}) {
  const classes = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses, staleTime: 5 * 60_000 })
  const [classId, setClassId] = useState(initial.classId)
  const [sectionId, setSectionId] = useState(initial.sectionId)
  const [showing, setShowing] = useState(false)
  const chosenClass = classes.data?.find((c) => c.id === classId)
  const section = chosenClass?.sections.find((s) => s.id === sectionId)

  if (showing && chosenClass && section) {
    return (
      <IdCardPreviewDialog
        target={{ kind: 'section', id: section.id, label: `${chosenClass.name} ${section.name}`, look }}
        onClose={onClose}
        onBack={() => setShowing(false)}
      />
    )
  }

  return (
    <Modal
      open
      onClose={onClose}
      size="sm"
      title="ID cards for a section"
      description="Every student studying in the section, nine cards to an A4 page."
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button
            onClick={() => setShowing(true)}
            disabled={!section}
            leftIcon={<IdCard className="size-4" aria-hidden="true" />}
          >
            Show cards
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <div>
          <label htmlFor="id-cards-class" className="mb-1 block text-sm font-medium text-ink-700">Class</label>
          <select
            id="id-cards-class"
            className={fieldStyles}
            value={classId}
            onChange={(e) => {
              setClassId(e.target.value)
              setSectionId('')
            }}
          >
            <option value="">Choose a class</option>
            {(classes.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </div>
        <div>
          <label htmlFor="id-cards-section" className="mb-1 block text-sm font-medium text-ink-700">Section</label>
          <select
            id="id-cards-section"
            className={fieldStyles}
            value={sectionId}
            disabled={!chosenClass}
            onChange={(e) => setSectionId(e.target.value)}
          >
            <option value="">{chosenClass ? 'Choose a section' : 'Choose a class first'}</option>
            {(chosenClass?.sections ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </div>
      </div>
    </Modal>
  )
}
