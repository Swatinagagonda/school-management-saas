import { HERO_SHOTS, srcSetOf, type Shot } from './media'

/**
 * The hero's picture (owner, 2026-11-09): the real app in a laptop (the
 * dashboard) with a phone in front (the parent portal), on a soft gradient.
 * Frames are CSS only, so they cost no download. The laptop screen loads
 * first (it is the largest thing above the fold); the phone after it.
 */
export function HeroDevices() {
  return (
    <figure className="relative mx-auto w-full max-w-xl lg:max-w-none">
      <div aria-hidden="true" className="pointer-events-none absolute inset-x-6 -inset-y-6 -z-10 rounded-[3rem] bg-linear-to-br from-brand-200/60 via-violet-200/40 to-teal-200/60 blur-2xl" />
      {/* The phone stands in front of the laptop's right side, its foot a little below the laptop's. */}
      <div className="relative pb-[12%]">
        <div className="pr-[18%] sm:pr-[16%]">
          <Laptop shot={HERO_SHOTS.laptop} />
        </div>
        <div className="absolute bottom-0 right-0 w-[26%] min-w-[6.5rem] max-w-[10.5rem]">
          <Phone shot={HERO_SHOTS.phone} />
        </div>
      </div>
      <figcaption className="mt-4 text-center text-xs font-medium text-ink-600">Screens from our demo school</figcaption>
    </figure>
  )
}

function Laptop({ shot }: { shot: Shot }) {
  return (
    <div>
      <div data-fixed-colors className="rounded-t-2xl bg-ink-950 p-[2.2%] pb-[1.6%] shadow-[0_30px_60px_-25px_rgb(15_23_42/0.55)] ring-1 ring-ink-900/30">
        <img
          src={shot.src}
          srcSet={srcSetOf(shot)}
          sizes="(min-width: 1024px) 520px, 80vw"
          alt={shot.alt}
          width={shot.width}
          height={shot.height}
          loading="eager"
          fetchPriority="high"
          decoding="async"
          className="efs-img-wait block h-auto w-full rounded-[0.35rem]"
        />
      </div>
      <div data-fixed-colors aria-hidden="true" className="relative -mx-[4%] h-3 rounded-b-xl bg-linear-to-b from-ink-300 to-ink-400 shadow-md sm:h-4">
        <span className="absolute left-1/2 top-0 h-1 w-1/6 -translate-x-1/2 rounded-b-md bg-ink-500/60" />
      </div>
    </div>
  )
}

function Phone({ shot }: { shot: Shot }) {
  return (
    <div data-fixed-colors className="rounded-[1.4rem] bg-ink-950 p-[5%] shadow-[0_24px_40px_-14px_rgb(15_23_42/0.6)] ring-1 ring-ink-900/30 sm:rounded-[1.8rem]">
      <img
        src={shot.src}
        srcSet={srcSetOf(shot)}
        sizes="170px"
        alt={shot.alt}
        width={shot.width}
        height={shot.height}
        loading="eager"
        decoding="async"
        className="efs-img-wait block h-auto w-full rounded-[1rem] sm:rounded-[1.35rem]"
      />
    </div>
  )
}
