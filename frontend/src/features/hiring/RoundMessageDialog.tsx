import { Check, Copy, Mail, MessageCircle } from 'lucide-react'
import { useId, useState } from 'react'
import type { Candidate, Round } from '@/api/endpoints/hiring'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { fieldStyles } from '@/components/ui/fieldStyles'
import { useAuth } from '@/features/auth/AuthProvider'
import { cn } from '@/lib/cn'
import { roundMessage, whatsappNumber } from './hiringShared'

/**
 * A ready-to-send message about one round (owner, 2026-12-16): filled in from the round's own name and result, the
 * post and the school, and changeable before it goes. Copy it, or open it in WhatsApp on this device; the app sends
 * nothing itself, so there is no cost and no outside service.
 */
export function RoundMessageDialog({ candidate, round, onClose }: { candidate: Candidate; round: Round; onClose: () => void }) {
  const { user } = useAuth()
  const id = useId()
  const [text, setText] = useState(() => roundMessage(round, candidate, user?.schoolName ?? 'the school'))
  const [copied, setCopied] = useState(false)
  const whatsapp = `https://wa.me/${whatsappNumber(candidate.phone)}?text=${encodeURIComponent(text)}`
  const subject = `${round.roundName}: ${candidate.appliedFor}`
  const email = candidate.email ? `mailto:${candidate.email}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(text)}` : null

  return (
    <Modal open onClose={onClose} size="md" title={`Message to ${candidate.fullName}`}
      description={`About the ${round.roundName}. Change it if you like, then copy it, or open it in email or WhatsApp. Nothing is sent by the app.`}
      footer={(
        <>
          <Button variant="secondary" leftIcon={copied ? <Check className="size-4" aria-hidden="true" /> : <Copy className="size-4" aria-hidden="true" />}
            onClick={() => {
              void navigator.clipboard?.writeText(text).then(() => setCopied(true), () => setCopied(false))
            }}>
            {copied ? 'Copied' : 'Copy'}
          </Button>
          {email && (
            <a href={email}
              className="inline-flex items-center gap-2 rounded-lg bg-brand-600 px-4 py-2 text-sm font-medium text-white hover:bg-brand-700">
              <Mail className="size-4" aria-hidden="true" /> Open in email
            </a>
          )}
          <a href={whatsapp} target="_blank" rel="noopener noreferrer"
            className="inline-flex items-center gap-2 rounded-lg bg-success-600 px-4 py-2 text-sm font-medium text-white hover:bg-success-700">
            <MessageCircle className="size-4" aria-hidden="true" /> Open in WhatsApp
          </a>
        </>
      )}>
      <label htmlFor={id} className="block text-sm font-medium text-ink-800">Message
        <textarea id={id} value={text} rows={7} maxLength={1000} onChange={(e) => { setText(e.target.value); setCopied(false) }}
          className={cn(fieldStyles, 'mt-1 h-auto py-2')} />
      </label>
      <p className="mt-2 text-xs text-ink-500">To {candidate.email ? `${candidate.email} or ` : ''}{candidate.phone}. Marks and interview notes are never included.</p>
    </Modal>
  )
}
