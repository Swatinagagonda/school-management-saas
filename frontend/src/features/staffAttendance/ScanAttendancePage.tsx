import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Camera, CameraOff, ClipboardList, MapPin, Volume2, VolumeX, X } from 'lucide-react'
import QrScanner from 'qr-scanner'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { ApiError, fetchImageDataUrl } from '@/api/client'
import { fetchCheckinSettings, fetchStaffDay, scanCard } from '@/api/endpoints/staffAttendance'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'
import { signal, unlockSound } from './feedback'
import {
  countLabel,
  FLASH_MS,
  type FlashKind,
  flashKind,
  flashTitle,
  isOurCard,
  RepeatGuard,
} from './scanLogic'

interface Flash {
  id: number
  kind: FlashKind
  name?: string | null
  designation?: string | null
  photoUrl?: string | null
  message: string
}

interface Recent {
  id: number
  kind: FlashKind
  text: string
}

type CameraState = 'starting' | 'running' | 'denied' | 'unavailable'
type LocationState = 'waiting' | 'ok' | 'denied'

const FLASH_STYLES: Record<FlashKind, string> = {
  present: 'bg-success-600',
  late: 'bg-success-700',
  duplicate: 'bg-warning-500 text-ink-950',
  refused: 'bg-danger-600',
}

/**
 * Staff check-in: the camera opens straight away and stays open.
 *
 * Hold up ID cards one after another. Each is marked Present (or Late after
 * the school's cutoff) with no button to press; the name and photo flash for
 * under a second so the person scanning can see the card is in the right
 * hands, then the screen is ready for the next card. A card already marked
 * today gets an amber flash and a double beep, and scanning simply carries on.
 *
 * Staff only. Students stay on the manual register.
 */
