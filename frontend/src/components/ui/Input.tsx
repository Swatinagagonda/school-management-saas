import { useId, type InputHTMLAttributes, type ReactNode, type Ref } from 'react'
import { cn } from '@/lib/cn'

interface InputProps extends Omit<InputHTMLAttributes<HTMLInputElement>, 'id'> {
  /**
   * React 19 passes ref as an ordinary prop to function components, so no
   * forwardRef wrapper is needed. Declared explicitly because
   * InputHTMLAttributes does not include it, and React Hook Form's
   * register() supplies one.
   */
  ref?: Ref<HTMLInputElement>
  label: string
  /** Validation message. Its presence switches the field into the error state. */
  error?: string
  hint?: string
  leftIcon?: ReactNode
  /** Visually hides the label while keeping it available to screen readers. */
  hideLabel?: boolean
}

/**
 * Text input with a label, hint and error message.
 *
 * The label is always rendered and always associated with the input via a
 * generated id -- a placeholder is not a label, and disappears the moment
 * someone starts typing.
 *
 * The error is wired with aria-describedby and aria-invalid so screen readers
 * announce it, and is shown next to the field rather than only as a toast.
 */
export function Input({
  label,
  error,
  hint,
  leftIcon,
  hideLabel = false,
  className,
  required,
  ref,
  ...rest
}: InputProps) {
  const id = useId()
  const errorId = `${id}-error`
  const hintId = `${id}-hint`

  const describedBy = [error ? errorId : null, hint ? hintId : null]
    .filter(Boolean)
    .join(' ')

  return (
    <div className="w-full">
      <label
        htmlFor={id}
        className={cn(
          'block text-sm font-medium text-ink-700 mb-1.5',
          hideLabel && 'sr-only',
        )}
      >
        {label}
        {required && (
          <span className="text-danger-600 ml-0.5" aria-hidden="true">
            *
          </span>
        )}
      </label>

      <div className="relative">
        {leftIcon && (
          <span
            className="absolute left-3 top-1/2 -translate-y-1/2 text-ink-400 pointer-events-none"
            aria-hidden="true"
          >
            {leftIcon}
          </span>
        )}
        <input
          id={id}
          ref={ref}
          required={required}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy || undefined}
          className={cn(
            'w-full rounded-md border bg-white text-ink-900 placeholder:text-ink-400',
            'px-3 py-2 min-h-10 text-sm transition-colors',
            'disabled:bg-ink-100 disabled:text-ink-500 disabled:cursor-not-allowed',
            leftIcon && 'pl-9',
            // Recolours the global focus ring (index.css) to red for an
            // invalid field; the ring itself comes from there.
            error
              ? 'border-danger-500 focus-visible:ring-danger-500'
              : 'border-ink-300 hover:border-ink-400',
            className,
          )}
          {...rest}
        />
      </div>

      {hint && !error && (
        <p id={hintId} className="mt-1.5 text-xs text-ink-500">
          {hint}
        </p>
      )}
      {error && (
        <p id={errorId} role="alert" className="mt-1.5 text-xs text-danger-600">
          {error}
        </p>
      )}
    </div>
  )
}
