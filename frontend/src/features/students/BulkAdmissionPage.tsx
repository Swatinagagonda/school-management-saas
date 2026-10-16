import { useMutation, useQuery } from '@tanstack/react-query'
import { Download, FileSpreadsheet } from 'lucide-react'
import { useId, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { fetchSections } from '@/api/endpoints/academics'
import { downloadBulkSample, importBulkAdmission, previewBulkAdmission } from '@/api/endpoints/bulkAdmission'
import type { BulkParent, BulkPreview, BulkProblem, BulkResult, BulkRow } from '@/api/types'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { localToday } from '@/lib/dates'

/** "New parent" in the per-parent choice. */
const NEW_PARENT = ''

function messageOf(error: unknown, fallback: string): string {
  return error instanceof ApiError ? error.message : fallback
}

function said(problem: BulkProblem): string {
  return problem.column ? `${problem.column}: ${problem.message}` : problem.message
}

/**
 * Students, Admit from Excel (STEP 2B-b): a whole section from one file.
 *
 * Upload shows a preview -- every row with its problems, and parents already
 * on file -- and saves nothing. Import admits every row or none, and only
 * the file previewed; the server checks it all again.
 */
export function BulkAdmissionPage() {
  const id = useId()
  const today = localToday()
  const sections = useQuery({ queryKey: ['sections'], queryFn: fetchSections })
  const [sectionId, setSectionId] = useState('')
  const [admissionDate, setAdmissionDate] = useState(today)
  const [file, setFile] = useState<File | null>(null)
  const [fileKey, setFileKey] = useState(0)
  /** Parent in the file (key) to the guardian on file chosen as the same person, or NEW_PARENT. */
  const [choices, setChoices] = useState<Record<string, string>>({})
  const [onlyProblems, setOnlyProblems] = useState(true)

  const sample = useMutation({ mutationFn: downloadBulkSample })
  const preview = useMutation({
    mutationFn: () => previewBulkAdmission(file!, sectionId, admissionDate),
    onSuccess: (result) => {
      // Same name and phone: ticked as the same person to begin with.
      setChoices(Object.fromEntries(result.parents.map((p) => [p.key, p.matches.find((m) => m.sameName)?.guardianId ?? NEW_PARENT])))
      setOnlyProblems(result.errorCount > 0)
    },
  })
  const admit = useMutation({
    mutationFn: (checked: BulkPreview) =>
      importBulkAdmission(file!, sectionId, admissionDate, checked.fileHash,
        Object.fromEntries(Object.entries(choices).filter(([, guardianId]) => guardianId !== NEW_PARENT))),
  })

  /** Any change to what is being checked makes the preview stale. */
  function changed() {
    preview.reset()
    admit.reset()
  }

  function startAgain() {
    setFile(null)
    setFileKey((k) => k + 1)
    changed()
  }

  if (admit.data) {
    return (
      <PageContainer width="wide">
        <PageHeader title="Admit from Excel" />
        <Admitted result={admit.data} onAnother={startAgain} />
      </PageContainer>
    )
  }

  const checked = preview.data
  return (
    <PageContainer width="wide">
      <PageHeader
        title="Admit from Excel"
        description="A whole section at once: fill in the sample file, upload it to check it, then admit."
        action={
          <Button variant="secondary" onClick={() => sample.mutate()} isLoading={sample.isPending}
            leftIcon={<Download className="size-4" aria-hidden="true" />}>
            Download sample file
          </Button>
        }
      />
      <div className="space-y-6">
        {sample.isError && <Alert tone="danger">{messageOf(sample.error, 'The sample file could not be downloaded.')}</Alert>}

        <Card>
          <CardHeader title="The section and the file" description="One file is one section. Nothing is saved until you press Admit." />
          <CardBody>
            <form
              className="grid gap-4 md:grid-cols-[2fr_1fr_2fr_auto] md:items-end"
              onSubmit={(e) => {
                e.preventDefault()
                admit.reset()
                preview.mutate()
              }}
            >
              <div>
                <label htmlFor={`${id}-section`} className="mb-1.5 block text-sm font-medium text-ink-700">Class and section</label>
                <select id={`${id}-section`} className={fieldStyles} value={sectionId} required
                  onChange={(e) => { setSectionId(e.target.value); changed() }}>
                  <option value="">Choose…</option>
                  {(sections.data ?? []).map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.displayName}{s.capacity != null ? ` (${s.occupied} of ${s.capacity})` : ''}
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label htmlFor={`${id}-date`} className="mb-1.5 block text-sm font-medium text-ink-700">Admission date</label>
                <input id={`${id}-date`} type="date" className={fieldStyles} value={admissionDate} max={today} required
                  onChange={(e) => { setAdmissionDate(e.target.value); changed() }} />
              </div>
              <div>
                <label htmlFor={`${id}-file`} className="mb-1.5 block text-sm font-medium text-ink-700">Excel file (.xlsx)</label>
                <input key={fileKey} id={`${id}-file`} type="file"
                  accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                  className="block w-full text-sm text-ink-700 file:mr-3 file:rounded-lg file:border-0 file:bg-ink-100 file:px-3 file:py-2 file:text-sm file:font-medium file:text-ink-800 hover:file:bg-ink-200"
                  onChange={(e) => { setFile(e.target.files?.[0] ?? null); changed() }} />
              </div>
              <Button type="submit" isLoading={preview.isPending} disabled={!file || !sectionId}
                leftIcon={<FileSpreadsheet className="size-4" aria-hidden="true" />}>
                Check the file
              </Button>
            </form>
            <p className="mt-3 text-xs text-ink-500">Up to 500 students and 2 MB. Admission numbers come from the school's own sequence.</p>
          </CardBody>
        </Card>

        {preview.isError && <Alert tone="danger" title="The file could not be checked">{messageOf(preview.error, 'Please try again.')}</Alert>}

        {checked && (
          <>
            <Summary preview={checked} />
            {checked.parents.some((p) => p.matches.length > 0) && (
              <ParentsOnFile parents={checked.parents.filter((p) => p.matches.length > 0)} choices={choices}
                onChoose={(key, guardianId) => setChoices((c) => ({ ...c, [key]: guardianId }))} />
            )}
            <RowsCard preview={checked} onlyProblems={onlyProblems} onOnlyProblems={setOnlyProblems} />
            {admit.isError && <Alert tone="danger" title="Nothing was admitted">{messageOf(admit.error, 'Please try again.')}</Alert>}
            <div className="flex flex-wrap items-center justify-end gap-3">
              {!checked.canImport && <p className="text-sm text-ink-600">Fix the file and check it again to admit.</p>}
              <Button onClick={() => admit.mutate(checked)} disabled={!checked.canImport} isLoading={admit.isPending}>
                Admit {checked.studentCount} student{checked.studentCount === 1 ? '' : 's'}
              </Button>
            </div>
          </>
        )}
      </div>
    </PageContainer>
  )
}

function Summary({ preview }: { preview: BulkPreview }) {
  return (
    <div className="space-y-3">
      {preview.canImport ? (
        <Alert tone="success" title={`${preview.studentCount} student${preview.studentCount === 1 ? '' : 's'} ready to admit into ${preview.sectionName}`}>
          {preview.warningCount > 0
            ? `${preview.warningCount} thing${preview.warningCount === 1 ? '' : 's'} to look at below; they do not stop the admission.`
            : 'No problems found.'}
        </Alert>
      ) : (
        <Alert tone="danger" title="The file has problems. Nothing has been saved.">
          {preview.errorCount > 0 && `${preview.errorCount} problem${preview.errorCount === 1 ? '' : 's'} in the rows below. `}
          Fix them in the file, then check it again.
          {preview.fileProblems.length > 0 && (
            <ul className="mt-2 list-disc space-y-1 pl-5">
              {preview.fileProblems.map((p) => <li key={p}>{p}</li>)}
            </ul>
          )}
        </Alert>
      )}
      {preview.ignoredColumns.length > 0 && (
        <Alert tone="info">These columns are not in the sample file and were ignored: {preview.ignoredColumns.join(', ')}.</Alert>
      )}
    </div>
  )
}

function ParentsOnFile({ parents, choices, onChoose }: {
  parents: BulkParent[]
  choices: Record<string, string>
  onChoose: (key: string, guardianId: string) => void
}) {
  return (
    <Card>
      <CardHeader title="Parents already on file"
        description="These phone numbers belong to parents the school already has. Choose whether each is the same person." />
      <CardBody className="space-y-5">
        {parents.map((parent) => (
          <fieldset key={parent.key}>
            <legend className="text-sm font-medium text-ink-900">
              {parent.name}, {parent.phone} <span className="font-normal text-ink-500">(row{parent.rows.length === 1 ? '' : 's'} {parent.rows.join(', ')})</span>
            </legend>
            <div className="mt-2 space-y-2">
              {parent.matches.map((match) => (
                <label key={match.guardianId} className="flex items-start gap-2 text-sm text-ink-800">
                  <input type="radio" name={`parent-${parent.key}`} className="mt-0.5"
                    checked={choices[parent.key] === match.guardianId}
                    onChange={() => onChoose(parent.key, match.guardianId)} />
                  <span>
                    The same person as <strong>{match.name}</strong>, {match.phone}
                    {match.children.length > 0 && <>, parent of {match.children.join(', ')}</>}
                  </span>
                </label>
              ))}
              <label className="flex items-start gap-2 text-sm text-ink-800">
                <input type="radio" name={`parent-${parent.key}`} className="mt-0.5"
                  checked={(choices[parent.key] ?? NEW_PARENT) === NEW_PARENT}
                  onChange={() => onChoose(parent.key, NEW_PARENT)} />
                <span>Someone else: add {parent.name} as a new parent</span>
              </label>
            </div>
          </fieldset>
        ))}
      </CardBody>
    </Card>
  )
}

function RowsCard({ preview, onlyProblems, onOnlyProblems }: {
  preview: BulkPreview
  onlyProblems: boolean
  onOnlyProblems: (only: boolean) => void
}) {
  const withProblems = preview.rows.filter((r) => r.errors.length > 0 || r.warnings.length > 0)
  const rows = onlyProblems ? withProblems : preview.rows
  return (
    <Card>
      <CardHeader
        title={`Rows in the file (${preview.rows.length})`}
        action={
          <label className="flex items-center gap-2 text-sm text-ink-700">
            <input type="checkbox" checked={onlyProblems} onChange={(e) => onOnlyProblems(e.target.checked)} />
            Only rows with problems ({withProblems.length})
          </label>
        }
      />
      <div className="overflow-x-auto">
        <table className="w-full text-left text-sm">
          <thead className="border-b border-ink-100 text-xs font-medium uppercase tracking-wide text-ink-500">
            <tr>
              <th scope="col" className="px-4 py-2">Row</th>
              <th scope="col" className="px-4 py-2">Student</th>
              <th scope="col" className="px-4 py-2">Gender</th>
              <th scope="col" className="px-4 py-2">Date of birth</th>
              <th scope="col" className="px-4 py-2">Roll no.</th>
              <th scope="col" className="px-4 py-2">Parents</th>
              <th scope="col" className="px-4 py-2">Problems</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-ink-100">
            {rows.map((row) => <PreviewRow key={row.row} row={row} />)}
            {rows.length === 0 && (
              <tr><td colSpan={7} className="px-4 py-6 text-center text-ink-500">No rows with problems.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </Card>
  )
}

function PreviewRow({ row }: { row: BulkRow }) {
  return (
    <tr className={row.errors.length > 0 ? 'bg-danger-50/40' : undefined}>
      <td className="px-4 py-2 font-mono text-xs text-ink-600">{row.row}</td>
      <td className="px-4 py-2 font-medium text-ink-900">{row.studentName ?? '—'}</td>
      <td className="px-4 py-2 text-ink-700">{row.gender ?? '—'}</td>
      <td className="px-4 py-2 text-ink-700">{row.dateOfBirth ?? '—'}</td>
      <td className="px-4 py-2 text-ink-700">{row.rollNumber ?? '—'}</td>
      <td className="px-4 py-2 text-ink-700">{[row.parent1, row.parent2].filter(Boolean).join(', ') || '—'}</td>
      <td className="px-4 py-2">
        {row.errors.length === 0 && row.warnings.length === 0 ? (
          <Badge tone="success">OK</Badge>
        ) : (
          <ul className="space-y-1">
            {row.errors.map((p) => <li key={said(p)} className="text-danger-700">{said(p)}</li>)}
            {row.warnings.map((p) => <li key={said(p)} className="text-warning-700">{said(p)}</li>)}
          </ul>
        )}
      </td>
    </tr>
  )
}

function Admitted({ result, onAnother }: { result: BulkResult; onAnother: () => void }) {
  return (
    <Card>
      <CardHeader title={`Admitted ${result.admitted} student${result.admitted === 1 ? '' : 's'} into ${result.sectionName}`}
        action={<Badge tone="success">Done</Badge>} />
      <CardBody className="space-y-4">
        <table className="w-full text-left text-sm">
          <thead className="border-b border-ink-100 text-xs font-medium uppercase tracking-wide text-ink-500">
            <tr>
              <th scope="col" className="py-2 pr-4">Row</th>
              <th scope="col" className="py-2 pr-4">Student</th>
              <th scope="col" className="py-2">Admission no.</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-ink-100">
            {result.students.map((s) => (
              <tr key={s.studentId}>
                <td className="py-2 pr-4 font-mono text-xs text-ink-600">{s.row}</td>
                <td className="py-2 pr-4"><Link to={`/students/${s.studentId}`} className="font-medium text-brand-700 hover:underline">{s.name}</Link></td>
                <td className="py-2 font-mono text-xs text-ink-700">{s.admissionNumber}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <div className="flex flex-wrap gap-3">
          <Link to="/students" className="text-sm font-medium text-brand-700 hover:underline">Go to Students</Link>
          <button type="button" onClick={onAnother} className="text-sm font-medium text-brand-700 hover:underline">Admit another file</button>
        </div>
      </CardBody>
    </Card>
  )
}

