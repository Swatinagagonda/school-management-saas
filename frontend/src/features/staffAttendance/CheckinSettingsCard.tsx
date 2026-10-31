import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Crosshair, IdCard, ShieldCheck, Wifi } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '@/api/client'
import { fetchCheckinSettings, updateCheckinSettings } from '@/api/endpoints/staffAttendance'
import type { CheckinSettings } from '@/api/types'
import { Alert } from '@/components/ui/Alert'
import { Button } from '@/components/ui/Button'
import { Card, CardBody, CardHeader } from '@/components/ui/Card'
import { Input } from '@/components/ui/Input'
import { ErrorState, TableSkeleton } from '@/components/ui/States'
import { useToast } from '@/components/ui/ToastProvider'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { isPrivateAddress } from './network'

interface Form {
  lateAfter: string
  requireNetwork: boolean
  allowedNetworks: string
  requireLocation: boolean
  latitude: string
  longitude: string
  radiusMeters: string
  newCardsOnly: boolean
}

function toForm(s: CheckinSettings): Form {
  return {
    lateAfter: s.lateAfter.slice(0, 5),
    requireNetwork: s.requireNetwork,
    allowedNetworks: s.allowedNetworks ?? '',
    requireLocation: s.requireLocation,
    latitude: s.latitude == null ? '' : String(s.latitude),
    longitude: s.longitude == null ? '' : String(s.longitude),
    radiusMeters: String(s.radiusMeters),
    newCardsOnly: s.newCardsOnly,
  }
}

/**
 * When "late" starts, and where scans must come from.
 *
 * The network and location checks stop a photo of a card being scanned from
 * somewhere else. Either passing is enough, so a phone on mobile data inside
 * the gate still works when both are on.
 */
