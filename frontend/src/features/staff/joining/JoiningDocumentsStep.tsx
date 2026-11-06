import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { receiveStaffDocument } from '@/api/endpoints/documents'
import { fetchStaffMember } from '@/api/endpoints/staff'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { useAuth } from '@/features/auth/AuthProvider'
import { AdmissionDocuments, type AdmissionDocumentChoices } from '@/features/students/AdmissionDocuments'
import { JoiningSteps } from './JoiningSteps'
import { nextJoiningStep } from './joiningPath'

/**
 * Adding a staff member, step 2: Documents (owner, 2026-11-07). Tick what the person handed in, original or
 * copy, from the school's Staff list. "Skip for now" goes on; the rest can be received later on the staff
 * page. Only the record: no numbers, never an Aadhaar number, no scans.
 */
export function JoiningDocumentsStep() {
  const { id = '' } = useParams()
  const { can } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const member = useQuery({ queryKey: ['staff', id], queryFn: () => fetchStaffMember(id), enabled: Boolean(id) })
  const [documents, setDocuments] = useState<AdmissionDocumentChoices>({})
  const [saving, setSaving] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  const teaching = member.data?.staffType === 'TEACHING'
  const next = nextJoiningStep(2, id, { canDocuments: true, teaching, canAssign: can('academics:manage') })
  const chosen = Object.keys(documents).length

  async function save() {
    setSaving(true)
    setProblem(null)
    const results = await Promise.allSettled(Object.entries(documents).map(([typeId, kind]) =>
      receiveStaffDocument(id, typeId, { original: kind === 'original' })))
    setSaving(false)
    void queryClient.invalidateQueries({ queryKey: ['staff', id, 'documents'] })
    const failed = results.filter((r) => r.status === 'rejected').length
    if (failed > 0) {
      setProblem(`${failed} could not be saved. Try again, or receive them later on the staff page.`)
      return
    }
    navigate(next)
  }

  return (
    <PageContainer width="narrow">
      <JoiningSteps current={2} staffId={id} teaching={teaching} />
      <PageHeader
        title="Documents"
        description={member.data ? `${member.data.fullName} · ${member.data.employeeNumber}` : 'What the staff member handed in.'}
      />
      <div className="space-y-6">
        {problem && <Alert tone="danger">{problem}</Alert>}
        <AdmissionDocuments value={documents} onChange={setDocuments} audience="STAFF" />
        <p className="text-sm text-ink-500">
          Only that a document was handed in is kept: never its number, no Aadhaar numbers, no scans. Anything not
          here yet can be received later on the staff page.
        </p>
        <div className="sticky bottom-[calc(4.5rem+env(safe-area-inset-bottom))] z-10 -mx-4 flex justify-end gap-3 border-t border-ink-200 bg-canvas/95 px-4 py-3 backdrop-blur sm:static sm:mx-0 sm:border-0 sm:bg-transparent sm:p-0">
          <Button type="button" variant="secondary" onClick={() => navigate(next)} disabled={saving || !member.data}>
            Skip for now
          </Button>
          <Button type="button" onClick={() => void save()} isLoading={saving} disabled={chosen === 0 || !member.data}>
            {chosen === 0 ? 'Save and continue' : `Save ${chosen} and continue`}
          </Button>
        </div>
      </div>
    </PageContainer>
  )
}
