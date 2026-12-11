import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { receiveDocument } from '@/api/endpoints/documents'
import { fetchStudent } from '@/api/endpoints/students'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { AdmissionDocuments, type AdmissionDocumentChoices } from '../AdmissionDocuments'
import { useAuth } from '@/features/auth/AuthProvider'
import { AdmissionSteps } from './AdmissionSteps'
import { StudentReceipts } from './StudentReceipts'

/**
 * Admission step 2, Documents (owner, 2026-11-06): tick what the family handed in, original or copy, from the
 * school's list. "Skip for now" goes on; anything left can be received later on the student's Documents card.
 */
export function AdmissionDocumentsStep() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { can } = useAuth()
  const student = useQuery({ queryKey: ['students', id], queryFn: () => fetchStudent(id), enabled: Boolean(id) })
  const [documents, setDocuments] = useState<AdmissionDocumentChoices>({})
  const [saving, setSaving] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  const done = `/students/admit/${id}/done`
  const chosen = Object.keys(documents).length

  async function save() {
    setSaving(true)
    setProblem(null)
    // Received today, by whoever admits. One that fails can still be received on the student's page.
    const results = await Promise.allSettled(Object.entries(documents).map(([typeId, kind]) =>
      receiveDocument(id, typeId, { original: kind === 'original' })))
    setSaving(false)
    void queryClient.invalidateQueries({ queryKey: ['students', id, 'documents'] })
    const failed = results.filter((r) => r.status === 'rejected').length
    if (failed > 0) {
      setProblem(`${failed} could not be saved. Try again, or receive them later on the student's page.`)
      return
    }
    navigate(done)
  }

  return (
    <PageContainer width="narrow">
      <AdmissionSteps current="documents" studentId={id} />
      <PageHeader
        title="Documents"
        description={student.data ? `${student.data.fullName} · ${student.data.admissionNumber}` : 'What the family handed in.'}
      />
      <div className="space-y-6">
        {problem && <Alert tone="danger">{problem}</Alert>}
        <AdmissionDocuments value={documents} onChange={setDocuments} />
        <p className="text-sm text-ink-500">Anything not here yet can be received later, on the student&apos;s Documents card.</p>
        {/* The fee receipts with the other papers (owner, 2026-12-11). */}
        {can('invoice:read') && <StudentReceipts studentId={id} />}

        <div className="sticky bottom-[calc(4.5rem+env(safe-area-inset-bottom))] z-10 -mx-4 flex justify-end gap-3 border-t border-ink-200 bg-canvas/95 px-4 py-3 backdrop-blur sm:static sm:mx-0 sm:border-0 sm:bg-transparent sm:p-0">
          <Button type="button" variant="secondary" onClick={() => navigate(done)} disabled={saving}>
            Skip for now
          </Button>
          <Button type="button" onClick={() => void save()} isLoading={saving} disabled={chosen === 0}>
            {chosen === 0 ? 'Save and continue' : `Save ${chosen} and continue`}
          </Button>
        </div>
      </div>
    </PageContainer>
  )
}
