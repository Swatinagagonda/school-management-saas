import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, Printer } from 'lucide-react'
import { useMemo, type ReactNode } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError, fetchImageDataUrl } from '@/api/client'
import { fetchPrintLetterhead } from '@/api/endpoints/print'
import type { Letterhead } from '@/api/types'
import { Button } from '@/components/ui/Button'
import { PrintFrameContext, usePrintedBy, usePrintFrame, type PrintFrame } from './printFrame'
import { numbersLine, printedLine, printTableCss, PRINT_FONT, WATERMARK_OPACITY } from './printLook'

interface PrintShellProps {
  title: string
  /** 'portrait' for receipts and sheets, 'landscape' for three-copy vouchers. */
  orientation?: 'portrait' | 'landscape'
  /** The paper's margin on all four sides, in mm; 10 unless a printout needs more (the timetable: 12). */
  marginMm?: number
  isLoading: boolean
  error: unknown
  /** Extra buttons in the toolbar, beside Print (never printed). */
  actions?: ReactNode
  children?: ReactNode
}

const LOGO_PATH = '/settings/school/logo'

function useLogo(enabled: boolean) {
  return useQuery({
    queryKey: ['school', 'logo', 'print'],
    queryFn: () => fetchImageDataUrl(LOGO_PATH),
    enabled,
    staleTime: 5 * 60_000,
  })
}

/**
 * A page meant for paper: a small toolbar that never prints, and white paper
 * underneath whatever the screen theme is.
 *
 * Lives outside the app shell, so the printout carries no menu or header.
 *
 * The formal look of every printout lives here, so each one changes at once (owner, 2026-11-06): the same
 * font and tables, a faint watermark of the school's logo (or its name) on every page unless the school
 * switched it off, and "Printed on … by …" at the foot of each sheet.
 */
export function PrintShell({ title, orientation = 'portrait', marginMm = 10, isLoading, error, actions, children }: PrintShellProps) {
  const navigate = useNavigate()
  const letterhead = useQuery({ queryKey: ['print', 'letterhead'], queryFn: fetchPrintLetterhead, staleTime: 5 * 60_000 })
  const school = letterhead.data ?? null
  const logo = useLogo(Boolean(school?.watermark && school.hasLogo))
  const printedBy = usePrintedBy()
  const frame = useMemo<PrintFrame>(() => ({ school, printed: printedLine(new Date(), printedBy), printedBy }), [school, printedBy])

  return (
    <PrintFrameContext.Provider value={frame}>
      <div className="min-h-dvh bg-ink-100 print:bg-white">
        {/* No page margin, so the browser has nowhere to print its own date, title and web address; each
            sheet keeps the same white edge with a clear border that repeats on every printed page. */}
        <style>{`@page { size: A4 ${orientation}; margin: 0; }
          @media print { .print-paper { border: ${marginMm}mm solid transparent; box-decoration-break: clone; -webkit-box-decoration-break: clone; } }
          @media print { html, body { background: #fff !important; } }
          ${printTableCss('.print-doc')}`}</style>

        <div className="sticky top-0 z-10 flex flex-wrap items-center gap-2 border-b border-ink-200 bg-white px-4 py-2.5 print:hidden">
          <Button variant="ghost" size="sm" leftIcon={<ArrowLeft className="size-4" />} onClick={() => navigate(-1)}>
            Back
          </Button>
          <h1 className="min-w-0 flex-1 truncate text-sm font-semibold text-ink-900">{title}</h1>
          {actions}
          <Button
            size="sm"
            leftIcon={<Printer className="size-4" />}
            onClick={() => window.print()}
            disabled={isLoading || Boolean(error)}
          >
            Print
          </Button>
        </div>

        {school?.watermark && !isLoading && error == null && <Watermark school={school} logo={logo.data ?? null} />}

        <main className="print-doc relative mx-auto max-w-[297mm] p-4 print:max-w-none print:p-0" style={{ fontFamily: PRINT_FONT }}>
          {isLoading && <p className="py-16 text-center text-sm text-ink-500">Preparing the printout…</p>}
          {!isLoading && error != null && (
            <p role="alert" className="py-16 text-center text-sm text-danger-700">
              {error instanceof ApiError ? error.message : 'Could not load this printout.'}
            </p>
          )}
          {!isLoading && error == null && children}
        </main>
      </div>
    </PrintFrameContext.Provider>
  )
}

