import { useMutation, useQuery } from '@tanstack/react-query'
import { CheckCircle2, FileDown, IdCard, KeyRound, UserPlus, UserRound } from 'lucide-react'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { downloadJoiningForm } from '@/api/endpoints/studentPdfs'
import { fetchStaffMember } from '@/api/endpoints/staff'
import { PageContainer } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { useAuth } from '@/features/auth/AuthProvider'
import { DocumentsProofButton } from '@/features/students/DocumentsProofButton'
import { IdCardPreviewDialog } from '@/features/students/IdCards'
import { errorText } from '@/features/students/useStudentPdfs'
import { JoiningSteps } from './JoiningSteps'

/**
 * Adding a staff member, step 4: Done (owner, 2026-11-07). The joining form, the document receipt (once one
 * document was received), the staff ID card (the existing preview), the sign-in details when an account was
 * made, then the staff page or the next person. File names carry the name and employee number.
 */
export function JoiningDonePage() {
  const { id = '' } = useParams()
  const { can } = useAuth()
  const toast = useToast()
  const [card, setCard] = useState(false)
  const member = useQuery({ queryKey: ['staff', id], queryFn: () => fetchStaffMember(id), enabled: Boolean(id) })
  const form = useMutation({
    mutationFn: () => downloadJoiningForm(id),
    onSuccess: () => toast.success('The joining form is in your downloads.'),
    onError: (err) => toast.error(errorText(err, 'Could not make the joining form.')),
  })
  const m = member.data

  return (
    <PageContainer width="narrow">
      <JoiningSteps current={4} staffId={id} teaching={m?.staffType === 'TEACHING'} />
      <Card>
        <CardBody className="space-y-5">
          <div className="flex items-start gap-3">
            <CheckCircle2 className="mt-0.5 size-7 shrink-0 text-success-600" aria-hidden="true" />
            <div className="min-w-0">
              {m ? (
                <>
                  <h1 className="text-xl font-semibold text-ink-950">{m.fullName} has joined</h1>
                  <p className="text-sm text-ink-600">Employee number {m.employeeNumber} · {m.designation}</p>
                </>
              ) : (
                <Skeleton className="h-12 w-64" />
              )}
            </div>
          </div>

          <div className="grid gap-2.5 sm:grid-cols-2">
            <Button size="lg" onClick={() => form.mutate()} isLoading={form.isPending} leftIcon={<FileDown className="size-5" aria-hidden="true" />}>
              Download joining form
            </Button>
            {m && can('staff_document:manage') && (
              <DocumentsProofButton studentId={id} name={m.fullName} size="lg" kind="staff" label="Download document receipt" />
            )}
            {m?.status === 'ACTIVE' && (
              <Button size="lg" variant="secondary" onClick={() => setCard(true)} leftIcon={<IdCard className="size-5" aria-hidden="true" />}>
                Download staff ID card
              </Button>
            )}
          </div>

          {m?.hasLogin && (
            <Alert tone="info" icon={<KeyRound className="size-4" aria-hidden="true" />} title="Sign-in details">
              {m.fullName.split(' ')[0]} signs in with <span className="font-medium">{m.loginEmail}</span> and the temporary
              password you set, and is asked to choose their own the first time. Share the password in person, not by
              message.
            </Alert>
          )}

          <div className="flex flex-col gap-2 border-t border-ink-100 pt-4 sm:flex-row sm:justify-between">
            <Link
              to={`/staff/${id}`}
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-lg px-3 text-sm font-medium text-brand-700 hover:bg-brand-50"
            >
              <UserRound className="size-4" aria-hidden="true" />
              Open staff page
            </Link>
            <Link
              to="/staff/new"
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 text-sm font-medium text-white hover:bg-brand-700"
            >
              <UserPlus className="size-4" aria-hidden="true" />
              Add another staff member
            </Link>
          </div>
        </CardBody>
      </Card>
      {card && m && <IdCardPreviewDialog target={{ kind: 'staff', id, name: m.fullName }} onClose={() => setCard(false)} />}
    </PageContainer>
  )
}
