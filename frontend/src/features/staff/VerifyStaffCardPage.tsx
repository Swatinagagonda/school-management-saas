import { useQuery } from '@tanstack/react-query'
import { CheckCircle2, ScanLine, XCircle } from 'lucide-react'
import { useEffect } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { checkStaffCard } from '@/api/endpoints/staff'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Card, CardBody } from '@/components/ui/Card'
import { Skeleton } from '@/components/ui/States'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'

/**
 * Where a staff ID card's QR code leads: whose card it is, and whether it is
 * valid. For anyone signed in on this school's staff.
 *
 * The card's code is a credential. It arrives in the address (/v/<code>,
 * printed in capitals), is moved at once into the page's memory and out of
 * the address bar and history, goes to the server in a request body, and is
 * never shown on the page or in an error.
 */
export function VerifyStaffCardPage() {
  const { code: fromAddress } = useParams()
  const location = useLocation()
  const navigate = useNavigate()
  const { can } = useAuth()
  // Printed in capitals; the server's code is in small letters.
  const code = (fromAddress ?? (location.state as { code?: string } | null)?.code)?.toLowerCase()

  useEffect(() => {
    if (fromAddress) navigate('/v', { replace: true, state: { code: fromAddress } })
  }, [fromAddress, navigate])

  const allowed = can('staff_card:verify')
  const check = useQuery({
    queryKey: ['staff-card-check', code],
    queryFn: () => checkStaffCard(code!),
    enabled: Boolean(code) && allowed,
    staleTime: 0,
    gcTime: 0,
    retry: false,
  })

  return (
    <PageContainer width="narrow">
      <PageHeader title="Check a staff ID card" />
      {!allowed ? (
        <Alert tone="danger">Only the school's staff can check staff ID cards.</Alert>
      ) : !code ? (
        <Card>
          <CardBody className="flex items-center gap-3 text-sm text-ink-700">
            <ScanLine className="size-6 shrink-0 text-ink-500" aria-hidden="true" />
            Scan the QR code on a staff ID card with your phone's camera to see whether it is valid.
          </CardBody>
        </Card>
      ) : check.isPending ? (
        <Card><CardBody className="space-y-3"><Skeleton className="mx-auto h-40 w-32" /><Skeleton className="mx-auto h-6 w-48" /></CardBody></Card>
      ) : check.isError ? (
        <Alert tone="danger">
          {check.error instanceof ApiError && check.error.status === 403
            ? "Only the school's staff can check staff ID cards."
            : 'The card could not be checked. Check the internet connection and scan it again.'}
        </Alert>
      ) : (
        <Result answer={check.data} />
      )}
    </PageContainer>
  )
}

function Result({ answer }: { answer: NonNullable<Awaited<ReturnType<typeof checkStaffCard>>> }) {
  const valid = answer.result === 'VALID'
  return (
    <Card>
      <CardBody className="flex flex-col items-center gap-4 py-8 text-center">
        {answer.fullName && (
          answer.photo ? (
            <img src={answer.photo} alt={`Photo of ${answer.fullName}`}
              className="h-44 w-36 rounded-xl border border-ink-200 object-cover" />
          ) : (
            <div className="flex h-44 w-36 items-center justify-center rounded-xl border border-ink-200 text-sm text-ink-500">
              No photo
            </div>
          )
        )}
        {answer.fullName && (
          <div>
            <p className="text-xl font-semibold text-ink-900">{answer.fullName}</p>
            {answer.designation && <p className="text-base font-medium text-ink-700">{answer.designation}</p>}
          </div>
        )}
        <div
          role="status"
          data-testid="card-result"
          className={cn('flex items-center gap-2 rounded-full px-5 py-2 text-lg font-bold',
            valid ? 'bg-success-50 text-success-800' : 'bg-danger-50 text-danger-800')}
        >
          {valid
            ? <CheckCircle2 className="size-6" aria-hidden="true" />
            : <XCircle className="size-6" aria-hidden="true" />}
          {valid ? 'Valid' : 'Not valid'}
        </div>
        {answer.reason && <p className="max-w-sm text-sm text-ink-700">{answer.reason}</p>}
      </CardBody>
    </Card>
  )
}
