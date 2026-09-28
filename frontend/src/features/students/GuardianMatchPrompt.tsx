import { useQuery } from '@tanstack/react-query'
import { Link2, Users } from 'lucide-react'
import { findGuardianMatches } from '@/api/endpoints/students'
import type { GuardianMatch } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { useDebounced } from '@/hooks/useDebounced'

/** Enough digits that a match is likely family, not coincidence. Mirrors GuardianKeys. */
function worthLookingUp(phone: string, nationalId: string): boolean {
  return phone.replace(/\D/g, '').length >= 7 || nationalId.replace(/[^A-Za-z0-9]/g, '').length >= 4
}

interface GuardianMatchPromptProps {
  phone: string
  nationalId: string
  /** The parent this form is linked to, if the clerk already chose one. */
  linked: GuardianMatch | null
  onLink: (match: GuardianMatch) => void
  onUnlink: () => void
}

/**
 * "This parent is already on file" -- shown while a guardian is being typed in.
 *
 * Suggests, never decides: two families can share a phone, so the clerk
 * confirms. Linking keeps siblings on one record, which is what makes the
 * family fee view and a single phone-number change work.
 */
export function GuardianMatchPrompt({ phone, nationalId, linked, onLink, onUnlink }: GuardianMatchPromptProps) {
  const debouncedPhone = useDebounced(phone.trim(), 400)
  const debouncedId = useDebounced(nationalId.trim(), 400)
  const enabled = !linked && worthLookingUp(debouncedPhone, debouncedId)

  const matches = useQuery({
    queryKey: ['students', 'guardian-matches', debouncedPhone, debouncedId],
    queryFn: () => findGuardianMatches(debouncedPhone || undefined, debouncedId || undefined),
    enabled,
    staleTime: 30_000,
  })

  if (linked) {
    return (
      <Alert
        tone="success"
        icon={<Link2 className="size-4" aria-hidden="true" />}
        title={`Linked to ${linked.fullName}, already on file`}
        action={
          <Button type="button" variant="ghost" size="sm" onClick={onUnlink}>
            Undo
          </Button>
        }
      >
        {childrenLine(linked)} Their details stay as they are on file.
      </Alert>
    )
  }

  if (!enabled || !matches.data || matches.data.length === 0) {
    return null
  }

  return (
    <div className="space-y-2" aria-live="polite">
      {matches.data.map((match) => (
        <Alert
          key={match.id}
          tone="info"
          icon={<Users className="size-4" aria-hidden="true" />}
          title={`Already on file: ${match.fullName}`}
          action={
            <Button type="button" size="sm" variant="secondary" onClick={() => onLink(match)}>
              Same person
            </Button>
          }
        >
          {match.phone}
          {match.matchedOn.includes('NATIONAL_ID') && ' · same ID number'}. {childrenLine(match)} If
          this is the same parent, link them so the children share one record.
        </Alert>
      ))}
    </div>
  )
}

function childrenLine(match: GuardianMatch): string {
  if (match.children.length === 0) return ''
  const names = match.children.map((c) => `${c.fullName} (${c.admissionNumber})`).join(', ')
  return `Parent of ${names}.`
}
