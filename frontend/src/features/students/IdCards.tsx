import { useQuery } from '@tanstack/react-query'
import { Download, IdCard, Printer } from 'lucide-react'
import { useRef, useState } from 'react'
import { fetchClasses } from '@/api/endpoints/academics'
import { saveBlob } from '@/api/endpoints/reports'
import {
  fetchSectionIdCards,
  fetchSectionIdCardsPreview,
  fetchStudentIdCard,
  fetchStudentIdCardPreview,
  type PdfFile,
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

/** Whose cards: one child, or everyone studying in a section. */
export type IdCardTarget =
  | { kind: 'student'; id: string; name: string }
  | { kind: 'section'; id: string; label: string }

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
  const preview = useQuery({
    queryKey: ['id-cards', 'preview', target.kind, target.id],
    queryFn: () => (target.kind === 'student' ? fetchStudentIdCardPreview(target.id) : fetchSectionIdCardsPreview(target.id)),
    staleTime: 0,
    gcTime: 0,
    retry: false,
  })
  const pdf = useRef<Promise<PdfFile> | null>(null)
  const [busy, setBusy] = useState<'print' | 'download' | null>(null)
  const [error, setError] = useState<string | null>(null)

  function file(): Promise<PdfFile> {
    pdf.current ??= target.kind === 'student' ? fetchStudentIdCard(target.id) : fetchSectionIdCards(target.id)
    // A failed fetch is not kept: the next press asks again.
    pdf.current.catch(() => { pdf.current = null })
    return pdf.current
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
        toast.success(target.kind === 'student'
          ? `${target.name}'s ID card is in your downloads.`
          : `ID cards for ${target.label} are in your downloads.`)
      }
    } catch (err) {
      setError(errorText(err, 'Could not make the ID cards.'))
    } finally {
      setBusy(null)
    }
  }

  const title = target.kind === 'student' ? `ID card for ${target.name}` : `ID cards for ${target.label}`
  const ready = preview.isSuccess
  const caption = preview.data && target.kind === 'section'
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
            disabled={!ready}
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
            Download PDF
          </Button>
        </>
      }
    >
      <div className="space-y-3">
        {error && <Alert tone="danger">{error}</Alert>}
        {/* The logo prints on every card: say so before anyone prints a section's worth. */}
        {preview.data && <LogoWarning check={preview.data.logo} linked={false} />}
        {preview.isError && <Alert tone="danger">{errorText(preview.error, 'Could not make the ID cards.')}</Alert>}
        {preview.isPending && <Skeleton className={target.kind === 'student' ? 'mx-auto h-80 w-52' : 'mx-auto h-96 w-72'} />}
        {preview.data && (
          // On white, as it prints, in both themes.
          <div data-fixed-colors className="flex justify-center rounded-lg border border-ink-200 bg-white p-3">
            <img
              src={preview.data.image}
              alt={target.kind === 'student' ? `ID card for ${target.name}` : `First page of the ID cards for ${target.label}`}
              className={target.kind === 'student' ? 'max-h-[60vh] w-auto shadow-sm' : 'max-h-[62vh] w-auto'}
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

/**
 * A whole section's ID cards: choose the class and section (the list's
 * filter, if one is set), then see the cards with Print and Download PDF.
 */
export function SectionIdCardsDialog({ initial, onClose }: {
  initial: { classId: string; sectionId: string }
  onClose: () => void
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
        target={{ kind: 'section', id: section.id, label: `${chosenClass.name} ${section.name}` }}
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
