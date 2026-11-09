import { CONTACT_WHATSAPP } from './contactSettings'

/**
 * A floating WhatsApp button (owner, 2026-11-09). Hidden until a real number
 * is set in one place (VITE_WHATSAPP_NUMBER, see contactSettings.ts). It sits
 * above the phone's bottom bar and never covers the footer's corner.
 */
export function WhatsAppButton() {
  if (!CONTACT_WHATSAPP) return null
  const text = encodeURIComponent('Hello, I would like to know about EasyFlowSchool.')
  return (
    <a
      href={`https://wa.me/${CONTACT_WHATSAPP}?text=${text}`}
      target="_blank"
      rel="noopener noreferrer"
      aria-label="Chat with us on WhatsApp"
      className="fixed bottom-24 right-4 z-40 flex size-14 items-center justify-center rounded-full bg-[#25D366] text-white shadow-lg transition-transform hover:scale-105 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#128C7E] sm:right-6"
    >
      <svg viewBox="0 0 32 32" className="size-7" aria-hidden="true" fill="currentColor">
        <path d="M16 3C8.8 3 3 8.7 3 15.8c0 2.5.7 4.9 2 7L3 29l6.4-2c2 1.1 4.3 1.7 6.6 1.7 7.2 0 13-5.7 13-12.8S23.2 3 16 3zm0 23.4c-2.1 0-4.1-.6-5.9-1.7l-.4-.3-3.8 1.2 1.2-3.7-.3-.4a10.4 10.4 0 0 1-1.7-5.7C5.1 10 10 5.3 16 5.3S26.9 10 26.9 15.8 22 26.4 16 26.4zm6-7.9c-.3-.2-1.9-.9-2.2-1s-.5-.2-.7.2-.8 1-1 1.2-.4.2-.7.1a8.6 8.6 0 0 1-4.3-3.7c-.3-.6.3-.5.9-1.6.1-.2 0-.4 0-.5l-1-2.4c-.3-.6-.5-.5-.7-.5h-.6c-.2 0-.6.1-.9.4s-1.1 1.1-1.1 2.7 1.2 3.1 1.3 3.3 2.3 3.5 5.6 4.9c2.1.9 2.9.9 3.9.8.6-.1 1.9-.8 2.2-1.5s.3-1.4.2-1.5-.3-.2-.6-.3z" />
      </svg>
    </a>
  )
}
