import { useQuery } from '@tanstack/react-query'
import { fetchProfile, scopeKey } from '@/api/endpoints/portal'
import { Card, CardBody } from '@/components/ui/Card'
import { formatDate, humanize } from './format'
import { PortalQuery } from './PortalQuery'
import { usePortalScope } from './usePortalScope'

/**
 * A student's profile, as the portal shows it.
 *
 * Only what the server sends: no national id, address, contact details or
 * other guardians ever reach the browser, so none can be shown by mistake.
 */
export function ProfilePage() {
  const scope = usePortalScope()
  const query = useQuery({ queryKey: [...scopeKey(scope), 'profile'], queryFn: () => fetchProfile(scope) })

  return (
    <PortalQuery query={query} subject="this profile">
      {(profile) => {
        const rows: [string, string | null | undefined][] = [
          ['Admission number', profile.admissionNumber],
          ['Class', profile.className],
          ['Section', profile.sectionName],
          ['Roll number', profile.rollNumber],
          ['Session', profile.sessionName],
          ['Date of birth', formatDate(profile.dateOfBirth)],
          ['Gender', humanize(profile.gender)],
          ['Status', humanize(profile.status)],
          ...(profile.relationship ? [['Your relationship', humanize(profile.relationship)] as [string, string]] : []),
        ]
        return (
          <Card>
            <CardBody>
              <dl className="grid gap-x-6 gap-y-4 sm:grid-cols-2">
                {rows.map(([label, value]) => (
                  <div key={label}>
                    <dt className="text-sm text-ink-500">{label}</dt>
                    <dd className="mt-0.5 text-sm font-medium text-ink-900">{value || '—'}</dd>
                  </div>
                ))}
              </dl>
            </CardBody>
          </Card>
        )
      }}
    </PortalQuery>
  )
}
