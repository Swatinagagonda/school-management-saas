import { useMutation, useQuery } from '@tanstack/react-query'
import { CheckCircle2, CircleAlert, Clock, Smartphone } from 'lucide-react'
import { useEffect, useState, type ReactNode } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchPayPage, fetchSimulatedAmount, paySimulated, startPayment } from '@/api/endpoints/onlinePayments'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Skeleton } from '@/components/ui/States'
import { formatMoney } from '@/features/finance/money'
import { showMonth } from '@/lib/dates'

/** How long the page keeps asking the server after the parent comes back. */
const CONFIRM_FOR_MS = 120_000

function Frame({ school, children }: { school?: string; children: ReactNode }) {
  return (
    <div className="flex min-h-dvh items-start justify-center bg-canvas px-4 py-10 sm:items-center">
      <main className="w-full max-w-md rounded-2xl border border-ink-200 bg-white p-6 shadow-sm">
        {school && <p className="text-sm font-semibold text-ink-500">{school}</p>}
        {children}
      </main>
    </div>
  )
}

/**
 * A parent paying a fee, from the link in a reminder or the portal's Pay now.
 *
 * Shows only what the server says. Coming back from the gateway, the page does
 * not take the gateway's word passed through the browser: it asks the server,
 * which knows only what the gateway's signed message (or its API) told it, and
 * keeps asking for two minutes.
 */
export function PayPage() {
  const { token = '' } = useParams()
  const [params] = useSearchParams()
  // Back from the gateway: Razorpay adds razorpay_* to the address; the
  // simulated checkout adds returned=1. Their values are not used.
  const returned = params.has('returned') || [...params.keys()].some((k) => k.startsWith('razorpay_'))
  const [startedAt] = useState(() => Date.now())
  const [timedOut, setTimedOut] = useState(false)
  useEffect(() => {
    if (!returned) return
    const timer = setTimeout(() => setTimedOut(true), CONFIRM_FOR_MS)
    return () => clearTimeout(timer)
  }, [returned])

  const query = useQuery({
    queryKey: ['pay', token],
    queryFn: () => fetchPayPage(token),
    retry: false,
    refetchInterval: (q) =>
      returned && q.state.data?.state === 'PAYABLE' && Date.now() - startedAt < CONFIRM_FOR_MS ? 3000 : false,
  })
  const start = useMutation({
    mutationFn: () => startPayment(token),
    onSuccess: ({ redirectUrl }) => window.location.assign(redirectUrl),
  })

  if (query.isPending) {
    return (
      <Frame>
        <Skeleton className="h-40 w-full" />
      </Frame>
    )
  }
  if (query.isError) {
    return (
      <Frame>
        <Message tone="danger" title="This payment link is not valid">
          {query.error instanceof ApiError && query.error.status === 429
            ? 'Too many tries. Please wait a minute and try again.'
            : 'Please check the link in the message from the school, or contact the school office.'}
        </Message>
      </Frame>
    )
  }

  const page = query.data
  const confirming = returned && page.state === 'PAYABLE'
  const gaveUp = confirming && timedOut

  return (
    <Frame school={page.schoolName}>
      <div className="mt-1 flex items-center justify-between gap-2">
        <h1 className="text-xl font-semibold text-ink-950">Fee payment</h1>
        {page.testMode && <Badge tone="info">Test mode — no real money</Badge>}
      </div>
      <dl className="mt-4 grid grid-cols-2 gap-x-4 gap-y-2 text-sm">
        <dt className="text-ink-500">Student</dt>
        <dd className="text-right font-medium text-ink-900">{page.studentName}</dd>
        <dt className="text-ink-500">Fee</dt>
        <dd className="text-right text-ink-900">{showMonth(page.billingPeriod)}</dd>
        <dt className="text-ink-500">Fee bill</dt>
        <dd className="text-right font-mono text-xs text-ink-700">{page.invoiceNumber}</dd>
      </dl>

      <div className="mt-6">
        {page.state === 'PAID' && (
          <Message tone="success" title="Paid">
            {page.receiptNumber
              ? `${formatMoney(page.paidAmount ?? '0')} received. Receipt ${page.receiptNumber}. Thank you.`
              : 'Nothing is owed on this fee.'}
          </Message>
        )}
        {page.state === 'REFUND_DUE' && (
          <Message tone="warning" title="Payment received, to be refunded">
            Your payment reached the school but could not be matched to this fee, so the school will refund it.
            Please contact the school office.
          </Message>
        )}
        {page.state === 'NOT_PAYABLE' && (
          <Message tone="neutral" title="Nothing to pay here">
            This fee cannot be paid online. Please contact the school office.
          </Message>
        )}
        {page.state === 'UNAVAILABLE' && (
          <Message tone="neutral" title="Online payment is not available">
            The school is not taking payments online just now. Please pay at the school office.
          </Message>
        )}
        {confirming && !gaveUp && (
          <Message tone="neutral" title="Confirming your payment…" icon={<Clock className="size-5" aria-hidden="true" />}>
            We are waiting for the bank to confirm. This can take a minute. Please do not pay again.
          </Message>
        )}
        {gaveUp && (
          <Message tone="warning" title="Not confirmed yet">
            We have not heard from the bank yet. If money was taken from your account, the receipt will follow and
            nothing more is needed. Please do not pay again; check this page later.
          </Message>
        )}
        {page.state === 'PAYABLE' && !confirming && (
          <>
            <p className="text-sm text-ink-500">Amount due now</p>
            <p className="text-3xl font-semibold text-ink-950 tabular-nums">{formatMoney(page.amountDue)}</p>
            <Button className="mt-5 w-full" size="lg" isLoading={start.isPending} onClick={() => start.mutate()}
              leftIcon={<Smartphone className="size-4" aria-hidden="true" />}>
              Pay {formatMoney(page.amountDue)} by UPI
            </Button>
            {start.isError && (
              <p role="alert" className="mt-3 text-sm text-danger-700">
                {start.error instanceof ApiError ? start.error.message : 'The payment could not be started. Try again.'}
              </p>
            )}
            <p className="mt-3 text-xs text-ink-500">
              The whole amount, by UPI, through the school's payment provider. You get a receipt when it is confirmed.
            </p>
          </>
        )}
      </div>
    </Frame>
  )
}