export function ScanAttendancePage() {
  const { can } = useAuth()
  const queryClient = useQueryClient()
  const videoBox = useRef<HTMLDivElement>(null)
  const guard = useRef(new RepeatGuard())
  const position = useRef<GeolocationPosition | null>(null)
  const flashTimer = useRef<number | undefined>(undefined)
  const nextId = useRef(1)

  const [camera, setCamera] = useState<CameraState>('starting')
  const [location, setLocation] = useState<LocationState>('waiting')
  const [flash, setFlash] = useState<Flash | null>(null)
  const [count, setCount] = useState<number | null>(null)
  const [recent, setRecent] = useState<Recent[]>([])
  const [sound, setSound] = useState(false)

  const settings = useQuery({ queryKey: ['staff-attendance', 'settings'], queryFn: fetchCheckinSettings })
  const board = useQuery({
    queryKey: ['staff-attendance', 'day', 'today'],
    queryFn: async () => {
      const day = await fetchStaffDay()
      // Photos load now, in the background, so a scan shows one instantly.
      for (const entry of day.staff) {
        if (entry.photoUrl) {
          void queryClient.prefetchQuery({
            queryKey: ['image', entry.photoUrl],
            queryFn: () => fetchImageDataUrl(entry.photoUrl!),
            staleTime: Infinity,
          })
        }
      }
      return day
    },
  })

  const needsLocation = settings.data?.requireLocation === true
  const geolocationMissing = typeof navigator === 'undefined' || !('geolocation' in navigator)
  const shownCount = count ?? board.data?.atSchool ?? 0

  const show = useCallback((next: Omit<Flash, 'id'>) => {
    const id = nextId.current++
    setFlash({ ...next, id })
    setRecent((items) =>
      [{ id, kind: next.kind, text: next.name ? `${next.name} · ${next.message}` : next.message }, ...items].slice(0, 5),
    )
    signal(next.kind)
    window.clearTimeout(flashTimer.current)
    flashTimer.current = window.setTimeout(() => setFlash(null), FLASH_MS)
  }, [])

  const handleCode = useCallback(
    async (raw: string) => {
      const code = raw.trim()
      if (!guard.current.accept(code, Date.now())) return
      if (!isOurCard(code)) {
        show({ kind: 'refused', message: 'That is not a staff ID card.' })
        return
      }
      const coords = position.current?.coords
      try {
        const result = await scanCard({
          code,
          latitude: coords?.latitude,
          longitude: coords?.longitude,
          accuracyMeters: coords?.accuracy,
        })
        // Answers can arrive out of order; the count only ever goes up in a day.
        setCount((current) => Math.max(current ?? 0, result.atSchoolToday))
        show({
          kind: flashKind(result),
          name: result.name,
          designation: result.designation,
          photoUrl: result.photoUrl,
          message: result.message,
        })
      } catch (err) {
        show({
          kind: 'refused',
          message: err instanceof ApiError ? err.message : 'Could not reach the server. Check the connection.',
        })
      }
    },
    [show],
  )

  // The newest handler, for a scanner that is created once.
  const onDecode = useRef(handleCode)
  useEffect(() => {
    onDecode.current = handleCode
  }, [handleCode])

  // Camera: straight on, and on until the page is left.
  //
  // Each scanner gets a <video> of its own. A stopped scanner switches off
  // whatever stream is on its video a moment later, so a scanner started
  // straight after on the same element -- a quick remount -- would have its
  // camera turned off under it.
  useEffect(() => {
    const box = videoBox.current
    if (!box) return
    const element = document.createElement('video')
    element.className = 'h-full w-full object-cover'
    element.playsInline = true
    element.muted = true
    element.setAttribute('aria-label', 'Camera')
    box.appendChild(element)
    const scanner = new QrScanner(element, (result) => void onDecode.current(result.data), {
      preferredCamera: 'environment',
      maxScansPerSecond: 12,
      returnDetailedScanResult: true,
      highlightScanRegion: false,
      highlightCodeOutline: false,
    })
    scanner
      .start()
      .then(() => setCamera('running'))
      .catch((error: unknown) => {
        const text = String(error)
        setCamera(/NotAllowed|Permission|denied/i.test(text) ? 'denied' : 'unavailable')
      })
    return () => {
      scanner.destroy()
      element.remove()
    }
  }, [])

  // Location, only when the school checks it: watched, so every scan carries a fresh position.
  useEffect(() => {
    if (!needsLocation || geolocationMissing) return
    const watch = navigator.geolocation.watchPosition(
      (next) => {
        position.current = next
        setLocation('ok')
      },
      () => setLocation('denied'),
      { enableHighAccuracy: true, maximumAge: 15_000, timeout: 30_000 },
    )
    return () => navigator.geolocation.clearWatch(watch)
  }, [needsLocation, geolocationMissing])

  useEffect(() => () => window.clearTimeout(flashTimer.current), [])

  const exitTo = can('staff_attendance:read') ? '/staff/attendance' : '/'

  return (
    <div
      data-fixed-colors
      className="fixed inset-0 flex flex-col bg-ink-950 text-white"
      onPointerDown={() => {
        unlockSound()
        setSound(true)
      }}
    >
      <header className="z-10 flex items-center gap-2 px-3 py-2.5">
        <Link to={exitTo} aria-label="Close scanner" className="rounded-lg p-2 hover:bg-white/10">
          <X className="size-5" aria-hidden="true" />
        </Link>
        <h1 className="min-w-0 flex-1 truncate text-base font-semibold">Scan attendance</h1>
        <span className="rounded-full bg-white/10 px-3 py-1 text-sm font-semibold tabular-nums" aria-live="polite">
          {countLabel(shownCount)}
        </span>
      </header>

      <div className="relative min-h-0 flex-1 overflow-hidden">
        <div ref={videoBox} className="h-full w-full" />

        {/* Where to hold the card. */}
        {camera === 'running' && !flash && (
          <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
            <div className="size-56 max-w-[70vw] rounded-3xl border-4 border-white/70 shadow-[0_0_0_100vmax_rgb(0_0_0/0.35)]" />
          </div>
        )}

        {camera !== 'running' && (
          <div className="absolute inset-0 flex flex-col items-center justify-center gap-3 px-6 text-center">
            {camera === 'starting' ? (
              <>
                <Camera className="size-10 text-white/70" aria-hidden="true" />
                <p className="text-sm text-white/80">Starting the camera…</p>
              </>
            ) : (
              <>
                <CameraOff className="size-10 text-white/70" aria-hidden="true" />
                <p className="text-base font-semibold">
                  {camera === 'denied' ? 'Camera access was not allowed' : 'No camera could be started'}
                </p>
                <p className="max-w-sm text-sm text-white/70">
                  {camera === 'denied'
                    ? 'Allow camera access for this site in the browser settings, then reload.'
                    : typeof window !== 'undefined' && !window.isSecureContext
                      ? 'The camera needs a secure (https) connection.'
                      : 'Check that this device has a camera and no other app is using it.'}
                </p>
                <Link to="/staff/attendance" className="rounded-lg bg-white px-4 py-2 text-sm font-semibold text-ink-900">
                  Mark attendance by hand
                </Link>
              </>
            )}
          </div>
        )}

        {flash && (
          <div
            key={flash.id}
            role="status"
            className={cn(
              'absolute inset-x-3 bottom-3 flex items-center gap-4 rounded-2xl p-4 shadow-overlay animate-fade-in',
              FLASH_STYLES[flash.kind],
            )}
          >
            {flash.name ? (
              <PersonPhoto name={flash.name} photoUrl={flash.photoUrl} size="xl" className="ring-4 ring-white/80" />
            ) : null}
            <div className="min-w-0">
              <p className="text-2xl font-bold leading-tight">{flashTitle(flash.kind)}</p>
              {flash.name && <p className="truncate text-lg font-semibold">{flash.name}</p>}
              {flash.designation && <p className="truncate text-sm opacity-90">{flash.designation}</p>}
              <p className="mt-0.5 text-sm opacity-90">{flash.message}</p>
            </div>
          </div>
        )}
      </div>

      <footer className="z-10 space-y-2 px-3 pb-3 pt-2 text-xs text-white/80">
        <div className="flex flex-wrap items-center gap-x-4 gap-y-1">
          {needsLocation && (
            <span className="inline-flex items-center gap-1">
              <MapPin className="size-3.5" aria-hidden="true" />
              {geolocationMissing
                ? 'This browser cannot share location'
                : location === 'ok'
                  ? 'Location ready'
                  : location === 'denied'
                    ? 'Location not allowed: scans will be refused off the school network'
                    : 'Finding location…'}
            </span>
          )}
          <span className="inline-flex items-center gap-1">
            {sound ? <Volume2 className="size-3.5" aria-hidden="true" /> : <VolumeX className="size-3.5" aria-hidden="true" />}
            {sound ? 'Sound on' : 'Tap the screen once for sound'}
          </span>
          <Link to="/staff/attendance" className="ml-auto inline-flex items-center gap-1 underline">
            <ClipboardList className="size-3.5" aria-hidden="true" />
            Mark by hand
          </Link>
        </div>
        {recent.length > 0 && (
          <ol className="space-y-0.5" aria-label="Recent scans">
            {recent.map((item) => (
              <li key={item.id} className="flex items-center gap-2 truncate">
                <span
                  className={cn(
                    'size-2 shrink-0 rounded-full',
                    item.kind === 'refused' ? 'bg-danger-500' : item.kind === 'duplicate' ? 'bg-warning-500' : 'bg-success-500',
                  )}
                  aria-hidden="true"
                />
                <span className="truncate">{item.text}</span>
              </li>
            ))}
          </ol>
        )}
      </footer>
    </div>
  )
}
