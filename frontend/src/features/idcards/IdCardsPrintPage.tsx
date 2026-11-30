import { GraduationCap, Users } from 'lucide-react'
import { useState } from 'react'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { useAuth } from '@/features/auth/AuthProvider'
import { IdCardPreviewDialog, SectionIdCardsDialog } from '@/features/students/IdCards'

/**
 * ID cards › Print (owner, 2026-11-30): ID cards have their own menu link. Student cards for a class and section,
 * and every staff member's card, in one place. The same previews, PDFs and prints as the Students and Staff lists.
 */
export function IdCardsPrintPage() {
  const { can } = useAuth()
  const [students, setStudents] = useState(false)
  const [staff, setStaff] = useState(false)
  const canStaff = can('staff:read')

  return (
    <PageContainer>
      <PageHeader title="ID cards" description="Print student and staff ID cards in the school's card design." />
      <div className="grid gap-4 md:grid-cols-2">
        <Card>
          <CardHeader title="Student ID cards" description="Everyone studying in a class and section." />
          <CardBody>
            <Button leftIcon={<GraduationCap className="size-4" aria-hidden="true" />} onClick={() => setStudents(true)}>
              Choose class and section
            </Button>
          </CardBody>
        </Card>
        {canStaff && (
          <Card>
            <CardHeader title="Staff ID cards" description="Every active staff member, one card each." />
            <CardBody>
              <Button leftIcon={<Users className="size-4" aria-hidden="true" />} onClick={() => setStaff(true)}>
                Staff ID cards
              </Button>
            </CardBody>
          </Card>
        )}
      </div>
      {students && <SectionIdCardsDialog initial={{ classId: '', sectionId: '' }} onClose={() => setStudents(false)} />}
      {staff && <IdCardPreviewDialog target={{ kind: 'allStaff' }} onClose={() => setStaff(false)} />}
    </PageContainer>
  )
}
