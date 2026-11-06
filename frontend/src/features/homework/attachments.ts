/**
 * Homework attachments, before they are sent (owner, 2026-11-06): up to three PDFs or photos, 5 MB each.
 * A large photo is shrunk on the phone to at most 1600 px on its longer side, as a JPEG, so a class's
 * parents do not each download a 6 MB picture. The server checks the real type again from the file itself.
 */

export const MAX_FILES = 3
export const MAX_FILE_BYTES = 5 * 1024 * 1024
export const MAX_SIDE = 1600

const ALLOWED = ['application/pdf', 'image/jpeg', 'image/png', 'image/webp']

/** What the file picker offers. */
export const ACCEPT = '.pdf,application/pdf,image/jpeg,image/png,image/webp'

/** A file ready to send: the bytes and the name it keeps. */
export interface ReadyFile {
  blob: Blob
  name: string
}

/** Why a chosen file cannot be attached, or null when it can. */
export function refuseReason(file: { type: string; size: number }): string | null {
  if (!ALLOWED.includes(file.type)) return 'Only a PDF or a photo (JPEG, PNG or WebP) can be attached.'
  if (file.size > MAX_FILE_BYTES) return 'Each attachment must be 5 MB or less.'
  return null
}

/** A photo larger than 1600 px is redrawn smaller as a JPEG; a PDF, or a small photo, is sent as it is. */
export async function prepare(file: File): Promise<ReadyFile> {
  if (!file.type.startsWith('image/')) return { blob: file, name: file.name }
  let bitmap: ImageBitmap
  try {
    bitmap = await createImageBitmap(file)
  } catch {
    // The browser cannot read it (an unusual photo format): send it, and let the server's check decide.
    return { blob: file, name: file.name }
  }
  const longer = Math.max(bitmap.width, bitmap.height)
  if (longer <= MAX_SIDE && file.size <= 1024 * 1024) {
    bitmap.close()
    return { blob: file, name: file.name }
  }
  const scale = Math.min(1, MAX_SIDE / longer)
  const canvas = document.createElement('canvas')
  canvas.width = Math.round(bitmap.width * scale)
  canvas.height = Math.round(bitmap.height * scale)
  const context = canvas.getContext('2d')
  if (!context) {
    bitmap.close()
    return { blob: file, name: file.name }
  }
  // White under a transparent PNG, or it turns black as a JPEG.
  context.fillStyle = '#ffffff'
  context.fillRect(0, 0, canvas.width, canvas.height)
  context.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
  bitmap.close()
  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.85))
  if (!blob) return { blob: file, name: file.name }
  return { blob, name: file.name.replace(/\.[^.]+$/, '') + '.jpg' }
}

/** "1.2 MB", "340 KB". */
export function showSize(bytes: number): string {
  return bytes >= 1024 * 1024 ? `${(bytes / (1024 * 1024)).toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`
}
