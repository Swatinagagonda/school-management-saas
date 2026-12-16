import { Download, Printer } from 'lucide-react'
import { useEffect, useMemo } from 'react'
import type { CertificateFile } from '@/api/endpoints/certificates'
import { saveBlob } from '@/api/endpoints/reports'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { printPdf } from '@/lib/printPdf'

/**
 * The certificates to look at before printing (owner, 2026-12-16): the PDF itself, then Print (the browser's print
 * window, at true size) or Download. Nothing is issued or changed here.
 */
export function CertificatePreview({ file, onClose }: { file: CertificateFile | null; onClose: () => void }) {
  const url = useMemo(() => (file ? URL.createObjectURL(file.blob) : null), [file])
  useEffect(() => () => {
    if (url) URL.revokeObjectURL(url)
  }, [url])

  return (
    <Modal open={Boolean(file)} onClose={onClose} size="xl" title="Check before printing"
      description="This is the certificate as it will print. Print it, or save it as a PDF."
      footer={(
        <>
          <Button variant="secondary" leftIcon={<Download className="size-4" aria-hidden="true" />}
            onClick={() => { if (file) saveBlob(file.blob, file.fileName) }}>Download</Button>
          <Button leftIcon={<Printer className="size-4" aria-hidden="true" />}
            onClick={() => { if (file) printPdf(file.blob) }}>Print</Button>
        </>
      )}>
      {/* The whole page, fitted, without the viewer's own page list and toolbar: Print and Download are below. */}
      {url && (
        <iframe title="Certificate preview" src={`${url}#toolbar=0&navpanes=0&view=Fit`}
          className="aspect-[297/210] max-h-[70dvh] w-full rounded-lg border border-ink-200 bg-white" />
      )}
    </Modal>
  )
}
