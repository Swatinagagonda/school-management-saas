import { Eye, EyeOff } from 'lucide-react'
import { useState, type InputHTMLAttributes } from 'react'
import { cn } from '@/lib/cn'

/**
 * A plain password-style box with an eye to show or hide what was typed (owner, 2026-12-07), for the few screens
 * that build their own label (payment gateway keys, the AI key).
 */
export function SecretInput({ className, ...rest }: Omit<InputHTMLAttributes<HTMLInputElement>, 'type'>) {
  const [visible, setVisible] = useState(false)
  return (
    <span className="relative block">
      <input {...rest} type={visible ? 'text' : 'password'} className={cn(className, 'pr-11')} />
      <button type="button" onClick={() => setVisible((v) => !v)} disabled={rest.disabled}
        aria-label={visible ? 'Hide what was typed' : 'Show what was typed'}
        className="absolute inset-y-0 right-0 flex w-10 items-center justify-center text-ink-500 hover:text-ink-800 disabled:opacity-50">
        {visible ? <EyeOff className="size-4" aria-hidden="true" /> : <Eye className="size-4" aria-hidden="true" />}
      </button>
    </span>
  )
}
