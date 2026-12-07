import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { addPrincipal, fetchPrincipals, resetPrincipalPassword, setPrincipalSignIn, type NewPrincipal } from '@/api/endpoints/platform'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { useToast } from '@/components/ui/ToastProvider'
import { PrincipalFields } from './PrincipalFields'
import { EMPTY_PRINCIPAL, principalProblem } from './principalForm'

/**
 * A school's principal, from the provider's side (owner, 2026-12-07): add one when the school has none, give a new
 * password (changed at their next sign-in), or switch their sign-in off and on.
 */
export function PrincipalBox({ schoolId }: { schoolId: string }) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const key = ['platform', 'school', schoolId, 'principals']
  const list = useQuery({ queryKey: key, queryFn: () => fetchPrincipals(schoolId) })
  const refresh = () => void queryClient.invalidateQueries({ queryKey: key })
  const [adding, setAdding] = useState(false)
  const [draft, setDraft] = useState<NewPrincipal>(EMPTY_PRINCIPAL)
  const [resetting, setResetting] = useState<string | null>(null)
  const [password, setPassword] = useState('')
  const [problem, setProblem] = useState<string | null>(null)
  const fail = (fallback: string) => (err: unknown) => setProblem(err instanceof ApiError ? err.message : fallback)

  const add = useMutation({
    mutationFn: () => addPrincipal(schoolId, { ...draft, email: draft.email.trim() }),
    onSuccess: () => { setAdding(false); setDraft(EMPTY_PRINCIPAL); setProblem(null); refresh(); toast.success('Principal added.') },
    onError: fail('Could not add the principal.'),
  })
  const reset = useMutation({
    mutationFn: (id: string) => resetPrincipalPassword(schoolId, id, password),
    onSuccess: () => { setResetting(null); setPassword(''); setProblem(null); refresh(); toast.success('New password set. They change it at their next sign-in.') },
    onError: fail('Could not set the password.'),
  })
  const signIn = useMutation({
    mutationFn: ({ id, on }: { id: string; on: boolean }) => setPrincipalSignIn(schoolId, id, on),
    onSuccess: refresh,
    onError: fail('Could not change their sign-in.'),
  })

  const principals = list.data ?? []
  return (
    <Card>
      <CardHeader title="Principal"
        description="The school's first sign-in. The principal fills in the school's information and gives admins and staff access." />
      <CardBody className="space-y-4">
        {problem && <Alert tone="danger">{problem}</Alert>}
        {list.isSuccess && principals.length === 0 && !adding && (
          <p className="text-sm text-ink-600">This school has no principal yet.</p>
        )}
        {principals.length > 0 && (
          <ul className="divide-y divide-ink-100 rounded-lg border border-ink-200">
            {principals.map((p) => (
              <li key={p.id} className="space-y-2 px-4 py-3">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-medium text-ink-900">{p.name}</span>
                  <span className="text-sm text-ink-500">{p.email}</span>
                  <Badge tone={p.canSignIn ? 'success' : 'neutral'}>{p.canSignIn ? 'Can sign in' : 'Sign-in off'}</Badge>
                  {p.mustChangePassword && <Badge tone="info">Changes password at next sign-in</Badge>}
                </div>
                <div className="flex flex-wrap gap-2">
                  <Button size="sm" variant="secondary" onClick={() => { setResetting(p.id); setPassword('') }}>New password</Button>
                  <Button size="sm" variant="ghost" onClick={() => signIn.mutate({ id: p.id, on: !p.canSignIn })}>
                    {p.canSignIn ? 'Switch sign-in off' : 'Switch sign-in on'}
                  </Button>
                </div>
                {resetting === p.id && (
                  <div className="flex flex-wrap items-end gap-2">
                    <Input label="New password" type="password" autoComplete="new-password" value={password}
                      hint="At least 10 characters" onChange={(e) => setPassword(e.target.value)} />
                    <Button size="sm" onClick={() => reset.mutate(p.id)} isLoading={reset.isPending} disabled={password.length < 10}>Save</Button>
                    <Button size="sm" variant="secondary" onClick={() => setResetting(null)}>Cancel</Button>
                  </div>
                )}
              </li>
            ))}
          </ul>
        )}
        {adding ? (
          <div className="space-y-3 rounded-lg border border-ink-200 p-4">
            <PrincipalFields value={draft} onChange={setDraft} />
            <div className="flex gap-2">
              <Button onClick={() => {
                const missing = principalProblem(draft)
                if (missing) { setProblem(missing); return }
                add.mutate()
              }} isLoading={add.isPending}>Add principal</Button>
              <Button variant="secondary" onClick={() => setAdding(false)}>Cancel</Button>
            </div>
          </div>
        ) : (
          list.isSuccess && <Button size="sm" variant={principals.length === 0 ? 'primary' : 'ghost'} onClick={() => setAdding(true)}>
            {principals.length === 0 ? 'Add principal' : 'Add another principal'}
          </Button>
        )}
      </CardBody>
    </Card>
  )
}
