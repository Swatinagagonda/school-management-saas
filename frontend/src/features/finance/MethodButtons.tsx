import type { PaymentMethod } from '@/api/types'
import { cn } from '@/lib/cn'
import { PAYMENT_METHODS } from './paymentMethods'

/**
 * "Paid by" as one tap (owner, 2026-12-11: "make it easy input"): a row of buttons, not a drop-down.
 */
export function MethodButtons({ value, onChange }: { value: PaymentMethod; onChange: (method: PaymentMethod) => void }) {
  return (
    <div className="space-y-1.5">
      <p id="paid-by-label" className="block text-sm font-medium text-ink-700">Paid by</p>
      <div role="radiogroup" aria-labelledby="paid-by-label" className="flex flex-wrap gap-2">
        {PAYMENT_METHODS.map((m) => (
          <button
            key={m.value}
            type="button"
            role="radio"
            aria-checked={value === m.value}
            onClick={() => onChange(m.value)}
            className={cn(
              'rounded-lg border px-3 py-2 text-sm font-medium transition-colors',
              value === m.value
                ? 'border-brand-600 bg-brand-600 text-white'
                : 'border-ink-200 bg-white text-ink-800 hover:bg-ink-50',
            )}
          >
            {m.label}
          </button>
        ))}
      </div>
    </div>
  )
}