/**
 * The faint watermark: fixed in the middle of the screen, and on paper in the middle of every page (a fixed
 * element repeats on each printed page). Above the white sheets but never in the way of a click.
 */
function Watermark({ school, logo }: { school: Letterhead; logo: string | null }) {
  return (
    <div
      aria-hidden="true"
      data-testid="print-watermark"
      className="pointer-events-none fixed inset-0 z-[5] flex items-center justify-center overflow-hidden print:z-0"
      style={{ opacity: WATERMARK_OPACITY }}
    >
      {logo ? (
        <img src={logo} alt="" className="w-[55vmin] max-w-[120mm] object-contain grayscale" />
      ) : (
        <p
          className="max-w-[90vw] -rotate-[35deg] text-center text-[64px] leading-tight font-bold text-black"
          style={{ fontFamily: PRINT_FONT }}
        >
          {school.name}
        </p>
      )}
    </div>
  )
}

/** One sheet of paper on screen; on paper, just the content. Ends with "Printed on … by …" unless told not to. */
export function Paper({ children, className = '', footer = true }: { children: ReactNode; className?: string; footer?: boolean }) {
  return (
    <div
      className={`print-paper mx-auto mb-4 bg-white text-[#111] shadow-card print:mb-0 print:bg-transparent print:shadow-none ${className}`}
      style={{ colorScheme: 'light' }}
    >
      {children}
      {/* A sheet that pads itself gives the footer its edges; an unpadded one gets the footer's own. */}
      {footer && <PrintedFooter inset={!/(^|\s)(p|px)-/.test(className)} />}
    </div>
  )
}

/** "Printed on 06-11-2026, 3:10 pm by Meena Rao", small, at the foot of a sheet. */
export function PrintedFooter({ inset = false }: { inset?: boolean }) {
  const frame = usePrintFrame()
  if (!frame) return null
  return (
    <div className={inset ? 'px-[8mm] pb-[4mm]' : ''}>
      <p className="mt-4 border-t border-[#ddd] pt-1 text-[9px] text-[#666]" data-testid="printed-footer">
        {frame.printed}
      </p>
    </div>
  )
}

/** Signature lines, evenly across the foot of a sheet: "Class teacher", "Principal". */
export function Signatures({ labels }: { labels: string[] }) {
  return (
    <div className="mt-10 grid gap-6" style={{ gridTemplateColumns: `repeat(${labels.length}, minmax(0, 1fr))` }}>
      {labels.map((label) => (
        <p key={label} className="border-t border-[#111] pt-1 text-center text-[11px]">{label}</p>
      ))}
    </div>
  )
}

/**
 * The school's logo, name and contact lines at the top of a printout, with the affiliation number and UDISE
 * code when the school has set them. Without a `school`, the shared letterhead the frame loaded is used.
 */
export function LetterheadBlock({ school, compact = false }: { school?: Letterhead; compact?: boolean }) {
  const frame = usePrintFrame()
  // The page's own letterhead, with the numbers from the shared one when the page's data has none.
  const shown: Letterhead | null = school
    ? { ...school, affiliationNumber: school.affiliationNumber ?? frame?.school?.affiliationNumber, udiseCode: school.udiseCode ?? frame?.school?.udiseCode }
    : frame?.school ?? null
  const logo = useLogo(Boolean(shown?.hasLogo))
  if (!shown) return null
  const place = [shown.address, shown.city].filter(Boolean).join(', ')
  const contact = [shown.phone, shown.email].filter(Boolean).join(' · ')
  const numbers = numbersLine(shown)

  return (
    <div className="flex items-center gap-3">
      {logo.data && (
        <img
          src={logo.data}
          alt=""
          // A wide logo may be up to 2.5 times as wide as high, as on the PDFs.
          className={compact ? 'h-10 w-auto max-w-[100px] shrink-0 object-contain' : 'h-14 w-auto max-w-[140px] shrink-0 object-contain'}
        />
      )}
      <div className="min-w-0">
        <p className={compact ? 'text-sm font-bold leading-tight' : 'text-lg font-bold leading-tight'}>{shown.name}</p>
        {place && <p className="text-[11px] leading-snug text-[#444]">{place}</p>}
        {contact && <p className="text-[11px] leading-snug text-[#444]">{contact}</p>}
        {numbers && <p className="text-[11px] leading-snug text-[#444]">{numbers}</p>}
      </div>
    </div>
  )
}
