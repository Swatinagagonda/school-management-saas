import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { addSchool, type NewPrincipal } from '@/api/endpoints/platform'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Input } from '@/components/ui/Input'
import { Modal } from '@/components/ui/Modal'
import { useToast } from '@/components/ui/ToastProvider'
import { PrincipalFields } from './PrincipalFields'
import { EMPTY_PRINCIPAL, principalProblem } from './principalForm'

/**
 * "Add school" (owner, 2026-12-07, "a"): the provider adds a school with its principal's sign-in. The principal then
 * signs in, sets their own password, fills in the school's information and adds admins and staff.
 */
export function AddSchoolDialog({ onClose }: { onClose: () => void }) {
  const toast = useToast()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [name, setName] = useState('')
  const [principal, setPrincipal] = useState<NewPrincipal>(EMPTY_PRINCIPAL)
  const [problem, setProblem] = useState<string | null>(null)
  const add = useMutation({
    mutationFn: () => addSchool(name.trim(), { ...principal, email: principal.email.trim() }),
    onSuccess: (added) => {
      void queryClient.invalidateQueries({ queryKey: ['platform'] })
      toast.success(`${added.schoolName} added. Give ${added.principal.email} the password you chose.`)
      navigate(`/platform/schools/${added.schoolId}`)
    },
    onError: (err) => setProblem(err instanceof ApiError ? err.message : 'Could not add the school.'),
  })

  function save() {
    const missing = !name.trim() ? 'Enter the school name.' : principalProblem(principal)
    if (missing) {
      setProblem(missing)
      return
    }
    setProblem(null)
    add.mutate()
  }

  return (
    <Modal open onClose={onClose} size="md" title="Add school"
      description="The school and its principal's sign-in. The principal then fills in the school's information and adds admins and staff."
      footer={
        <div className="flex justify-end gap-3">
          <Button variant="secondary" onClick={onClose} disabled={add.isPending}>Cancel</Button>
          <Button onClick={save} isLoading={add.isPending}>Add school</Button>
        </div>
      }>
      <div className="space-y-4">
        {problem && <Alert tone="danger">{problem}</Alert>}
        <Input label="School name" required value={name} onChange={(e) => setName(e.target.value)} />
        <PrincipalFields value={principal} onChange={setPrincipal} />
      </div>
    </Modal>
  )
}
