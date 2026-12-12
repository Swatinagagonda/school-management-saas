import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { fetchIdCardDesign, type IdCardDesignView } from '@/api/endpoints/idCardDesign'
import { fetchSchool } from '@/api/endpoints/schoolAdmin'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { ErrorState, Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { OwnPicture } from '@/features/settings/IdCardDesignPage'
import { SchoolLogoCard } from '@/features/settings/SchoolLogoCard'
import { CardSignature } from './IdCardStyleEditorPage'

/**
 * ID card management › School pictures (owner, 2026-12-11): what is uploaded once and goes on every card, together:
 * the school's logo, the principal's signature for the cards, and the school's own card pictures, front and back, for
 * student and for staff cards -- each with what it is for.
 */
export function SchoolPicturesPage() {
  const { can } = useAuth()
  const queryClient = useQueryClient()
  const [error, setError] = useState<string | null>(null)
  const design = useQuery({ queryKey: ['settings', 'id-card-design'], queryFn: fetchIdCardDesign })
  const school = useQuery({ queryKey: ['settings', 'school'], queryFn: fetchSchool, enabled: can('school:read') })
  const updated = (view: IdCardDesignView) => {
    queryClient.setQueryData(['settings', 'id-card-design'], view)
    void queryClient.invalidateQueries({ queryKey: ['id-card-gallery'] })
  }
  const d = design.data
  return (
    <PageContainer width="narrow">
      <PageHeader title="School pictures" description="Uploaded once, printed on every card." />
      {error && <Alert tone="danger" className="mb-4">{error}</Alert>}
      {design.isPending && <Skeleton className="h-72 w-full" />}
      {design.isError && <ErrorState message="The card pictures could not be loaded." onRetry={() => void design.refetch()} />}
      {d && (
        <div className="space-y-5">
          {can('school:read') && school.data && (
            <div>
              <p className="mb-2 text-sm text-ink-600">The logo prints at the top of every card, and on receipts and report cards.</p>
              <SchoolLogoCard logoUrl={school.data.logoUrl} canEdit={can('school:configure')} />
            </div>
          )}
          <Card>
            <CardHeader title="Principal's signature on the cards" description="Printed above “Principal” on the cards that show a signature." />
            <CardBody><CardSignature url={d.cardSignatureUrl ?? null} onError={setError} /></CardBody>
          </Card>
          <Card>
            <CardHeader title="Student cards: your own pictures"
              description="A picture made for your school (for example by a printer) that fills the card; the photo and details print on top." />
            <CardBody className="space-y-4">
              <OwnPicture kind="STUDENT" url={d.studentPictureUrl ?? null} onChanged={updated} onError={setError} />
              <OwnPicture back kind="STUDENT" url={d.studentBackPictureUrl ?? null} onChanged={updated} onError={setError} />
            </CardBody>
          </Card>
          {can('staff:read') && (
            <Card>
              <CardHeader title="Staff cards: your own pictures" description="The same for staff cards." />
              <CardBody className="space-y-4">
                <OwnPicture kind="STAFF" url={d.staffPictureUrl ?? null} onChanged={updated} onError={setError} />
                <OwnPicture back kind="STAFF" url={d.staffBackPictureUrl ?? null} onChanged={updated} onError={setError} />
              </CardBody>
            </Card>
          )}
        </div>
      )}
    </PageContainer>
  )
}
