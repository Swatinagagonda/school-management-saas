/**
 * The main page's contact settings, in one place (owner, 2026-11-09).
 *
 * VITE_WHATSAPP_NUMBER: the WhatsApp number with country code and digits only,
 * e.g. 919876543210. Empty (the default) hides the WhatsApp button.
 * VITE_DEMO_VIDEO_URL: the demo video's address once it is recorded. Empty
 * shows "Video coming soon".
 */
function digits(value: string | undefined): string {
  return (value ?? '').replace(/\D/g, '')
}

export const CONTACT_WHATSAPP: string = digits(import.meta.env.VITE_WHATSAPP_NUMBER as string | undefined)

export const DEMO_VIDEO_URL: string = ((import.meta.env.VITE_DEMO_VIDEO_URL as string | undefined) ?? '').trim()
