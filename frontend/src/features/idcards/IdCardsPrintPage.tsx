import { useQuery } from '@tanstack/react-query'
import { GraduationCap, Users } from 'lucide-react'
import { useId, useState } from 'react'
import { fetchSavedLooks, LOOK_LABELS, type IdCardLook } from '@/api/endpoints/idCardDesign'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { IdCardPreviewDialog, SectionIdCardsDialog } from '@/features/students/IdCards'

const LOOKS: IdCardLook[] = ['CLASSIC', 'MODERN_UPRIGHT', 'MODERN_SIDEWAYS']

/**
 * ID cards › Print (owner, 2026-11-30): student cards for a class and section, and every staff member's card, in
 * one place, with the same previews, PDFs and prints as the Students and Staff lists. A small Look dropdown on each
 * picks the look for this print; it starts on the look saved on the Design tab.
 */
export function IdCardsPrintPage() {
  const { can } = useAuth()
  const [students, setStudents] = useState(false)
  const [staff, setStaff] = useState(false)
  const canStaff = can('staff:read')
  const saved = useQuery({ queryKey: ['id-cards', 'looks'], queryFn: fetchSavedLooks, staleTime: 60_000 })
  // The saved looks, once known, are where the dropdowns start; a look picked here wins.
  const [pickedStudentLook, setStudentLook] = useState<IdCardLook | null>(null)
  const [pickedStaffLook, setStaffLook] = useState<IdCardLook | null>(null)
  const studentLook: IdCardLook = pickedStudentLook ?? saved.data?.student ?? 'CLASSIC'
  const staffLook: IdCardLook = pickedStaffLook ?? saved.data?.staff ?? 'CLASSIC'

  return (
    <PageContainer>
      <PageHeader title="ID cards" description="Print student and staff ID cards in the school's card design." />
      <div className="grid gap-4 md:grid-cols-2">
        <Card>
          <CardHeader title="Student ID cards" description="Everyone studying in a class and section." />
          <CardBody className="flex flex-wrap items-end gap-3">
            <LookSelect label="Look" value={studentLook} onChange={setStudentLook} />
            <Button leftIcon={<GraduationCap className="size-4" aria-hidden="true" />} onClick={() => setStudents(true)}>
              Choose class and section
            </Button>
          </CardBody>
        </Card>
        {canStaff && (
          <Card>
            <CardHeader title="Staff ID cards" description="Every active staff member, one card each." />
            <CardBody className="flex flex-wrap items-end gap-3">
              <LookSelect label="Look" value={staffLook} onChange={setStaffLook} />
              <Button leftIcon={<Users className="size-4" aria-hidden="true" />} onClick={() => setStaff(true)}>
                Staff ID cards
              </Button>
            </CardBody>
          </Card>
        )}
      </div>
      {students && (
        <SectionIdCardsDialog initial={{ classId: '', sectionId: '' }} look={studentLook} onClose={() => setStudents(false)} />
      )}
      {staff && <IdCardPreviewDialog target={{ kind: 'allStaff', look: staffLook }} onClose={() => setStaff(false)} />}
    </PageContainer>
  )
}

function LookSelect({ label, value, onChange }: { label: string; value: IdCardLook; onChange: (look: IdCardLook) => void }) {
  const id = useId()
  return (
    <div className="w-44">
      <label htmlFor={id} className="mb-1 block text-xs font-medium text-ink-600">{label}</label>
      <select id={id} className={`${fieldStyles} py-1.5`} value={value} onChange={(e) => onChange(e.target.value as IdCardLook)}>
        {LOOKS.map((l) => <option key={l} value={l}>{LOOK_LABELS[l]}</option>)}
      </select>
    </div>
  )
}
