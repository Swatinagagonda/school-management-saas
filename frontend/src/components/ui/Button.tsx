import { Check, Loader2 } from 'lucide-react'
import type { ButtonHTMLAttributes, ReactNode } from 'react'
import { cn } from '@/lib/cn'

/**
 * The button hierarchy, most to least emphatic:
 *
 * - `primary`   -- the one main action on a screen or in a dialog.
 * - `secondary` -- an alternative next to it (Cancel, Export, Edit).
 * - `tertiary`  -- a low-emphasis action in brand colour, for inline links
 *                  that must behave as buttons ("Add guardian", "Set up").
 * - `ghost`     -- a quiet neutral action in toolbars and list rows.
 * - `danger`    -- destroys or revokes something. Pair with a confirmation.
 * - `success`   -- completes a positive, committing flow (Record payment,
 *                  Publish). Used sparingly, so it keeps its meaning.
 */
/**
 * `danger` is the red button for confirming a destructive act; `dangerOutline`
 * and `dangerGhost` are the quieter red buttons that start one (Delete,
 * Remove, Archive, Unlink), so they never look like an ordinary action.
 */
export type ButtonVariant = 'primary' | 'secondary' | 'tertiary' | 'ghost' | 'danger' | 'dangerOutline' | 'dangerGhost' | 'success'
export type ButtonSize = 'sm' | 'md' | 'lg'

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant
  size?: ButtonSize
  isLoading?: boolean
  leftIcon?: ReactNode
  rightIcon?: ReactNode
  fullWidth?: boolean
  /**
   * Just saved: the button turns green with a check and says "Saved" (or
   * savedLabel), and a screen reader hears it. Set it with useSaved().
   */
  saved?: boolean
  savedLabel?: string
}

const VARIANTS: Record<ButtonVariant, string> = {
  primary:
    'bg-brand-600 text-white hover:bg-brand-700 active:bg-brand-800 ' +
    'shadow-[inset_0_1px_0_0_rgb(255_255_255/0.12),0_1px_2px_0_rgb(15_23_42/0.08)]',
  secondary:
    'bg-white text-ink-800 border border-ink-200 shadow-xs hover:bg-ink-50 hover:border-ink-300 active:bg-ink-100',
  tertiary: 'bg-transparent text-brand-700 hover:bg-brand-50 active:bg-brand-100',
  ghost: 'bg-transparent text-ink-600 hover:bg-ink-100 hover:text-ink-900 active:bg-ink-200',
  danger:
    'bg-danger-600 text-white hover:bg-danger-700 active:bg-danger-700 ' +
    'shadow-[inset_0_1px_0_0_rgb(255_255_255/0.12),0_1px_2px_0_rgb(15_23_42/0.08)]',
  dangerOutline:
    'bg-white text-danger-700 border border-danger-200 shadow-xs hover:bg-danger-50 hover:border-danger-500/50 active:bg-danger-100',
  dangerGhost: 'bg-transparent text-danger-600 hover:bg-danger-50 hover:text-danger-700 active:bg-danger-100',
  success:
    // success-700, not 600: white text on 600 is below 4.5:1.
    'bg-success-700 text-white hover:bg-emerald-800 active:bg-emerald-900 ' +
    'shadow-[inset_0_1px_0_0_rgb(255_255_255/0.12),0_1px_2px_0_rgb(15_23_42/0.08)]',
}

/** Just saved: green, whatever the button usually looks like. */
const SAVED: Record<ButtonVariant, string> = {
  primary: VARIANTS.success,
  success: VARIANTS.success,
  danger: VARIANTS.success,
  secondary: 'bg-success-50 text-success-700 border border-success-200 shadow-xs',
  dangerOutline: 'bg-success-50 text-success-700 border border-success-200 shadow-xs',
  tertiary: 'bg-transparent text-success-700',
  ghost: 'bg-transparent text-success-700',
  dangerGhost: 'bg-transparent text-success-700',
}

const SIZES: Record<ButtonSize, string> = {
  // min-h-9/10/11 keeps every button a comfortable touch target on a phone,
  // which matters for the attendance and fee-collection screens.
  sm: 'text-sm px-3 py-1.5 gap-1.5 min-h-9',
  md: 'text-sm px-4 py-2 gap-2 min-h-10',
  lg: 'text-[15px] px-5 py-2.5 gap-2 min-h-11',
}

export function Button({
  variant = 'primary',
  size = 'md',
  isLoading = false,
  leftIcon,
  rightIcon,
  fullWidth = false,
  saved,
  savedLabel = 'Saved',
  disabled,
  className,
  children,
  type = 'button',
  ...rest
}: ButtonProps) {
  const showSaved = saved === true && !isLoading
  // Not clickable while it says "Saved": a quick second click cannot save twice.
  const isDisabled = disabled || isLoading || showSaved

  return (
    <>
    <button
      type={type}
      disabled={isDisabled}
      // Tells assistive technology the control is busy, not merely disabled.
      aria-busy={isLoading || undefined}
      className={cn(
        'inline-flex select-none items-center justify-center whitespace-nowrap rounded-lg font-medium',
        'transition-[background-color,border-color,color,box-shadow,transform] duration-150',
        'active:translate-y-px',
        'disabled:cursor-not-allowed disabled:opacity-50 disabled:pointer-events-none',
        // Saved stays fully visible even when the button is disabled afterwards (nothing left to save).
        showSaved ? `${SAVED[variant]} disabled:opacity-100` : VARIANTS[variant],
        SIZES[size],
        fullWidth && 'w-full',
        className,
      )}
      {...rest}
    >
      {isLoading ? (
        <Loader2 className="size-4 animate-spin" aria-hidden="true" />
      ) : showSaved ? (
        <Check className="size-4" aria-hidden="true" />
      ) : (
        leftIcon
      )}
      {showSaved ? savedLabel : children}
      {!isLoading && !showSaved && rightIcon}
    </button>
    {/* For a save button only: announced when it changes, so present from the start. Takes no space. */}
    {saved !== undefined && <span className="sr-only" role="status" aria-live="polite">{showSaved ? savedLabel : ''}</span>}
    </>
  )
}
