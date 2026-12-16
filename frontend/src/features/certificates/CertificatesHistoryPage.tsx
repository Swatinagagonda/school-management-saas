import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Ban, Printer, Search } from 'lucide-react'
import { useId, useState } from 'react'
import {
  cancelCertificate, certificateTitle, fetchCertificatesPdf, fetchCertificates, KIND_LABELS, type Certificate, type CertificateFile, type CertificateKind,
} from '@/api/endpoints/certificates'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Alert } from '@/components/ui/Alert'
import { Badge } from '@/components/ui/Badge'
import { Button } from '@/components/ui/Button'
import { Card, CardBody } from '@/components/ui/Card'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { Modal } from '@/components/ui/Modal'
import { Pagination } from '@/components/ui/Pagination'
import { EmptyState, ErrorState, Skeleton } from '@/components/ui/States'
import { Table, TBody, Td, Th, THead, Tr } from '@/components/ui/Table'
import { useToast } from '@/components/ui/ToastProvider'
import { useAuth } from '@/features/auth/AuthProvider'
import { errorText } from '@/features/students/useStudentPdfs'
import { useDebounced } from '@/hooks/useDebounced'
import { cn } from '@/lib/cn'
import { CertificatePreview } from './CertificatePreview'

const day = (iso?: string | null) => (iso ? iso.split('-').reverse().join('-') : '')

/**
 * Certificates › History (owner, 2026-12-13, step C2): every certificate issued, newest first; search by name, serial
 * or award and by date; Reprint gives the same certificate; Cancel asks why, and the certificate stays listed with
 * its serial. Reprinting is a download, so a read-only school can still print.
 */
