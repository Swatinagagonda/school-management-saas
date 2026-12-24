import { useQuery } from '@tanstack/react-query'
import { IdCard } from 'lucide-react'
import { useId, useState, type ReactNode } from 'react'
import { fetchClasses } from '@/api/endpoints/academics'
import { fetchLookPreview, fetchSavedLooks, LOOK_LABELS, VALID_FOR_LABELS, type IdCardLook, type ValidFor } from '@/api/endpoints/idCardDesign'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Alert } from '@/components/ui/Alert'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { IdCardPreviewDialog, type IdCardTarget } from '@/features/students/IdCards'
import { QuickPrints, ReadyToPrint } from './PrintExtras'
import { readLastPrint, rememberLastPrint, type LastPrint } from './lastPrint'

const BASE_LOOKS: IdCardLook[] = ['CLASSIC', 'MODERN_UPRIGHT', 'MODERN_SIDEWAYS']
const VALID_FOR: ValidFor[] = ['SESSION', 'ONE_YEAR', 'TWO_YEARS']

/**
 * ID cards › Print (owner, 2026-11-30; choices on the tab, 2026-12-03; side by side, 2026-12-05): a Student panel
 * (Class, Section, Design, Valid for) and a Staff panel (Design, Valid for), side by side on a wide screen. Each
 * Design lists the ready-made designs, then the school's own saved styles for that kind of card, the default marked
 * and chosen to start. Then the same preview, PDF and print as the Students and Staff lists. "My own picture" is
 * offered only when the school has one. The last Class, Section, Design and Valid for are remembered in this browser
 * (2026-12-06); one no longer there is skipped. Student cards never carry a QR code or barcode.
 */
