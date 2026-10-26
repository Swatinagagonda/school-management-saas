import { srcSetOf, type Shot } from './media'

/**
 * Device frames for the homepage's screenshots, drawn in CSS so they cost no
 * download. Only ever around a captured picture, never around live UI: the
 * frame says "this is a screen", so it must hold one.
 *
 * Every frame carries a visible "Sample data" label -- in a browser's title
 * bar, under a phone -- because the pictures are of a made-up school. It sits
 * beside the picture, not on it, so it never hides part of a screen.
 */

export function SampleLabel({ className = '' }: { className?: string }) {
  return (
    <span className={`shrink-0 rounded-full bg-amber-100 px-2 py-0.5 text-[11px] font-semibold text-amber-900 ring-1 ring-amber-300 ${className}`}>
      Sample data
    </span>
  )
}

/** A laptop-style browser window. `eager` for the one picture above the fold. */
export function BrowserFrame({ shot, eager = false, address = 'easyflowschool.in' }: { shot: Shot; eager?: boolean; address?: string }) {
  return (
    <figure className="min-w-0">
      <div className="overflow-hidden rounded-xl bg-white shadow-[0_24px_60px_-20px_rgb(15_23_42/0.35)] ring-1 ring-ink-900/10">
        <div className="flex items-center gap-2 border-b border-ink-200 bg-ink-50 px-3 py-2">
          <span className="size-2.5 rounded-full bg-[#f87171]" aria-hidden="true" />
          <span className="size-2.5 rounded-full bg-[#fbbf24]" aria-hidden="true" />
          <span className="size-2.5 rounded-full bg-[#34d399]" aria-hidden="true" />
          <span className="ml-2 hidden min-w-0 flex-1 truncate rounded-md bg-white px-2 py-0.5 text-[11px] text-ink-500 ring-1 ring-ink-200 sm:block">
            <span aria-hidden="true">{address}</span>
          </span>
          <SampleLabel className="ml-auto" />
        </div>
        <div>
          <img
            src={shot.src}
            srcSet={srcSetOf(shot)}
            sizes="(min-width: 1024px) 560px, 92vw"
            alt={shot.alt}
            width={shot.width}
            height={shot.height}
            loading={eager ? 'eager' : 'lazy'}
            fetchPriority={eager ? 'high' : 'auto'}
            decoding="async"
            className="block h-auto w-full"
          />
        </div>
      </div>
      {shot.caption && <figcaption className="mt-3 text-sm text-ink-600">{shot.caption}</figcaption>}
    </figure>
  )
}

/** A phone, at a real phone's proportions so the bezel never crops the picture. */
export function PhoneFrame({ shot }: { shot: Shot }) {
  return (
    <figure className="mx-auto w-full max-w-[15rem]">
      <div data-fixed-colors className="rounded-[2.2rem] bg-ink-950 p-2 shadow-[0_24px_50px_-18px_rgb(15_23_42/0.5)] ring-1 ring-ink-900/20">
        <div className="relative overflow-hidden rounded-[1.75rem] bg-white">
          <span className="absolute left-1/2 top-1.5 z-10 h-4 w-16 -translate-x-1/2 rounded-full bg-ink-950" aria-hidden="true" />
          <img
            src={shot.src}
            srcSet={srcSetOf(shot)}
            sizes="240px"
            alt={shot.alt}
            width={shot.width}
            height={shot.height}
            loading="lazy"
            decoding="async"
            className="block aspect-[640/1385] h-auto w-full object-cover object-top"
          />
        </div>
      </div>
      <figcaption className="mt-3 text-center text-sm text-ink-600">
        <SampleLabel className="mb-1.5 inline-block" />
        <span className="block">{shot.caption}</span>
      </figcaption>
    </figure>
  )
}
