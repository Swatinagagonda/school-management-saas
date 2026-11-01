import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Banknote, Plus, TrendingDown, TrendingUp, Wallet } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import {
  deleteExpense,
  fetchCollectionSummary,
  fetchExpenses,
  recordExpense,
} from '@/api/endpoints/finance'
import type { PaymentMethod } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { StatCard, type StatTone } from '@/components/ui/StatCard'
import { compareMoney, formatMoney } from './money'
import { localToday } from '@/lib/dates'
import { methodLabel } from '@/features/finance/print/format'
import { useSaved } from '@/lib/useSaved'

function monthStart(): string {
  const now = new Date()
  return new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), 1))
    .toISOString()
    .slice(0, 10)
}

function today(): string {
  return localToday()
}

/**
 * The simple ledger in one view: what came in, what went out.
 *
 * Net position is labelled exactly that, never "profit". Profit would require
 * accruals and a matching principle this module deliberately does not model
 * (assumption A5), and a school making a decision on a cash difference it
 * believes is profit would be worse served than by no number at all.
 */
export function FinanceOverviewPage() {
  const confirm = useConfirm()
  const toast = useToast()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const canManageExpenses = can('expense:manage')

  const [from, setFrom] = useState(monthStart())
  const [to, setTo] = useState(today())
  const [showForm, setShowForm] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const [category, setCategory] = useState('')
  const [description, setDescription] = useState('')
  const [amount, setAmount] = useState('')
  const [expenseDate, setExpenseDate] = useState(today())
  const [method, setMethod] = useState<PaymentMethod>('CASH')

  const summaryQuery = useQuery({
    queryKey: ['finance', 'summary', from, to],
    queryFn: () => fetchCollectionSummary(from, to),
  })

  const expensesQuery = useQuery({
    queryKey: ['finance', 'expenses'],
    queryFn: () => fetchExpenses(0, 10),
    enabled: canManageExpenses,
  })

  const button = useSaved()
  const save = useMutation({
    mutationFn: () =>
      recordExpense({
        category,
        description,
        amount,
        expenseDate,
        paymentMethod: method,
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['finance'] })
      button.markSavedThen(() => {
        setShowForm(false)
        setCategory('')
        setDescription('')
        setAmount('')
      })
    },
  })

  const remove = useMutation({
    mutationFn: deleteExpense,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['finance'] }),
  })

  async function onSave() {
    setError(null)
    try {
      await save.mutateAsync()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not record this expense.')
    }
  }


  const summary = summaryQuery.data
  const positive = summary ? compareMoney(summary.netPosition, '0') >= 0 : true

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Income & expenses"
        description="Collections and expenses over a period."
        action={
          canManageExpenses ? (
            <Button
              onClick={() => setShowForm((open) => !open)}
              leftIcon={<Plus className="size-4" aria-hidden="true" />}
            >
              Add expense
            </Button>
          ) : undefined
        }
      />

      <Card className="mb-6">
        <CardBody>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="from" className="block text-sm font-medium text-ink-700">
                From
              </label>
              <input
                id="from"
                type="date"
                className={fieldStyles}
                value={from}
                onChange={(e) => setFrom(e.target.value)}
              />
            </div>
            <div className="space-y-1.5">
              <label htmlFor="to" className="block text-sm font-medium text-ink-700">
                To
              </label>
              <input
                id="to"
                type="date"
                className={fieldStyles}
                value={to}
                onChange={(e) => setTo(e.target.value)}
              />
            </div>
          </div>
        </CardBody>
      </Card>

      {error && (
        <div
          role="alert"
          className="mb-4 flex items-start gap-2 rounded-lg border border-danger-100 bg-danger-50/70 px-3 py-2.5 text-sm text-danger-700"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>{error}</span>
        </div>
      )}

      {showForm && canManageExpenses && (
        <Card className="mb-6">
          <CardHeader title="New expense" />
          <CardBody className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <label htmlFor="category" className="block text-sm font-medium text-ink-700">
                  Category
                </label>
                <input
                  id="category"
                  className={fieldStyles}
                  placeholder="Utilities, Salaries, Maintenance…"
                  value={category}
                  onChange={(e) => setCategory(e.target.value)}
                />
              </div>
              <div className="space-y-1.5">
                <label htmlFor="expenseAmount" className="block text-sm font-medium text-ink-700">
                  Amount
                </label>
                <input
                  id="expenseAmount"
                  className={fieldStyles}
                  inputMode="decimal"
                  placeholder="0.00"
                  value={amount}
                  onChange={(e) => setAmount(e.target.value)}
                />
              </div>
              <div className="space-y-1.5 sm:col-span-2">
                <label htmlFor="description" className="block text-sm font-medium text-ink-700">
                  Description
                </label>
                <input
                  id="description"
                  className={fieldStyles}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                />
              </div>
              <div className="space-y-1.5">
                <label htmlFor="expenseDate" className="block text-sm font-medium text-ink-700">
                  Date
                </label>
                <input
                  id="expenseDate"
                  type="date"
                  className={fieldStyles}
                  max={today()}
                  value={expenseDate}
                  onChange={(e) => setExpenseDate(e.target.value)}
                />
              </div>
              <div className="space-y-1.5">
                <label htmlFor="expenseMethod" className="block text-sm font-medium text-ink-700">
                  Paid by
                </label>
                <select
                  id="expenseMethod"
                  className={fieldStyles}
                  value={method}
                  onChange={(e) => setMethod(e.target.value as PaymentMethod)}
                >
                  <option value="CASH">Cash</option>
                  <option value="CHEQUE">Cheque</option>
                  <option value="BANK_TRANSFER">Bank transfer</option>
                  <option value="CARD">Card</option>
                </select>
              </div>
            </div>

            <div className="flex justify-end gap-3">
              <Button variant="secondary" onClick={() => setShowForm(false)}>
                Cancel
              </Button>
              <Button
                onClick={() => void onSave()}
                isLoading={save.isPending}
                disabled={!category || !description || !amount}
                saved={button.saved}
              >
                Save expense
              </Button>
            </div>
          </CardBody>
        </Card>
      )}

      {summaryQuery.isPending && (
        <Card>
          <CardBody className="p-0">
            <TableSkeleton rows={3} columns={4} />
          </CardBody>
        </Card>
      )}

      {summaryQuery.isError && (
        <Card>
          <CardBody className="p-0">
            <ErrorState
              message={
                summaryQuery.error instanceof ApiError
                  ? summaryQuery.error.message
                  : 'An unexpected error occurred.'
              }
              onRetry={() => void summaryQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}

      {summary && (
        <>
          <div className="mb-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <StatTile label="Billed" value={summary.billed} icon={Banknote} tone="brand" />
            <StatTile label="Collected" value={summary.collected} icon={TrendingUp} tone="success" />
            <StatTile label="Outstanding" value={summary.outstanding} icon={Wallet} tone="warning" />
            <StatTile label="Expenses" value={summary.expenses} icon={TrendingDown} tone="danger" />
          </div>

          <Card className="mb-6">
            <CardBody>
              <p className="text-sm font-medium text-ink-500">Net position (collected − spent)</p>
              <p
                className={`mt-1 text-[1.75rem] font-semibold tracking-tight tabular ${
                  positive ? 'text-success-700' : 'text-danger-700'
                }`}
              >
                {formatMoney(summary.netPosition)}
              </p>
              <p className="mt-1 text-xs text-ink-500">
                Money collected minus money spent between these dates. It is not profit: fees still owed are not
                counted until they are paid.
              </p>
            </CardBody>
          </Card>

          <div className="grid gap-6 lg:grid-cols-2">
            <Card>
              <CardHeader title="Collected by method" />
              <CardBody className="p-0">
                {Object.keys(summary.collectedByMethod).length === 0 ? (
                  <p className="px-5 py-4 text-sm text-ink-500">
                    Nothing collected in this range.
                  </p>
                ) : (
                  <ul className="divide-y divide-ink-200">
                    {Object.entries(summary.collectedByMethod).map(([key, value]) => (
                      <li key={key} className="flex items-center justify-between px-5 py-2.5">
                        <span className="text-sm text-ink-700">
                          {methodLabel(key)}
                        </span>
                        <span className="text-sm font-medium text-ink-900">
                          {formatMoney(value)}
                        </span>
                      </li>
                    ))}
                  </ul>
                )}
              </CardBody>
            </Card>

            <Card>
              <CardHeader title="Expenses by category" />
              <CardBody className="p-0">
                {summary.expensesByCategory.length === 0 ? (
                  <p className="px-5 py-4 text-sm text-ink-500">
                    Nothing recorded in this range.
                  </p>
                ) : (
                  <ul className="divide-y divide-ink-200">
                    {summary.expensesByCategory.map((entry) => (
                      <li
                        key={entry.category}
                        className="flex items-center justify-between px-5 py-2.5"
                      >
                        <span className="text-sm text-ink-700">{entry.category}</span>
                        <span className="text-sm font-medium text-ink-900">
                          {formatMoney(entry.amount)}
                        </span>
                      </li>
                    ))}
                  </ul>
                )}
              </CardBody>
            </Card>
          </div>
        </>
      )}

      {canManageExpenses && (
        <Card className="mt-6">
          <CardHeader title="Recent expenses" />
          <CardBody className="p-0">
            {expensesQuery.data && expensesQuery.data.content.length === 0 && (
              <EmptyState
                icon={<TrendingDown className="size-6" aria-hidden="true" />}
                title="No expenses recorded"
                description="Track what the school spends to see its net position."
              />
            )}

            {expensesQuery.data && expensesQuery.data.content.length > 0 && (
              <ul className="divide-y divide-ink-200">
                {expensesQuery.data.content.map((expense) => (
                  <li key={expense.id} className="flex items-center gap-3 px-5 py-3">
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-medium text-ink-900">
                        {expense.description}
                      </p>
                      <p className="mt-0.5 text-xs text-ink-500">
                        {expense.category} · {expense.expenseDate} ·{' '}
                        {methodLabel(expense.paymentMethod)}
                      </p>
                    </div>
                    <span className="text-sm font-medium text-ink-900">
                      {formatMoney(expense.amount)}
                    </span>
                    <Button
                      variant="dangerGhost"
                      size="sm"
                      onClick={() => {
                        void (async () => {
                          const confirmed = await confirm({
                            title: `Delete "${expense.description}"?`,
                            description: 'The expense is removed from the ledger.',
                            confirmLabel: 'Delete expense',
                            tone: 'danger',
                          })
                          if (!confirmed) return
                          try {
                            await remove.mutateAsync(expense.id)
                            toast.success('Expense deleted.')
                          } catch {
                            toast.error('Could not delete this expense.')
                          }
                        })()
                      }}
                    >
                      Delete
                    </Button>
                  </li>
                ))}
              </ul>
            )}
          </CardBody>
        </Card>
      )}
    </PageContainer>
  )
}

function StatTile({
  label,
  value,
  icon: Icon,
  tone,
}: {
  label: string
  value: string
  icon: typeof Banknote
  tone: StatTone
}) {
  return (
    <StatCard
      label={label}
      value={formatMoney(value)}
      tone={tone}
      icon={<Icon className="size-[18px]" aria-hidden="true" />}
    />
  )
}