export function CheckinSettingsCard() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const query = useQuery({ queryKey: ['staff-attendance', 'settings'], queryFn: fetchCheckinSettings })
  const [form, setForm] = useState<Form | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [locating, setLocating] = useState(false)
  const current = form ?? (query.data ? toForm(query.data) : null)

  const save = useMutation({
    mutationFn: (f: Form) =>
      updateCheckinSettings({
        lateAfter: f.lateAfter,
        requireNetwork: f.requireNetwork,
        allowedNetworks: f.allowedNetworks.trim() || null,
        requireLocation: f.requireLocation,
        latitude: f.latitude.trim() ? Number(f.latitude) : null,
        longitude: f.longitude.trim() ? Number(f.longitude) : null,
        radiusMeters: Number(f.radiusMeters),
        newCardsOnly: f.newCardsOnly,
      }),
    onSuccess: (saved) => {
      queryClient.setQueryData(['staff-attendance', 'settings'], saved)
      setForm(null)
      toast.success('Check-in settings saved.')
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : 'Could not save the check-in settings.'),
  })

  if (query.isPending) return <Card><CardBody><TableSkeleton rows={3} columns={2} /></CardBody></Card>
  if (query.isError || !current) {
    return (
      <Card>
        <CardBody className="p-0">
          <ErrorState message="Check-in settings could not be loaded." onRetry={() => void query.refetch()} />
        </CardBody>
      </Card>
    )
  }

  const f = current
  const set = (patch: Partial<Form>) => setForm({ ...f, ...patch })
  const yourAddress = query.data?.yourAddress
  const hasYourAddress = Boolean(yourAddress && f.allowedNetworks.split(/[,\s]+/).includes(yourAddress))

  function takeThisLocation() {
    if (!('geolocation' in navigator)) {
      setError('This browser cannot share its location.')
      return
    }
    setLocating(true)
    navigator.geolocation.getCurrentPosition(
      (position) => {
        setLocating(false)
        set({
          latitude: position.coords.latitude.toFixed(6),
          longitude: position.coords.longitude.toFixed(6),
        })
      },
      () => {
        setLocating(false)
        setError('Location access was not allowed. Allow it for this site, or type the coordinates.')
      },
      { enableHighAccuracy: true, timeout: 20_000 },
    )
  }

  function onSave() {
    setError(null)
    const radius = Number(f.radiusMeters)
    if (!/^\d{2}:\d{2}$/.test(f.lateAfter)) return setError('Choose the time late starts.')
    if (!Number.isInteger(radius) || radius < 20 || radius > 5000) {
      return setError('The distance must be a whole number of metres from 20 to 5,000.')
    }
    if (f.requireLocation && (!f.latitude.trim() || !f.longitude.trim())) {
      return setError("Set the school's location before switching on the location check.")
    }
    if (f.requireNetwork && !f.allowedNetworks.trim()) {
      return setError("Add the school's internet address before switching on the network check.")
    }
    save.mutate(f)
  }

  return (
    <Card>
      <CardHeader
        title="Check-in settings"
        icon={<ShieldCheck className="size-[18px]" aria-hidden="true" />}
        description="When late starts, and where scans must come from."
      />
      <CardBody className="space-y-5">
        {error && <Alert tone="danger">{error}</Alert>}

        <div className="w-40">
          <label htmlFor="late-after" className="mb-1.5 block text-sm font-medium text-ink-700">Late after</label>
          <input id="late-after" type="time" className={fieldStyles} value={f.lateAfter}
            onChange={(e) => set({ lateAfter: e.target.value })} />
        </div>

        <fieldset className="space-y-3 rounded-lg border border-ink-200 p-4">
          <legend className="px-1 text-sm font-medium text-ink-800">
            <Wifi className="mr-1 inline size-4" aria-hidden="true" /> School network
          </legend>
          <label className="flex items-start gap-2.5 text-sm text-ink-700">
            <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300 text-brand-600"
              checked={f.requireNetwork} onChange={(e) => set({ requireNetwork: e.target.checked })} />
            <span>Only accept scans from the school&apos;s internet connection</span>
          </label>
          <div>
            <label htmlFor="allowed-networks" className="mb-1.5 block text-sm font-medium text-ink-700">
              School internet addresses
            </label>
            <textarea id="allowed-networks" rows={2} className={fieldStyles} value={f.allowedNetworks}
              placeholder="103.21.4.7, 49.36.0.0/16"
              onChange={(e) => set({ allowedNetworks: e.target.value })} />
            <p className="mt-1 text-xs text-ink-500">
              A web page cannot read the Wi-Fi name, so the check compares the address your connection shows the
              internet. Some broadband plans change it from time to time; if scans are refused, add the new one.
            </p>
          </div>
          {yourAddress && !hasYourAddress && !isPrivateAddress(yourAddress) && (
            <Button variant="secondary" size="sm"
              onClick={() => set({ allowedNetworks: [f.allowedNetworks.trim(), yourAddress].filter(Boolean).join(', ') })}>
              Add this connection ({yourAddress})
            </Button>
          )}
          {yourAddress && isPrivateAddress(yourAddress) && (
            <p role="note" className="rounded-lg bg-warning-50 px-3 py-2 text-xs text-warning-800">
              This computer reaches the system through an inside address ({yourAddress}), a private address that is
              not the school&apos;s own internet address, so it cannot be added here. Ask whoever set up the system
              which address to enter.
            </p>
          )}
        </fieldset>

        <fieldset className="space-y-3 rounded-lg border border-ink-200 p-4">
          <legend className="px-1 text-sm font-medium text-ink-800">
            <Crosshair className="mr-1 inline size-4" aria-hidden="true" /> School location
          </legend>
          <label className="flex items-start gap-2.5 text-sm text-ink-700">
            <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300 text-brand-600"
              checked={f.requireLocation} onChange={(e) => set({ requireLocation: e.target.checked })} />
            <span>Only accept scans from a phone at school (GPS)</span>
          </label>
          <div className="grid gap-3 sm:grid-cols-3">
            <Input label="Latitude" inputMode="decimal" value={f.latitude} onChange={(e) => set({ latitude: e.target.value })} />
            <Input label="Longitude" inputMode="decimal" value={f.longitude} onChange={(e) => set({ longitude: e.target.value })} />
            <Input label="Within (metres)" inputMode="numeric" value={f.radiusMeters}
              onChange={(e) => set({ radiusMeters: e.target.value })} />
          </div>
          <Button variant="secondary" size="sm" isLoading={locating} onClick={takeThisLocation}
            leftIcon={<Crosshair className="size-4" aria-hidden="true" />}>
            Use this device&apos;s location
          </Button>
          <p className="text-xs text-ink-500">
            Stand at school when you press it. The phone asks once for permission to share its location.
          </p>
        </fieldset>

        <fieldset className="space-y-2 rounded-lg border border-ink-200 p-4">
          <legend className="px-1 text-sm font-medium text-ink-800">
            <IdCard className="mr-1 inline size-4" aria-hidden="true" /> Old check-in cards
          </legend>
          <label className="flex items-start gap-2.5 text-sm text-ink-700">
            <input type="checkbox" className="mt-0.5 size-4 rounded border-ink-300 text-brand-600"
              checked={f.newCardsOnly} onChange={(e) => set({ newCardsOnly: e.target.checked })} />
            <span>Accept only the new staff ID cards</span>
          </label>
          <p className="text-xs text-ink-500">
            Turn this on once everyone has their new ID card. The old printed check-in cards then stop working, and
            anyone who scans one is asked to use the new card.
          </p>
        </fieldset>

        <p className="text-xs text-ink-500">
          If both checks are on, passing either one is enough. They stop a photo of a card being scanned from somewhere
          else; they cannot stop a colleague bringing someone&apos;s card to the gate, which is why every scan shows
          the photo.
        </p>

        <div className="flex gap-2">
          <Button onClick={onSave} isLoading={save.isPending} disabled={form === null}>Save check-in settings</Button>
          {form !== null && <Button variant="secondary" onClick={() => { setForm(null); setError(null) }}>Discard changes</Button>}
        </div>
      </CardBody>
    </Card>
  )
}