/**
 * Test mode only: what the simulated gateway shows in place of Razorpay. Its
 * Pay button makes the server deliver a signed webhook, as Razorpay would.
 */
export function SimulatedCheckoutPage() {
  const { token = '', linkId = '' } = useParams()
  const navigate = useNavigate()
  const amount = useQuery({ queryKey: ['pay', token, 'simulated', linkId], queryFn: () => fetchSimulatedAmount(token, linkId), retry: false })
  const pay = useMutation({
    mutationFn: () => paySimulated(token, linkId),
    onSuccess: () => navigate(`/pay/${token}?returned=1`),
  })

  return (
    <Frame school="Simulated UPI">
      <div className="mt-1 flex items-center justify-between gap-2">
        <h1 className="text-xl font-semibold text-ink-950">Pay by UPI</h1>
        <Badge tone="info">Test mode — no real money</Badge>
      </div>
      {amount.isError ? (
        <div className="mt-6">
          <Message tone="neutral" title="This payment has closed">
            Go back and start again.
          </Message>
        </div>
      ) : (
        <>
          <p className="mt-6 text-sm text-ink-500">Amount</p>
          <p className="text-3xl font-semibold text-ink-950 tabular-nums">{amount.data ? formatMoney(amount.data.amount) : '…'}</p>
          <Button className="mt-5 w-full" size="lg" disabled={!amount.data} isLoading={pay.isPending} onClick={() => pay.mutate()}>
            Approve in UPI app (simulated)
          </Button>
          {pay.isError && (
            <p role="alert" className="mt-3 text-sm text-danger-700">
              {pay.error instanceof ApiError ? pay.error.message : 'The simulated payment failed.'}
            </p>
          )}
        </>
      )}
      <Link to={`/pay/${token}`} className="mt-4 inline-block text-sm font-medium text-brand-700 hover:text-brand-800">
        Cancel
      </Link>
    </Frame>
  )
}

function Message({ tone, title, icon, children }: {
  tone: 'success' | 'warning' | 'danger' | 'neutral'
  title: string
  icon?: ReactNode
  children: ReactNode
}) {
  const styles = {
    success: 'border-success-200 bg-success-50 text-success-700',
    warning: 'border-warning-200 bg-warning-50 text-warning-700',
    danger: 'border-danger-100 bg-danger-50 text-danger-700',
    neutral: 'border-ink-200 bg-ink-50 text-ink-700',
  }[tone]
  const Icon = tone === 'success' ? CheckCircle2 : CircleAlert
  return (
    <div role="status" className={`flex gap-3 rounded-xl border px-4 py-3 text-sm ${styles}`}>
      {icon ?? <Icon className="size-5 shrink-0" aria-hidden="true" />}
      <div>
        <p className="font-semibold">{title}</p>
        <p className="mt-0.5">{children}</p>
      </div>
    </div>
  )
}
