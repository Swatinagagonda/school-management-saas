import QRCode from 'qrcode'
import { useMemo } from 'react'

/**
 * A QR code drawn as SVG: sharp at any size, on screen and on a printed card.
 *
 * Built synchronously from the text, so it renders in the same pass as the
 * rest of the card -- no flash of an empty square, and nothing to wait for
 * before printing.
 */
export function QrCode({ value, size = 160, label }: { value: string; size?: number | string; label: string }) {
  const { path, count } = useMemo(() => {
    const qr = QRCode.create(value, { errorCorrectionLevel: 'M' })
    const n = qr.modules.size
    let d = ''
    for (let row = 0; row < n; row++) {
      for (let col = 0; col < n; col++) {
        if (qr.modules.get(row, col)) d += `M${col + 4} ${row + 4}h1v1h-1z`
      }
    }
    // Four modules of quiet zone on every side, which scanners need.
    return { path: d, count: n + 8 }
  }, [value])

  return (
    <svg
      role="img"
      aria-label={label}
      viewBox={`0 0 ${count} ${count}`}
      width={size}
      height={size}
      shapeRendering="crispEdges"
      className="bg-white"
    >
      <rect width={count} height={count} fill="#fff" />
      <path d={path} fill="#000" />
    </svg>
  )
}
