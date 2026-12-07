import { useMutation, useQuery } from '@tanstack/react-query'
import { CheckCircle2, Download, FileDown, IdCard, Receipt, UserPlus, UserRound } from 'lucide-react'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { fetchStudentDocuments } from '@/api/endpoints/documents'
import { downloadAdmissionFormPdf, downloadAdmissionReceipt, downloadDocumentsProof, downloadStudentIdCard } from '@/api/endpoints/studentPdfs'
import { fetchStudent } from '@/api/endpoints/students'
import { PageContainer } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { Skeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { DocumentsProofButton } from '../DocumentsProofButton'
import { IdCardPreviewDialog } from '../IdCards'
import { errorText } from '../useStudentPdfs'
import { AdmissionSteps } from './AdmissionSteps'

/**
 * Admission's last step, Done (owner, 2026-11-06): the student is admitted, and the papers for the family are one
 * tap each. The admission form as a PDF, the ID card (the existing preview, with Download PDF and Print),
 * the document receipt once at least one document was received, then the student's page or the next
 * admission. Since 2026-12-07 also the admission receipt (with the fees paid at admission, for whoever may see
 * fees) and "Download all papers": the admission receipt, the document receipt and the ID card in one tap.
 */
export function AdmissionDonePage() {
  const { id = '' } = useParams()
  const toast = useToast()
  const [card, setCard] = useState(false)
  const student = useQuery({ queryKey: ['students', id], queryFn: () => fetchStudent(id), enabled: Boolean(id) })
  const form = useMutation({
    mutationFn: () => downloadAdmissionFormPdf(id),
    onSuccess: () => toast.success('The admission form is in your downloads.'),
    onError: (err) => toast.error(errorText(err, 'Could not make the admission form.')),
  })
  const documents = useQuery({ queryKey: ['students', id, 'documents'], queryFn: () => fetchStudentDocuments(id), enabled: Boolean(id) })
  const receipt = useMutation({
    mutationFn: () => downloadAdmissionReceipt(id),
    onSuccess: () => toast.success('The admission receipt is in your downloads.'),
    onError: (err) => toast.error(errorText(err, 'Could not make the admission receipt.')),
  })
  const s = student.data
  const anyDocument = documents.data?.some((d) => d.status !== 'NOT_RECEIVED') ?? false
  const all = useMutation({
    // One after another, so the browser saves each file; a paper that fails is named, the rest still saved.
    mutationFn: async () => {
      const papers: [string, () => Promise<void>][] = [['admission receipt', () => downloadAdmissionReceipt(id)]]
      if (anyDocument) papers.push(['document receipt', () => downloadDocumentsProof(id)])
      if (s?.status === 'ACTIVE') papers.push(['ID card', () => downloadStudentIdCard(id)])
      const failed: string[] = []
      for (const [name, save] of papers) {
        try {
          await save()
        } catch {
          failed.push(name)
        }
      }
      return { saved: papers.length - failed.length, failed }
    },
    onSuccess: ({ saved, failed }) => {
      if (failed.length > 0) toast.error(`Could not make the ${failed.join(' and ')}. The others are in your downloads.`)
      else toast.success(`${saved} papers are in your downloads.`)
    },
  })

  return (
    <PageContainer width="narrow">
      <AdmissionSteps current="done" studentId={id} />
      <Card>
        <CardBody className="space-y-5">
          <div className="flex items-start gap-3">
            <CheckCircle2 className="mt-0.5 size-7 shrink-0 text-success-600" aria-hidden="true" />
            <div className="min-w-0">
              {s ? (
                <>
                  <h1 className="text-xl font-semibold text-ink-950">{s.fullName} is admitted</h1>
                  <p className="text-sm text-ink-600">Admission number {s.admissionNumber}</p>
                </>
              ) : (
                <Skeleton className="h-12 w-64" />
              )}
            </div>
          </div>

          <Button size="lg" className="w-full" onClick={() => all.mutate()} isLoading={all.isPending} disabled={!s}
            leftIcon={<Download className="size-5" aria-hidden="true" />}>
            Download all papers
          </Button>

          {/* One tap each, full width on a phone. */}
          <div className="grid gap-2.5 sm:grid-cols-2">
            <Button size="lg" variant="secondary" onClick={() => receipt.mutate()} isLoading={receipt.isPending}
              leftIcon={<Receipt className="size-5" aria-hidden="true" />}>
              Download admission receipt
            </Button>
            <Button size="lg" variant="secondary" onClick={() => form.mutate()} isLoading={form.isPending} leftIcon={<FileDown className="size-5" aria-hidden="true" />}>
              Download admission form
            </Button>
            {s?.status === 'ACTIVE' && (
              <Button size="lg" variant="secondary" onClick={() => setCard(true)} leftIcon={<IdCard className="size-5" aria-hidden="true" />}>
                Download ID card
              </Button>
            )}
            {s && <DocumentsProofButton studentId={id} name={s.fullName} size="lg" label="Download document receipt" />}
          </div>

          <div className="flex flex-col gap-2 border-t border-ink-100 pt-4 sm:flex-row sm:justify-between">
            <Link
              to={`/students/${id}`}
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-lg px-3 text-sm font-medium text-brand-700 hover:bg-brand-50"
            >
              <UserRound className="size-4" aria-hidden="true" />
              Open student&apos;s page
            </Link>
            <Link
              to="/students/new"
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-lg bg-brand-600 px-4 text-sm font-medium text-white hover:bg-brand-700"
            >
              <UserPlus className="size-4" aria-hidden="true" />
              Admit another student
            </Link>
          </div>
        </CardBody>
      </Card>
      {card && s && <IdCardPreviewDialog target={{ kind: 'student', id, name: s.fullName }} onClose={() => setCard(false)} />}
    </PageContainer>
  )
}
