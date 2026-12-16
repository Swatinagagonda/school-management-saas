import { Download, Printer } from 'lucide-react'
import { useEffect, useMemo } from 'react'
import type { LetterFile } from '@/api/endpoints/hiring'
import { saveBlob } from '@/api/endpoints/reports'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { printPdf } from '@/lib/printPdf'

/** A hiring letter to look at before printing: the PDF itself, then Print or Download (as for certificates). */
export function LetterPreview({ file, onClose }: { file: LetterFile | null; onClose: () => void }) {
  const url = useMemo(() => (file ? URL.createObjectURL(file.blob) : null), [file])
  useEffect(() => () => {
    if (url) URL.revokeObjectURL(url)
  }, [url])

  return (
    <Modal open={Boolean(file)} onClose={onClose} size="xl" title="Check before printing"
      description="This is the letter as it will print. Print it, or save it as a PDF."
      footer={(
        <>
          <Button variant="secondary" leftIcon={<Download className="size-4" aria-hidden="true" />}
            onClick={() => { if (file) saveBlob(file.blob, file.fileName) }}>Download</Button>
          <Button leftIcon={<Printer className="size-4" aria-hidden="true" />}
            onClick={() => { if (file) printPdf(file.blob) }}>Print</Button>
        </>
      )}>
      {url && (
        <iframe title="Letter preview" src={`${url}#toolbar=0&navpanes=0&view=Fit`}
          className="aspect-[210/297] max-h-[72dvh] w-full rounded-lg border border-ink-200 bg-white" />
      )}
    </Modal>
  )
}