export function CertificatesHistoryPage() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const { can } = useAuth()
  const ids = { q: useId(), kind: useId(), from: useId(), to: useId(), why: useId() }
  const [q, setQ] = useState('')
  const [kind, setKind] = useState<CertificateKind | ''>('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [withCancelled, setWithCancelled] = useState(false)
  const [page, setPage] = useState(0)
  const [cancelling, setCancelling] = useState<Certificate | null>(null)
  const [why, setWhy] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [preview, setPreview] = useState<CertificateFile | null>(null)
  const search = useDebounced(q, 300)
  const filters = { q: search, kind, from, to, withCancelled, page, size: 25 }
  const list = useQuery({
    queryKey: ['certificates', 'history', filters],
    queryFn: () => fetchCertificates(filters),
    placeholderData: keepPreviousData,
  })
  const print = useMutation({
    mutationFn: (certs: Certificate[]) => fetchCertificatesPdf(certs.map((c) => c.id)),
    onSuccess: (file) => setPreview(file),
    onError: (err) => setError(errorText(err, 'The certificate could not be printed.')),
  })
  const cancel = useMutation({
    mutationFn: () => cancelCertificate(cancelling!.id, why.trim()),
    onSuccess: (c) => {
      setCancelling(null)
      setWhy('')
      void queryClient.invalidateQueries({ queryKey: ['certificates'] })
      toast.success(`${c.serial} is cancelled.`)
    },
    onError: (err) => setError(errorText(err, 'The certificate could not be cancelled.')),
  })
  const rows = list.data?.content ?? []
  const printable = rows.filter((c) => !c.cancelled)
  const reset = () => setPage(0)

  return (
    <PageContainer>
      <PageHeader title="Certificates issued" description="Every certificate, newest first. Reprint gives the same certificate, with its serial." />
      {error && <Alert tone="danger" className="mb-4">{error}</Alert>}
      <Card className="mb-4">
        <CardBody className="flex flex-wrap items-end gap-3">
          <label htmlFor={ids.q} className="min-w-56 flex-1 text-sm font-medium text-ink-800">
            Search
            <span className="relative mt-1 block">
              <Search className="absolute left-3 top-1/2 size-4 -translate-y-1/2 text-ink-400" aria-hidden="true" />
              <input id={ids.q} value={q} onChange={(e) => { setQ(e.target.value); reset() }}
                placeholder="Name, serial or award" className={cn(fieldStyles, 'pl-9')} />
            </span>
          </label>
          <label htmlFor={ids.kind} className="text-sm font-medium text-ink-800">
            Award
            <select id={ids.kind} value={kind} onChange={(e) => { setKind(e.target.value as CertificateKind | ''); reset() }}
              className={cn(fieldStyles, 'mt-1')}>
              <option value="">All awards</option>
              {(Object.keys(KIND_LABELS) as CertificateKind[]).map((k) => <option key={k} value={k}>{KIND_LABELS[k]}</option>)}
            </select>
          </label>
          <label htmlFor={ids.from} className="text-sm font-medium text-ink-800">
            Issued from
            <input id={ids.from} type="date" value={from} onChange={(e) => { setFrom(e.target.value); reset() }} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label htmlFor={ids.to} className="text-sm font-medium text-ink-800">
            to
            <input id={ids.to} type="date" value={to} onChange={(e) => { setTo(e.target.value); reset() }} className={cn(fieldStyles, 'mt-1')} />
          </label>
          <label className="flex h-10 items-center gap-2 text-sm text-ink-800">
            <input type="checkbox" checked={withCancelled} onChange={(e) => { setWithCancelled(e.target.checked); reset() }} />
            Show cancelled
          </label>
          {printable.length > 1 && (
            <Button variant="secondary" leftIcon={<Printer className="size-4" aria-hidden="true" />} isLoading={print.isPending}
              onClick={() => { setError(null); print.mutate(printable) }}>
              {`Print these ${printable.length}`}
            </Button>
          )}
        </CardBody>
      </Card>

      {list.isPending && <Skeleton className="h-64 w-full" />}
      {list.isError && <ErrorState message={errorText(list.error, 'The certificates could not be loaded.')} onRetry={() => void list.refetch()} />}
      {list.data && rows.length === 0 && (
        <EmptyState title="No certificates found" description="Issued certificates show here. Try another search or dates." />
      )}
      {rows.length > 0 && (
        <Card>
          <Table>
            <THead>
              <Th>Serial</Th>
              <Th>Student</Th>
              <Th>Class</Th>
              <Th>Certificate</Th>
              <Th>Issued</Th>
              <Th>Issued by</Th>
              <Th align="right">Actions</Th>
            </THead>
            <TBody>
              {rows.map((c) => (
                <Tr key={c.id} className={c.cancelled ? 'text-ink-500' : undefined}>
                  <Td className="whitespace-nowrap font-mono text-xs">{c.serial}</Td>
                  <Td className="whitespace-nowrap font-medium text-ink-900">{c.studentName}</Td>
                  <Td className="whitespace-nowrap">{c.className ?? ''}</Td>
                  <Td>
                    {certificateTitle(c.kind, c.title)}
                    {c.periodFrom && <span className="block text-xs text-ink-500">{day(c.periodFrom)} to {day(c.periodTo)}</span>}
                    {c.cancelled && (
                      <span className="mt-1 block">
                        <Badge tone="danger">Cancelled</Badge>
                        <span className="ml-1 text-xs">{c.cancelReason}</span>
                      </span>
                    )}
                  </Td>
                  <Td className="whitespace-nowrap">{day(c.issuedOn)}</Td>
                  <Td>{c.issuedBy}</Td>
                  <Td align="right">
                    {!c.cancelled && (
                      <span className="inline-flex gap-1">
                        <Button size="sm" variant="secondary" aria-label={`Reprint ${c.serial}`}
                          leftIcon={<Printer className="size-3.5" aria-hidden="true" />}
                          onClick={() => { setError(null); print.mutate([c]) }}>Reprint</Button>
                        {can('certificate:issue') && (
                          <Button size="sm" variant="dangerGhost" aria-label={`Cancel ${c.serial}`}
                            leftIcon={<Ban className="size-3.5" aria-hidden="true" />}
                            onClick={() => { setError(null); setWhy(''); setCancelling(c) }}>Cancel</Button>
                        )}
                      </span>
                    )}
                  </Td>
                </Tr>
              ))}
            </TBody>
          </Table>
          {list.data && list.data.totalPages > 1 && (
            <Pagination page={list.data.page} totalPages={list.data.totalPages} totalElements={list.data.totalElements}
              size={list.data.size} first={list.data.first} last={list.data.last} onChange={setPage} isFetching={list.isFetching} />
          )}
        </Card>
      )}

      <Modal open={cancelling !== null} onClose={() => setCancelling(null)}
        title={cancelling ? `Cancel ${cancelling.serial}?` : 'Cancel'}
        description={cancelling ? `${cancelling.title} for ${cancelling.studentName}. It stays in the list as cancelled, and can no longer be printed.` : undefined}
        footer={(
          <>
            <Button variant="secondary" onClick={() => setCancelling(null)}>Keep it</Button>
            <Button variant="danger" disabled={!why.trim()} isLoading={cancel.isPending} onClick={() => cancel.mutate()}>
              Cancel the certificate
            </Button>
          </>
        )}>
        <label htmlFor={ids.why} className="block text-sm font-medium text-ink-800">
          Why is it cancelled?
          <input id={ids.why} value={why} maxLength={300} onChange={(e) => setWhy(e.target.value)}
            placeholder="Printed with the wrong name" className={cn(fieldStyles, 'mt-1')} />
        </label>
      </Modal>
      <CertificatePreview file={preview} onClose={() => setPreview(null)} />
    </PageContainer>
  )
}
