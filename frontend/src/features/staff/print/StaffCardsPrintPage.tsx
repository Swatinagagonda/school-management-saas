import { useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router-dom'
import { fetchCheckinCard, fetchCheckinCards } from '@/api/endpoints/staff'
import { fetchSchool } from '@/api/endpoints/schoolAdmin'
import type { CheckinCard, Letterhead } from '@/api/types'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { QrCode } from '@/components/ui/QrCode'
import { LetterheadBlock, Paper, PrintShell } from '@/features/finance/print/PrintShell'

/**
 * Staff ID cards with their check-in QR code: one (`/print/staff-card/:id`)
 * or everyone still working here (`/print/staff-cards`).
 *
 * Each card is bank-card size (85.6 × 54 mm), ten to an A4 sheet, with a
 * thin border to cut along. No barcode: the QR code is for check-in only.
 */
export function StaffCardsPrintPage() {
  const { id } = useParams()
  const cards = useQuery({
    queryKey: ['staff', 'checkin-cards', id ?? 'all'],
    queryFn: async () => (id ? [await fetchCheckinCard(id)] : fetchCheckinCards()),
  })
  // The school's name and logo; a card still prints without them.
  const school = useQuery({ queryKey: ['school'], queryFn: fetchSchool, retry: false })

  const letterhead: Letterhead | null = school.data
    ? {
        name: school.data.name,
        city: school.data.city,
        phone: school.data.phone,
        hasLogo: Boolean(school.data.logoUrl),
        currency: school.data.currency,
      }
    : null

  return (
    <PrintShell
      title={id ? 'Staff ID card' : `Staff ID cards${cards.data ? ` (${cards.data.length})` : ''}`}
      isLoading={cards.isPending}
      error={cards.error}
    >
      {cards.data && cards.data.length === 0 && (
        <p className="py-16 text-center text-sm text-ink-600">There is no active staff to print cards for.</p>
      )}
      {cards.data && cards.data.length > 0 && (
        <Paper className="w-full max-w-[210mm] p-4 print:p-0">
          <div className="flex flex-wrap justify-center gap-3 print:gap-[4mm]">
            {cards.data.map((card) => (
              <IdCard key={card.staffId} card={card} school={letterhead} />
            ))}
          </div>
        </Paper>
      )}
    </PrintShell>
  )
}

function IdCard({ card, school }: { card: CheckinCard; school: Letterhead | null }) {
  return (
    <section
      aria-label={`ID card for ${card.fullName}`}
      className="flex h-[54mm] w-[85.6mm] shrink-0 break-inside-avoid flex-col overflow-hidden rounded-[3mm] border border-[#999] bg-white text-[#111]"
    >
      <div className="border-b border-[#ccc] px-[3mm] py-[1.5mm]">
        {school ? <LetterheadBlock school={school} compact /> : <p className="text-[9pt] font-bold">Staff identity card</p>}
      </div>
      <div className="flex min-h-0 flex-1 items-center gap-[3mm] px-[3mm] py-[2mm]">
        <PersonPhoto
          name={card.fullName}
          photoUrl={card.photoUrl ?? undefined}
          size="lg"
          className="h-[26mm]! w-[21mm]! rounded-[1.5mm]! text-lg"
        />
        <div className="min-w-0 flex-1">
          <p className="truncate text-[10pt] font-bold leading-tight">{card.fullName}</p>
          <p className="truncate text-[8pt] leading-tight">{card.designation}</p>
          {card.department && <p className="truncate text-[7pt] leading-tight text-[#555]">{card.department}</p>}
          <p className="mt-[1.5mm] font-mono text-[7pt]">{card.employeeNumber}</p>
        </div>
        <div className="shrink-0">
          <QrCode value={card.qrPayload} size="24mm" label={`Check-in QR code for ${card.fullName}`} />
        </div>
      </div>
    </section>
  )
}
