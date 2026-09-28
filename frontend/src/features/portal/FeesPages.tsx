import { useQuery } from '@tanstack/react-query'
import { Receipt, Wallet } from 'lucide-react'
import { useParams } from 'react-router-dom'
import { fetchChildInvoices, fetchChildPayments, scopeKey, childScope } from '@/api/endpoints/portal'
import { Badge } from '@/components/ui/Badge'
import { Card } from '@/components/ui/Card'
import { EmptyState } from '@/components/ui/States'
import { formatMoney, isPositive } from '@/features/finance/money'
import { formatDate, humanize, invoiceTone, paymentTone } from './format'
import { PortalQuery } from './PortalQuery'

/*
 * Fees are a parent's view only (D1). These routes sit behind portal:fees
 * in the router, which is a convenience; the server refuses the calls to
 * anyone without it, and the screen shows that refusal if it ever happens.
 */

export function InvoicesPage() {
  const { childId = '' } = useParams()
  const query = useQuery({
    queryKey: [...scopeKey(childScope(childId)), 'invoices'],
    queryFn: () => fetchChildInvoices(childId),
  })

  return (
    <PortalQuery
      query={query}
      subject="these fees"
      isEmpty={(invoices) => invoices.length === 0}
      empty={
        <EmptyState
          title="No invoices yet"
          description="Bills the school issues appear here."
          icon={<Receipt className="size-6" aria-hidden="true" />}
        />
      }
    >
      {(invoices) => (
        <Card>
          <ul className="divide-y divide-ink-100">
            {invoices.map((invoice) => (
              <li key={invoice.id} className="grid gap-2 px-5 py-4 sm:grid-cols-[1fr_auto] sm:items-center">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <p className="font-medium text-ink-900">{invoice.billingPeriod}</p>
                    <Badge tone={invoiceTone(invoice.status)}>{humanize(invoice.status)}</Badge>
                  </div>
                  <p className="text-sm text-ink-500">
                    {invoice.invoiceNumber} · due {formatDate(invoice.dueDate)}
                  </p>
                  {(isPositive(invoice.discountAmount) || isPositive(invoice.fineAmount)) && (
                    <p className="text-sm text-ink-500">
                      {isPositive(invoice.discountAmount) && `Includes a discount of ${formatMoney(invoice.discountAmount)}`}
                      {isPositive(invoice.discountAmount) && isPositive(invoice.fineAmount) && ' · '}
                      {isPositive(invoice.fineAmount) && `Late fee ${formatMoney(invoice.fineAmount)}`}
                    </p>
                  )}
                </div>
                <dl className="grid grid-cols-3 gap-4 text-sm sm:text-right">
                  <div>
                    <dt className="text-ink-500">Amount</dt>
                    <dd className="font-medium text-ink-900">{formatMoney(invoice.netAmount)}</dd>
                  </div>
                  <div>
                    <dt className="text-ink-500">Paid</dt>
                    <dd className="font-medium text-ink-900">{formatMoney(invoice.paidAmount)}</dd>
                  </div>
                  <div>
                    <dt className="text-ink-500">Balance</dt>
                    <dd className="font-semibold text-ink-900">{formatMoney(invoice.balanceAmount)}</dd>
                  </div>
                </dl>
              </li>
            ))}
          </ul>
        </Card>
      )}
    </PortalQuery>
  )
}

export function PaymentsPage() {
  const { childId = '' } = useParams()
  const query = useQuery({
    queryKey: [...scopeKey(childScope(childId)), 'payments'],
    queryFn: () => fetchChildPayments(childId),
  })

  return (
    <PortalQuery
      query={query}
      subject="these payments"
      isEmpty={(payments) => payments.length === 0}
      empty={
        <EmptyState
          title="No payments yet"
          description="Receipts for payments the school has recorded appear here."
          icon={<Wallet className="size-6" aria-hidden="true" />}
        />
      }
    >
      {(payments) => (
        <Card>
          <ul className="divide-y divide-ink-100">
            {payments.map((payment) => (
              <li key={payment.id} className="flex items-center justify-between gap-4 px-5 py-4">
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <p className="font-medium text-ink-900">{payment.receiptNumber}</p>
                    <Badge tone={paymentTone(payment.status)}>
                      {payment.reversal ? 'Reversal' : humanize(payment.status)}
                    </Badge>
                  </div>
                  <p className="text-sm text-ink-500">
                    {formatDate(payment.paymentDate)} · {humanize(payment.method)}
                    {payment.referenceNumber && ` · ref ${payment.referenceNumber}`}
                  </p>
                </div>
                <p className="shrink-0 font-semibold text-ink-900">{formatMoney(payment.amount)}</p>
              </li>
            ))}
          </ul>
        </Card>
      )}
    </PortalQuery>
  )
}
