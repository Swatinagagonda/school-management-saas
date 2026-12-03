import { useQuery } from '@tanstack/react-query'
import { IdCard } from 'lucide-react'
import { useId, useState, type ReactNode } from 'react'
import { fetchClasses } from '@/api/endpoints/academics'
import { fetchSavedLooks, LOOK_LABELS, VALID_FOR_LABELS, type IdCardLook, type ValidFor } from '@/api/endpoints/idCardDesign'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { IdCardPreviewDialog, type IdCardTarget } from '@/features/students/IdCards'

const BASE_LOOKS: IdCardLook[] = ['CLASSIC', 'MODERN_UPRIGHT', 'MODERN_SIDEWAYS']
const VALID_FOR: ValidFor[] = ['SESSION', 'ONE_YEAR', 'TWO_YEARS']

/**
 * ID cards › Print (owner, 2026-11-30; choices on the tab, 2026-12-03): student cards for a class and section, and
 * every staff card, each in a look and valid for as long as chosen, then the same preview, PDF and print as the
 * Students and Staff lists. The saved look is where each Look starts; "My own picture" is offered only when the school
 * has one. Student cards never carry a QR code or barcode.
 */
export function IdCardsPrintPage() {
  const { can } = useAuth()
  const canStaff = can('staff:read')
  const saved = useQuery({ queryKey: ['id-cards', 'looks'], queryFn: fetchSavedLooks, staleTime: 60_000 })
  const classes = useQuery({ queryKey: ['academics', 'classes'], queryFn: fetchClasses, staleTime: 5 * 60_000 })
  const [classId, setClassId] = useState('')
  const [sectionId, setSectionId] = useState('')
  const [pickedStudentLook, setStudentLook] = useState<IdCardLook | null>(null)
  const [pickedStaffLook, setStaffLook] = useState<IdCardLook | null>(null)
  const [studentValid, setStudentValid] = useState<ValidFor>('SESSION')
  const [staffValid, setStaffValid] = useState<ValidFor>('SESSION')
  const [showing, setShowing] = useState<IdCardTarget | null>(null)

  const studentLook: IdCardLook = pickedStudentLook ?? saved.data?.student ?? 'CLASSIC'
  const staffLook: IdCardLook = pickedStaffLook ?? saved.data?.staff ?? 'CLASSIC'
  const studentLooks = saved.data?.studentPicture ? [...BASE_LOOKS, 'OWN_PICTURE' as const] : BASE_LOOKS
  const staffLooks = saved.data?.staffPicture ? [...BASE_LOOKS, 'OWN_PICTURE' as const] : BASE_LOOKS
  const chosenClass = classes.data?.find((c) => c.id === classId)
  const section = chosenClass?.sections.find((s) => s.id === sectionId)

  return (
    <PageContainer>
      <PageHeader title="ID cards" description="Print student and staff ID cards in the school's card design." />
      <div className="grid gap-4 md:grid-cols-2">
        <Card>
          <CardHeader title="Student ID cards" description="Everyone studying in a class and section." />
          <CardBody className="space-y-3">
            <div className="grid gap-3 sm:grid-cols-2">
              <Choice label="Class">
                {(id) => (
                  <select id={id} className={fieldStyles} value={classId}
                    onChange={(e) => { setClassId(e.target.value); setSectionId('') }}>
                    <option value="">Choose a class</option>
                    {(classes.data ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                  </select>
                )}
              </Choice>
              <Choice label="Section">
                {(id) => (
                  <select id={id} className={fieldStyles} value={sectionId} disabled={!chosenClass}
                    onChange={(e) => setSectionId(e.target.value)}>
                    <option value="">{chosenClass ? 'Choose a section' : 'Choose a class first'}</option>
                    {(chosenClass?.sections ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                  </select>
                )}
              </Choice>
              <Choice label="Look">
                {(id) => <LookSelect id={id} looks={studentLooks} value={studentLook} onChange={setStudentLook} />}
              </Choice>
              <Choice label="Valid for">
                {(id) => <ValidSelect id={id} value={studentValid} onChange={setStudentValid} />}
              </Choice>
            </div>
            <Button leftIcon={<IdCard className="size-4" aria-hidden="true" />} disabled={!section}
              onClick={() => chosenClass && section && setShowing({
                kind: 'section', id: section.id, label: `${chosenClass.name} ${section.name}`, look: studentLook, validFor: studentValid,
              })}>
              Print student cards
            </Button>
          </CardBody>
        </Card>
        {canStaff && (
          <Card>
            <CardHeader title="Staff ID cards" description="Everyone working here, those on leave included." />
            <CardBody className="space-y-3">
              <div className="grid gap-3 sm:grid-cols-2">
                <Choice label="Look">
                  {(id) => <LookSelect id={id} looks={staffLooks} value={staffLook} onChange={setStaffLook} />}
                </Choice>
                <Choice label="Valid for">
                  {(id) => <ValidSelect id={id} value={staffValid} onChange={setStaffValid} />}
                </Choice>
              </div>
              <Button leftIcon={<IdCard className="size-4" aria-hidden="true" />}
                onClick={() => setShowing({ kind: 'allStaff', look: staffLook, validFor: staffValid })}>
                Print staff cards
              </Button>
            </CardBody>
          </Card>
        )}
      </div>
      {showing && <IdCardPreviewDialog target={showing} onClose={() => setShowing(null)} />}
    </PageContainer>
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

function LookSelect({ id, looks, value, onChange }: {
  id: string
  looks: IdCardLook[]
  value: IdCardLook
  onChange: (look: IdCardLook) => void
}) {
  return (
    <select id={id} className={fieldStyles} value={value} onChange={(e) => onChange(e.target.value as IdCardLook)}>
      {looks.map((l) => <option key={l} value={l}>{LOOK_LABELS[l]}</option>)}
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
