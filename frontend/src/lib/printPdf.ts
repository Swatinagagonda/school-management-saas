/**
 * Prints a PDF at its true size, with the browser's own print window.
 *
 * The PDF is loaded into a hidden frame and that frame is printed, so the
 * page behind is not. Where a browser cannot print a frame (some phones),
 * the PDF opens in a new tab to print from there.
 */
export function printPdf(blob: Blob): void {
  const url = URL.createObjectURL(new Blob([blob], { type: 'application/pdf' }))
  const frame = document.createElement('iframe')
  frame.setAttribute('aria-hidden', 'true')
  frame.tabIndex = -1
  frame.style.position = 'fixed'
  frame.style.width = '0'
  frame.style.height = '0'
  frame.style.border = '0'
  frame.style.visibility = 'hidden'
  frame.dataset.printPdf = 'true'
  frame.onload = () => {
    try {
      frame.contentWindow?.focus()
      frame.contentWindow?.print()
    } catch {
      window.open(url, '_blank', 'noopener')
    }
    // Long enough for the print window to have read it.
    window.setTimeout(() => {
      frame.remove()
      URL.revokeObjectURL(url)
    }, 60_000)
  }
  frame.src = url
  document.body.appendChild(frame)
}