export function IdCardsPrintPage() {
  const { can, user } = useAuth()
  const canStaff = can('staff:read')
  // Where this person left the tab last time, in this browser (2026-12-06).
  const [last] = useState(() => readLastPrint(user?.schoolId, user?.id))
  const remember = (change: Partial<LastPrint>) => rememberLastPrint(user?.schoolId, user?.id, change)
  const saved = useQuery({ queryKey: ['id-cards', 'looks'], queryFn: fetchSavedLooks, staleTime: 60_000 })
  const classes = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses, staleTime: 5 * 60_000 })
  const [classId, setClassId] = useState(last.classId)
  const [sectionId, setSectionId] = useState(last.sectionId)
  const [pickedStudentLook, setStudentLook] = useState<string | null>(last.studentLook || null)
  const [pickedStaffLook, setStaffLook] = useState<string | null>(last.staffLook || null)
  const [studentValid, setStudentValid] = useState<ValidFor>(last.studentValid || 'SESSION')
  const [staffValid, setStaffValid] = useState<ValidFor>(last.staffValid || 'SESSION')
  const [showing, setShowing] = useState<IdCardTarget | null>(null)

  // A saved style that prints by default starts its Look; else the saved look does (2026-12-03).
  const byDefault = (style?: string | null, look?: IdCardLook) => (style ? `STYLE:${style}` : look ?? 'CLASSIC')
  // A remembered or picked design that is not in the list (a style since deleted) gives way to the default.
  const offered = (look: string | null, list: { ready: Option[]; mine: Option[] }) =>
    look !== null && [...list.ready, ...list.mine].some((o) => o.value === look) ? look : null
  // The default is marked in the list, so the office knows which design prints unless they choose another.
  // Owner, 2026-12-12 ("make it correct"): "(in use)", in plain words; a card's "(student)" or "(staff)" is left off,
  // as each list is for one kind of card already.
  const mark = (label: string, isDefault: boolean) => (isDefault ? `${label} (in use)` : label)
  const plain = (name: string) => name.replace(/\s*\((student|staff)\)$/i, '')
  const stylesOf = (kind: 'STUDENT' | 'STAFF', byDefault?: string | null) => (saved.data?.styles ?? [])
    .filter((s) => s.kind === kind)
    .map((s) => ({ value: `STYLE:${s.id}`, label: mark(plain(s.name), s.id === byDefault) }))
  const looksOf = (picture?: boolean, look?: IdCardLook, style?: string | null) =>
    (picture ? [...BASE_LOOKS, 'OWN_PICTURE' as const] : BASE_LOOKS)
      .map((l) => ({ value: l as string, label: mark(LOOK_LABELS[l], !style && l === (look ?? 'CLASSIC')) }))
  const studentLooks = {
    ready: looksOf(saved.data?.studentPicture, saved.data?.student, saved.data?.studentStyle),
    mine: stylesOf('STUDENT', saved.data?.studentStyle),
  }
  const staffLooks = {
    ready: looksOf(saved.data?.staffPicture, saved.data?.staff, saved.data?.staffStyle),
    mine: stylesOf('STAFF', saved.data?.staffStyle),
  }
  const studentLook: string = offered(pickedStudentLook, studentLooks)
    ?? byDefault(saved.data?.studentStyle, saved.data?.student)
  const staffLook: string = offered(pickedStaffLook, staffLooks) ?? byDefault(saved.data?.staffStyle, saved.data?.staff)
  // A chosen style whose own picture was removed prints without it (2026-12-06): say so before printing.
  const missing = (look: string) => look.startsWith('STYLE:')
    && Boolean(saved.data?.styles?.find((s) => `STYLE:${s.id}` === look)?.pictureMissing)
  // The name of what prints by default: a saved style's own name, or the ready-made design's.
  const designName = (style?: string | null, look?: IdCardLook) => (style
    ? saved.data?.styles?.find((x) => x.id === style)?.name ?? 'Your own card'
    : LOOK_LABELS[look ?? 'CLASSIC'])
  const chosenClass = classes.data?.find((c) => c.id === classId)
  const section = chosenClass?.sections.find((s) => s.id === sectionId)

  return (
    <PageContainer>
      <PageHeader title="ID card management" description="Print student and staff ID cards in the school's card design." />
      {/* Arranged around what a school does (owner, 2026-12-11): is it ready, the quick prints, then by class and staff. */}
      <ReadyToPrint canStaff={canStaff}
        studentDesign={designName(saved.data?.studentStyle, saved.data?.student)}
        staffDesign={saved.data ? designName(saved.data.staffStyle, saved.data.staff) : null} />
      <QuickPrints onWholeSchool={() => setShowing({ kind: 'school', look: studentLook, validFor: studentValid })}
        onStudent={(s) => setShowing({ kind: 'student', id: s.id, name: s.name })} />
      {/* Both cards the same height, the sample and the print button lined up at the bottom (owner, 2026-12-11). */}
      <div className="grid items-stretch gap-4 md:grid-cols-2">
        <Card className="flex flex-col">
          <CardHeader title="Student cards" description="Everyone studying in one class and section." />
          <CardBody className="flex flex-1 flex-col gap-3">
            <div className="grid gap-3 sm:grid-cols-2">
              <Choice label="Class">
                {(id) => (
                  <select id={id} className={fieldStyles} value={chosenClass ? classId : ''}
                    onChange={(e) => {
                      setClassId(e.target.value)
                      setSectionId('')
                      remember({ classId: e.target.value, sectionId: '' })
                    }}>
                    <option value="">Choose a class</option>
                    {(classes.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                  </select>
                )}
              </Choice>
              <Choice label="Section">
                {(id) => (
                  <select id={id} className={fieldStyles} value={section ? sectionId : ''} disabled={!chosenClass}
                    onChange={(e) => { setSectionId(e.target.value); remember({ sectionId: e.target.value }) }}>
                    <option value="">{chosenClass ? 'Choose a section' : 'Choose a class first'}</option>
                    {(chosenClass?.sections ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                  </select>
                )}
              </Choice>
              <Choice label="Design">
                {(id) => <LookSelect id={id} looks={studentLooks} value={studentLook}
                  onChange={(look) => { setStudentLook(look); remember({ studentLook: look }) }} />}
              </Choice>
              <Choice label="Valid for">
                {(id) => <ValidSelect id={id} value={studentValid}
                  onChange={(valid) => { setStudentValid(valid); remember({ studentValid: valid }) }} />}
              </Choice>
            </div>
            {missing(studentLook) && <PictureMissing />}
            <div className="mt-auto space-y-3">
            <DesignPreview kind="STUDENT" look={studentLook} ready={saved.isSuccess} />
            <Button leftIcon={<IdCard className="size-4" aria-hidden="true" />} disabled={!section}
              onClick={() => chosenClass && section && setShowing({
                kind: 'section', id: section.id, label: `${chosenClass.name} ${section.name}`, look: studentLook, validFor: studentValid,
              })}>
              Print student cards
            </Button>
            </div>
          </CardBody>
        </Card>
        {canStaff && (
          <Card className="flex flex-col">
            <CardHeader title="Staff cards" description="Everyone working here, those on leave included." />
            <CardBody className="flex flex-1 flex-col gap-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <Choice label="Design">
                  {(id) => <LookSelect id={id} looks={staffLooks} value={staffLook}
                    onChange={(look) => { setStaffLook(look); remember({ staffLook: look }) }} />}
                </Choice>
                <Choice label="Valid for">
                  {(id) => <ValidSelect id={id} value={staffValid}
                    onChange={(valid) => { setStaffValid(valid); remember({ staffValid: valid }) }} />}
                </Choice>
              </div>
              {missing(staffLook) && <PictureMissing />}
              <div className="mt-auto space-y-3">
              <DesignPreview kind="STAFF" look={staffLook} ready={saved.isSuccess} />
              <Button leftIcon={<IdCard className="size-4" aria-hidden="true" />}
                onClick={() => setShowing({ kind: 'allStaff', look: staffLook, validFor: staffValid })}>
                Print staff cards
              </Button>
              </div>
            </CardBody>
          </Card>
        )}
      </div>
      {showing && <IdCardPreviewDialog target={showing} onClose={() => setShowing(null)} />}
    </PageContainer>
  )
}

/** A small sample card in the chosen design (2026-12-06), so the right design is printed. Made up, never a real person. */
function DesignPreview({ kind, look, ready }: { kind: 'STUDENT' | 'STAFF'; look: string; ready: boolean }) {
  const picture = useQuery({
    queryKey: ['id-cards', 'look-preview', kind, look],
    queryFn: () => fetchLookPreview(kind, look),
    enabled: ready,
    staleTime: 60_000,
    retry: false,
  })
  if (picture.isError) return null
  return (
    <div className="flex items-center gap-3 rounded-lg border border-ink-100 bg-ink-50/60 p-2">
      {picture.data
        ? <img src={picture.data} alt={`A sample ${kind === 'STAFF' ? 'staff' : 'student'} card in this design`}
            className="h-28 w-auto rounded border border-ink-200 bg-white" data-fixed-colors />
        : <div className="h-28 w-20 animate-pulse rounded bg-ink-100" aria-hidden="true" />}
      <p className="text-xs text-ink-600">A made-up sample card in this design: the front, as it will print.</p>
    </div>
  )
}

/** A chosen style needs the school's own picture, which was removed. */
function PictureMissing() {
  return (
    <Alert tone="warning">
      This style uses your own card picture, which was removed, so it prints without it. Upload the picture again on
      the Design page, or choose another design.
    </Alert>
  )
}

function Choice({ label, children }: { label: string; children: (id: string) => ReactNode }) {
  const id = useId()
  return (
    <div>
      <label htmlFor={id} className="mb-1 block text-sm font-medium text-ink-700">{label}</label>
      {children(id)}
    </div>
  )
}

type Option = { value: string; label: string }

/** The ready-made designs, then the school's saved styles ("STYLE:<id>"), each in its own group. */
function LookSelect({ id, looks, value, onChange }: {
  id: string
  looks: { ready: Option[]; mine: Option[] }
  value: string
  onChange: (look: string) => void
}) {
  return (
    <select id={id} className={fieldStyles} value={value} onChange={(e) => onChange(e.target.value)}>
      <optgroup label="Ready-made designs">
        {looks.ready.map((l) => <option key={l.value} value={l.value}>{l.label}</option>)}
      </optgroup>
      {looks.mine.length > 0 && (
        <optgroup label="Your own cards">
          {looks.mine.map((l) => <option key={l.value} value={l.value}>{l.label}</option>)}
        </optgroup>
      )}
    </select>
  )
}

function ValidSelect({ id, value, onChange }: { id: string; value: ValidFor; onChange: (valid: ValidFor) => void }) {
  return (
    <select id={id} className={fieldStyles} value={value} onChange={(e) => onChange(e.target.value as ValidFor)}>
      {VALID_FOR.map((v) => <option key={v} value={v}>{VALID_FOR_LABELS[v]}</option>)}
    </select>
  )
}
