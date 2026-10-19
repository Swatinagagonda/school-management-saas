import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CalendarRange, Check, ChevronDown } from 'lucide-react'
import { ApiError } from '@/api/client'
import { fetchSessions, setCurrentSession } from '@/api/endpoints/schoolAdmin'
import { useConfirm } from '@/components/ui/ConfirmProvider'
import { Menu, type MenuItem } from '@/components/ui/Menu'
import { useToast } from '@/components/ui/ToastProvider'
import { useAuth } from '@/features/auth/AuthProvider'
import { useCampusScope } from '@/features/scope/useCampusScope'

/** The workspace-wide campus, when the school has more than one. */
export function HeaderCampusPicker() {
  const { campusId, setCampusId, campuses, hasChoice } = useCampusScope()
  if (!hasChoice) return null
  return (
    <select
      aria-label="Campus shown in every list"
      className="hidden h-10 max-w-44 rounded-lg border border-ink-200 bg-white px-2.5 text-sm text-ink-800 focus:border-brand-500 focus:outline-none md:block"
      value={campusId}
      onChange={(e) => setCampusId(e.target.value)}
    >
      <option value="">All campuses</option>
      {campuses.map((c) => (
        <option key={c.id} value={c.id}>{c.name}</option>
      ))}
    </select>
  )
}

/**
 * Which academic session the school is in.
 *
 * Everyone sees it; someone who manages academics can switch the school's
 * current session from here. That changes it for every user -- fee setup,
 * attendance and exams all work in the current session -- so it asks first.
 */
export function HeaderSessionPicker() {
  const { can } = useAuth()
  const queryClient = useQueryClient()
  const confirm = useConfirm()
  const toast = useToast()

  const sessions = useQuery({
    queryKey: ['settings', 'sessions'],
    queryFn: fetchSessions,
    enabled: can('academics:read'),
    staleTime: 5 * 60_000,
  })
  const switchTo = useMutation({
    mutationFn: setCurrentSession,
    // Nearly every screen reads the current session, so refresh them all.
    onSuccess: () => void queryClient.invalidateQueries(),
  })

  const current = sessions.data?.find((s) => s.current)
  if (!current) return null

  const label = (
    // whitespace-nowrap: the top bar now also carries the trial badge and
    // "+ New", and without this the year broke across two lines at 1366.
    <span className="inline-flex items-center gap-1.5 whitespace-nowrap">
      <CalendarRange className="size-4 shrink-0 text-ink-400" aria-hidden="true" />
      <span className="text-ink-500">Session</span>
      <span className="font-medium text-ink-800">{current.name}</span>
    </span>
  )

  if (!can('academics:manage') || (sessions.data?.length ?? 0) < 2) {
    return <span className="hidden h-10 items-center px-2 text-sm xl:inline-flex">{label}</span>
  }

  const items: MenuItem[] = (sessions.data ?? []).map((s) => ({
    kind: 'button',
    label: s.current ? `${s.name} (current)` : s.name,
    icon: s.current ? <Check className="size-4" /> : <span className="size-4" />,
    onSelect: () => {
      if (s.current) return
      void (async () => {
        const ok = await confirm({
          title: `Make ${s.name} the current session?`,
          description:
            'This changes it for everyone in the school: new attendance, fees and exams will be recorded in this session.',
          confirmLabel: `Switch to ${s.name}`,
        })
        if (!ok) return
        try {
          await switchTo.mutateAsync(s.id)
          toast.success(`${s.name} is now the current session.`)
        } catch (err) {
          toast.error(err instanceof ApiError ? err.message : 'Could not switch the session.')
        }
      })()
    },
  }))

  return (
    <div className="hidden xl:block">
      <Menu
        label="Academic session"
        align="right"
        triggerClassName="inline-flex h-10 items-center gap-1 rounded-lg px-2.5 text-sm hover:bg-ink-100"
        trigger={
          <>
            {label}
            <ChevronDown className="size-4 text-ink-400" aria-hidden="true" />
          </>
        }
        items={items}
      />
    </div>
  )
}
