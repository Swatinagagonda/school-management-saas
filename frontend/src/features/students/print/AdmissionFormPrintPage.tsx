import { useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router-dom'
import { fetchAdmissionForm } from '@/api/endpoints/students'
import type { AdmissionFormPrint, Gender, Relationship } from '@/api/types'
import { PersonPhoto } from '@/components/ui/PersonPhoto'
import { LetterheadBlock, Paper, PrintShell } from '@/features/finance/print/PrintShell'
import { AdmissionReceiptButton } from '../AdmissionReceipt'
import { DocumentsProofButton } from '../DocumentsProofButton'
import { printDate } from '@/features/finance/print/format'
import { sectionLabel } from '@/lib/sectionLabel'

const GENDER: Record<Gender, string> = { FEMALE: 'Female', MALE: 'Male', OTHER: 'Other' }

const RELATIONSHIP: Record<Relationship, string> = {
  FATHER: 'Father', MOTHER: 'Mother', GUARDIAN: 'Guardian', GRANDPARENT: 'Grandparent', SIBLING: 'Sibling', OTHER: 'Other',
}

/**
 * A student's admission form on one A4 page, in the same print style as the
 * receipts: the school's header, the child as admitted, this session's class,
 * the parents, and a declaration with signature lines for the file.
 */
export function AdmissionFormPrintPage() {
  const { id = '' } = useParams()
  const query = useQuery({
    queryKey: ['students', 'admission-form', id],
    queryFn: () => fetchAdmissionForm(id),
    enabled: Boolean(id),
  })

  return (
    <PrintShell
      title={query.data ? `Admission form · ${query.data.student.fullName}` : 'Admission form'}
      isLoading={query.isPending}
      error={query.error}
      actions={
        query.data && (
          <>
            <AdmissionReceiptButton studentId={id} name={query.data.student.fullName} size="sm" />
            <DocumentsProofButton studentId={id} name={query.data.student.fullName} size="sm" />
          </>
        )
      }
    >
      {query.data && (
        <Paper className="w-full max-w-[210mm]">
          <AdmissionForm data={query.data} />
        </Paper>
      )}
    </PrintShell>
  )
}

function AdmissionForm({ data }: { data: AdmissionFormPrint }) {
  const { student, letterhead } = data
  const placement = data.className
    ? [data.className, data.sectionName && sectionLabel(data.sectionName)].filter(Boolean).join(', ')
    : 'Not yet placed'

  return (
    <section className="px-8 py-6 text-[12px] leading-snug" aria-label={`Admission form for ${student.fullName}`}>
      <header className="flex flex-wrap items-start justify-between gap-3 border-b-2 border-[#111] pb-3">
        <LetterheadBlock school={letterhead} />
        <div className="text-right">
          <p className="text-base font-bold">Admission form</p>
          <p className="text-[11px] text-[#444]">Admission no. <strong className="text-[#111]">{student.admissionNumber}</strong></p>
        </div>
      </header>

      <div className="mt-4 flex gap-6">
        <div className="min-w-0 flex-1">
          <Heading>The student</Heading>
          <dl className="grid grid-cols-2 gap-x-6 gap-y-1.5 sm:grid-cols-3">
            <Field label="Full name" value={student.fullName} strong />
            <Field label="Date of birth" value={printDate(student.dateOfBirth)} />
            <Field label="Gender" value={GENDER[student.gender]} />
            <Field label="Blood group" value={student.bloodGroup} />
            <Field label="Nationality" value={student.nationality} />
            <Field label="Religion" value={student.religion} />
            <Field label="Admission date" value={printDate(student.admissionDate)} />
            <Field label="Previous school" value={student.previousSchool} wide />
          </dl>
        </div>
        {/* A passport photo's proportions; an empty box to paste one in when there is none. */}
        <div className="shrink-0">
          {student.photoUrl ? (
            <PersonPhoto
              name={student.fullName}
              photoUrl={student.photoUrl}
              size="lg"
              className="h-[40mm]! w-[32mm]! rounded-none! border border-[#111] text-2xl"
            />
          ) : (
            <div className="flex h-[40mm] w-[32mm] items-center justify-center border border-dashed border-[#777] text-center text-[10px] text-[#777]">
              Paste a passport photo
            </div>
          )}
        </div>
      </div>

      <Heading>Class this session</Heading>
      <dl className="grid grid-cols-2 gap-x-6 gap-y-1.5 sm:grid-cols-3">
        <Field label="Session" value={data.sessionName} />
        <Field label="Class" value={placement} strong />
        <Field label="Roll no." value={data.rollNumber} />
      </dl>

      <Heading>Address and contact</Heading>
      <dl className="grid grid-cols-2 gap-x-6 gap-y-1.5 sm:grid-cols-3">
        <Field label="Address" value={[student.address, student.city].filter(Boolean).join(', ')} wide />
        <Field label="Phone" value={student.phone} />
        <Field label="Email" value={student.email} />
      </dl>

      <Heading>Parents and guardians</Heading>
      {student.guardians.length === 0 ? (
        <p className="text-[#444]">None on record.</p>
      ) : (
        <table className="w-full border-collapse text-left">
          <thead>
            <tr className="border-y border-[#111]">
              <th className="py-1 pr-2 font-semibold">Relationship</th>
              <th className="py-1 pr-2 font-semibold">Name</th>
              <th className="py-1 pr-2 font-semibold">Phone</th>
              <th className="py-1 pr-2 font-semibold">Occupation</th>
              <th className="py-1 font-semibold">Notes</th>
            </tr>
          </thead>
          <tbody>
            {student.guardians.map((g) => (
              <tr key={g.id} className="border-b border-[#ddd] align-top">
                <td className="py-1 pr-2">{RELATIONSHIP[g.relationship]}</td>
                <td className="py-1 pr-2 font-medium">{g.fullName}</td>
                <td className="py-1 pr-2 tabular-nums">{g.phone}</td>
                <td className="py-1 pr-2">{g.occupation || '—'}</td>
                <td className="py-1">
                  {[g.primary && 'Primary contact', g.emergencyContact && 'Emergency contact', g.canPickup && 'May collect']
                    .filter(Boolean).join(', ') || '—'}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      <Heading>Declaration</Heading>
      <p>
        I declare that the information given above is correct to the best of my knowledge, and I agree to
        follow the rules of the school. I will tell the school office if any of it changes.
      </p>

      <footer className="mt-12 grid grid-cols-3 gap-6 text-center text-[11px]">
        <p className="border-t border-[#111] pt-1">Signature of parent or guardian</p>
        <p className="border-t border-[#111] pt-1">Signature of the principal</p>
        <p className="border-t border-[#111] pt-1">Date</p>
      </footer>
    </section>
  )
}

function Heading({ children }: { children: string }) {
  return <h2 className="mb-1.5 mt-4 text-[11px] font-bold uppercase tracking-wider text-[#333]">{children}</h2>
}

/** A labelled value; a dash when there is none, so a blank on paper is never a gap in the record. */
function Field({ label, value, strong = false, wide = false }: {
  label: string
  value: string | null | undefined
  strong?: boolean
  wide?: boolean
}) {
  return (
    <div className={wide ? 'col-span-2' : undefined}>
      <dt className="text-[10px] uppercase tracking-wide text-[#555]">{label}</dt>
      <dd className={strong ? 'font-bold' : undefined}>{value || '—'}</dd>
    </div>
  )
}
