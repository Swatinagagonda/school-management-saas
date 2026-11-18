import { useMutation, useQuery } from '@tanstack/react-query'
import { Download, FileBarChart, FileDown, FileSpreadsheet, Play, Printer } from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { ApiError } from '@/api/client'
import {
  downloadReport,
  fetchReportCatalogue,
  runReport,
} from '@/api/endpoints/reports'
import type { ReportDefinition, ReportTable } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState, ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { useAuth } from '@/features/auth/AuthProvider'
import { downloadReportPdf } from '@/api/endpoints/print'
import { downloadReportExcel, saveBlob } from '@/api/endpoints/reports'
import { withLetterhead } from '@/lib/printLetterhead'
import { printTable } from '@/lib/tableExport'
import { readLastReport, rememberReport } from './lastReport'
import { ReportParameterForm } from './ReportParameterForm'
import { reportExport } from './reportExport'
import { ReportResultTable } from './ReportResultTable'

/**
 * The report hub (DSH-7).
 *
 * One screen for every report. The catalogue drives the list, the form and the
 * table, so nothing here knows what a defaulters report is -- which is what
 * lets the backend add one without touching this file.
 *
 * The catalogue is already filtered by permission on the server, so a user is
 * only ever offered reports they can actually run.
 */
export function ReportsPage() {
  const { user } = useAuth()
  const toast = useToast()
  // The report chosen last and its filters, filled in again (owner, 2026-11-06).
  const [remembered] = useState(() => readLastReport(user?.id))
  // A page can send a report straight here, filled in: /reports?report=staff-attendance-daily&from=…&to=…
  const [params, setParams] = useSearchParams()
  const [asked] = useState(() => {
    const report = params.get('report')
    if (!report) return null
    const given: Record<string, string> = {}
    params.forEach((value, name) => {
      if (name !== 'report') given[name] = value
    })
    return { report, values: given }
  })
  const [selectedId, setSelectedId] = useState<string>(asked?.report ?? remembered.reportId)
  const [values, setValues] = useState<Record<string, string>>(asked?.values ?? remembered.values[remembered.reportId] ?? {})
  const [result, setResult] = useState<ReportTable | null>(null)
  const printedBy = user ? `${user.firstName} ${user.lastName}` : null

  const catalogueQuery = useQuery({
    queryKey: ['reports', 'catalogue'],
    queryFn: fetchReportCatalogue,
  })

  const catalogue = useMemo(() => catalogueQuery.data ?? [], [catalogueQuery.data])
  const selected = catalogue.find((report) => report.id === selectedId) ?? null

  /**
   * Running and exporting are separate mutations.
   *
   * They fail for different reasons and the screen has to say so differently:
   * a rejected parameter belongs next to the form, while a download that died
   * halfway has already left a partial file in the user's downloads.
   */
  const runMutation = useMutation({
    mutationFn: () => runReport(selectedId, values),
    onSuccess: setResult,
  })

  const exportMutation = useMutation({
    mutationFn: () => downloadReport(selectedId, values),
    // Said out loud, like the Excel button (2026-11-18): it used to fail with no word at all.
    onError: () => toast.error('The CSV file could not be made. Try again.'),
  })

  // Sent here with a report chosen: run it once the list is in, so Print, PDF and Excel are one click away.
  const ranAsked = useRef(false)
  useEffect(() => {
    if (!asked || ranAsked.current || !catalogueQuery.data?.some((r) => r.id === asked.report)) return
    ranAsked.current = true
    rememberReport(user?.id, asked.report, asked.values)
    setParams({}, { replace: true })
    runMutation.mutate()
  }, [asked, catalogueQuery.data, runMutation, setParams, user?.id])

  // Excel with every row, made on the server (owner, 2026-11-06), so nothing needs the CSV any more.
  const excelMutation = useMutation({
    mutationFn: () => downloadReportExcel(selectedId, values),
    onError: () => toast.error('The Excel file could not be made. Try again.'),
  })
  // CSV only for accounts data an accountant imports elsewhere: the financial reports and salary.
  const csvKept = selected != null && (selected.category === 'FINANCIAL' || selected.id === 'salary')

  // A real PDF, made on the server with the school's letterhead (owner, 2026-11-06).
  const pdfMutation = useMutation({
    mutationFn: () => downloadReportPdf(selectedId, values),
    onSuccess: ({ blob, fileName }) => saveBlob(blob, fileName),
    onError: () => toast.error('The PDF could not be made. Try again.'),
  })

  function selectReport(report: ReportDefinition) {
    setSelectedId(report.id)
    // Parameters and results belong to the report that produced them. Keeping
    // either across a switch would show one report's rows under another's
    // heading. The filters this person last used for this report come back.
    const last = readLastReport(user?.id).values[report.id] ?? {}
    setValues(last)
    rememberReport(user?.id, report.id, last)
    setResult(null)
    runMutation.reset()
    exportMutation.reset()
  }

  function setValue(name: string, value: string) {
    setValues((current) => {
      const next = { ...current, [name]: value }
      rememberReport(user?.id, selectedId, next)
      return next
    })
    // The table on screen was produced by the old parameters; leaving it up
    // while the form says something else invites reading a stale figure as
    // the new one.
    setResult(null)
  }

  const academic = catalogue.filter((report) => report.category === 'ACADEMIC')
  const financial = catalogue.filter((report) => report.category === 'FINANCIAL')
  const staff = catalogue.filter((report) => report.category === 'STAFF')

  return (
    <PageContainer width="wide">
      <PageHeader
        title="Reports"
        description="Choose a report, run it, then print it or save it as PDF or Excel. Your last choices are kept."
      />

      {catalogueQuery.isPending && (
        <Card>
          <CardBody>
            <TableSkeleton rows={4} columns={3} />
          </CardBody>
        </Card>
      )}

      {catalogueQuery.isError && (
        <Card>
          <CardBody>
            <ErrorState
              message="The report catalogue could not be loaded."
              onRetry={() => void catalogueQuery.refetch()}
            />
          </CardBody>
        </Card>
      )}

      {catalogueQuery.isSuccess && catalogue.length === 0 && (
        <Card>
          <CardBody>
            <EmptyState
              title="No reports available"
              description="Your role does not include permission to run reports."
              icon={<FileBarChart className="size-6" aria-hidden="true" />}
            />
          </CardBody>
        </Card>
      )}

      {catalogue.length > 0 && (
        <div className="grid gap-6 lg:grid-cols-[18rem_1fr]">
          <nav aria-label="Available reports" className="space-y-6">
            {[
              { heading: 'Academic', reports: academic },
              { heading: 'Financial', reports: financial },
              { heading: 'Staff', reports: staff },
            ]
              .filter((group) => group.reports.length > 0)
              .map((group) => (
                <div key={group.heading}>
                  <h2 className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-600">
                    {group.heading}
                  </h2>
                  <ul className="space-y-1.5">
                    {group.reports.map((report) => {
                      const isSelected = report.id === selectedId
                      return (
                        <li key={report.id}>
                          <button
                            type="button"
                            onClick={() => selectReport(report)}
                            aria-current={isSelected ? 'true' : undefined}
                            className={`w-full rounded-lg border px-3 py-2.5 text-left transition ${
                              isSelected
                                ? 'border-brand-500 bg-brand-50'
                                : 'border-ink-200 bg-white hover:border-ink-300'
                            }`}
                          >
                            <span className="block text-sm font-medium text-ink-900">
                              {report.name}
                            </span>
                            <span className="mt-0.5 block text-xs text-ink-500">
                              {report.description}
                            </span>
                          </button>
                        </li>
                      )
                    })}
                  </ul>
                </div>
              ))}
          </nav>

          <div className="min-w-0">
            {!selected && (
              <Card>
                <CardBody>
                  <EmptyState
                    title="Choose a report"
                    description="Pick one from the list to set its parameters."
                    icon={<FileBarChart className="size-6" aria-hidden="true" />}
                  />
                </CardBody>
              </Card>
            )}

            {selected && (
              <>
                <Card className="mb-6">
                  <CardBody>
                    <form
                      onSubmit={(event) => {
                        event.preventDefault()
                        runMutation.mutate()
                      }}
                    >
                      <ReportParameterForm
                        parameters={selected.parameters}
                        values={values}
                        onChange={setValue}
                      />

                      <div className="mt-5 flex flex-wrap gap-3">
                        <Button
                          type="submit"
                          isLoading={runMutation.isPending}
                          leftIcon={<Play className="size-4" aria-hidden="true" />}
                        >
                          Run report
                        </Button>
                        {/* Kept only for accounts data (owner, 2026-11-06): for an accountant's software. */}
                        {csvKept && (
                        <Button
                          type="button"
                          variant="tertiary"
                          isLoading={exportMutation.isPending}
                          onClick={(event) => {
                            // The same check as Run report: the dates it needs first, said on the field
                            // itself (2026-11-18). Before, it spun with nothing filled in and no file came.
                            const form = event.currentTarget.form
                            if (form && !form.reportValidity()) return
                            exportMutation.mutate()
                          }}
                          leftIcon={<Download className="size-4" aria-hidden="true" />}
                        >
                          CSV (for accounting software)
                        </Button>
                        )}
                      </div>

                      {/* role="alert" so a rejected parameter is announced,
                          not just recoloured. */}
                      {runMutation.isError && (
                        <p
                          role="alert"
                          className="mt-4 rounded-lg border border-danger-100 bg-danger-50 px-4 py-3 text-sm text-danger-700"
                        >
                          {messageFor(runMutation.error)}
                        </p>
                      )}

                      {exportMutation.isError && (
                        <p
                          role="alert"
                          className="mt-4 rounded-lg border border-danger-100 bg-danger-50 px-4 py-3 text-sm text-danger-700"
                        >
                          {messageFor(exportMutation.error)}
                        </p>
                      )}
                    </form>
                  </CardBody>
                </Card>

                {runMutation.isPending && (
                  <Card>
                    <CardBody>
                      <TableSkeleton rows={6} columns={5} />
                    </CardBody>
                  </Card>
                )}

                {result && !runMutation.isPending && (
                  <Card>
                    <CardBody>
                      {result.rows.length > 0 && (
                        <div className="mb-4 flex flex-wrap justify-end gap-2" role="group" aria-label="Print or save">
                          <Button
                            type="button"
                            variant="secondary"
                            size="sm"
                            leftIcon={<Printer className="size-4" aria-hidden="true" />}
                            onClick={() => {
                              void withLetterhead(reportExport(result, user?.schoolName), printedBy).then(printTable)
                            }}
                          >
                            Print
                          </Button>
                          <Button
                            type="button"
                            variant="secondary"
                            size="sm"
                            isLoading={pdfMutation.isPending}
                            leftIcon={<FileDown className="size-4" aria-hidden="true" />}
                            onClick={() => pdfMutation.mutate()}
                          >
                            PDF
                          </Button>
                          <Button
                            type="button"
                            variant="secondary"
                            size="sm"
                            isLoading={excelMutation.isPending}
                            leftIcon={<FileSpreadsheet className="size-4" aria-hidden="true" />}
                            onClick={() => excelMutation.mutate()}
                          >
                            Excel
                          </Button>
                        </div>
                      )}
                      <ReportResultTable table={result} />
                    </CardBody>
                  </Card>
                )}
              </>
            )}
          </div>
        </div>
      )}
    </PageContainer>
  )
}

/**
 * The server's message where there is one.
 *
 * A report refused for a named parameter is far more useful than "something
 * went wrong", and the API already phrases these for a reader.
 */
function messageFor(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  return 'The report could not be run. Please try again.'
}
