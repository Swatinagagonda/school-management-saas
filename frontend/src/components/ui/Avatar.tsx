import { cn } from '@/lib/cn'

const SIZES = {
  sm: 'size-8 text-xs',
  md: 'size-9 text-sm',
  lg: 'size-12 text-base',
}

function initials(name: string) {
  const parts = name.trim().split(/\s+/).filter(Boolean)
  const first = parts[0]?.[0] ?? ''
  const last = parts.length > 1 ? (parts[parts.length - 1]?.[0] ?? '') : ''
  return (first + last).toUpperCase() || '?'
}

/** A person's initials in a brand-tinted circle. Decorative: the name is always shown beside it. */
export function Avatar({
  name,
  size = 'md',
  className,
  tone = 'brand',
}: {
  name: string
  size?: keyof typeof SIZES
  className?: string
  tone?: 'brand' | 'light'
}) {
  return (
    <span
      aria-hidden="true"
      className={cn(
        'inline-flex shrink-0 select-none items-center justify-center rounded-full font-semibold',
        tone === 'brand'
          ? 'bg-linear-to-br from-brand-500 to-brand-700 text-white'
          : 'bg-white/15 text-white ring-1 ring-white/25',
        SIZES[size],
        className,
      )}
    >
      {initials(name)}
    </span>
  )
}
