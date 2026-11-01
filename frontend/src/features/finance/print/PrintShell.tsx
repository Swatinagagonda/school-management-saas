import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, Printer } from 'lucide-react'
import type { ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError, fetchImageDataUrl } from '@/api/client'
import type { Letterhead } from '@/api/types'
import { Button } from '@/components/ui/Button'

interface PrintShellProps {
  title: string
  /** 'portrait' for receipts and sheets, 'landscape' for three-copy vouchers. */
  orientation?: 'portrait' | 'landscape'
  /** The paper's margin on all four sides, in mm; 10 unless a printout needs more (the timetable: 12). */
  marginMm?: number
  isLoading: boolean
  error: unknown
  children?: ReactNode
}

/**
 * A page meant for paper: a small toolbar that never prints, and white paper
 * underneath whatever the screen theme is.
 *
 * Lives outside the app shell, so the printout carries no menu or header.
 */
export function PrintShell({ title, orientation = 'portrait', marginMm = 10, isLoading, error, children }: PrintShellProps) {
  const navigate = useNavigate()

  return (
    <div className="min-h-dvh bg-ink-100 print:bg-white">
      <style>{`@page { size: A4 ${orientation}; margin: ${marginMm}mm; }
        @media print { html, body { background: #fff !important; } }`}</style>

      <div className="sticky top-0 z-10 flex flex-wrap items-center gap-2 border-b border-ink-200 bg-white px-4 py-2.5 print:hidden">
        <Button variant="ghost" size="sm" leftIcon={<ArrowLeft className="size-4" />} onClick={() => navigate(-1)}>
          Back
        </Button>
        <h1 className="min-w-0 flex-1 truncate text-sm font-semibold text-ink-900">{title}</h1>
        <Button
          size="sm"
          leftIcon={<Printer className="size-4" />}
          onClick={() => window.print()}
          disabled={isLoading || Boolean(error)}
        >
          Print
        </Button>
      </div>

      <main className="mx-auto max-w-[297mm] p-4 print:max-w-none print:p-0">
        {isLoading && <p className="py-16 text-center text-sm text-ink-500">Preparing the printout…</p>}
        {!isLoading && error != null && (
          <p role="alert" className="py-16 text-center text-sm text-danger-700">
            {error instanceof ApiError ? error.message : 'Could not load this printout.'}
          </p>
        )}
        {!isLoading && error == null && children}
      </main>
    </div>
  )
}

/** One sheet of paper on screen; on paper, just the content. */
export function Paper({ children, className = '' }: { children: ReactNode; className?: string }) {
  return (
    <div
      className={`mx-auto mb-4 bg-white text-[#111] shadow-card print:mb-0 print:shadow-none ${className}`}
      style={{ colorScheme: 'light' }}
    >
      {children}
    </div>
  )
}

const LOGO_PATH = '/settings/school/logo'

/** The school's logo, name and contact lines at the top of a printout. */
export function LetterheadBlock({ school, compact = false }: { school: Letterhead; compact?: boolean }) {
  const logo = useQuery({
    queryKey: ['school', 'logo', 'print'],
    queryFn: () => fetchImageDataUrl(LOGO_PATH),
    enabled: school.hasLogo,
    staleTime: 5 * 60_000,
  })
  const place = [school.address, school.city].filter(Boolean).join(', ')
  const contact = [school.phone, school.email].filter(Boolean).join(' · ')

  return (
    <div className="flex items-center gap-3">
      {logo.data && (
        <img
          src={logo.data}
          alt=""
          className={compact ? 'size-10 shrink-0 object-contain' : 'size-14 shrink-0 object-contain'}
        />
      )}
      <div className="min-w-0">
        <p className={compact ? 'text-sm font-bold leading-tight' : 'text-lg font-bold leading-tight'}>{school.name}</p>
        {place && <p className="text-[11px] leading-snug text-[#444]">{place}</p>}
        {contact && <p className="text-[11px] leading-snug text-[#444]">{contact}</p>}
      </div>
    </div>
  )
}
