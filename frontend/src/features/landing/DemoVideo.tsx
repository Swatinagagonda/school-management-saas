import { PlayCircle } from 'lucide-react'
import { useState } from 'react'
import { DEMO_VIDEO_URL } from './contactSettings'

/**
 * A clear spot for the demo video near the top (owner, 2026-11-09). Until it
 * is recorded, a frame that says so. Once VITE_DEMO_VIDEO_URL is set, the
 * video loads only when someone presses play, so the page stays light.
 */
export function DemoVideo() {
  const [playing, setPlaying] = useState(false)
  return (
    <section aria-labelledby="video-title" className="bg-white">
      <div className="mx-auto max-w-4xl px-4 py-12 sm:px-6 sm:py-16">
        <h2 id="video-title" className="text-center text-2xl font-bold tracking-tight text-ink-950 sm:text-3xl">See it in 2 minutes</h2>
        <div className="mt-6 overflow-hidden rounded-3xl bg-navy-950 shadow-xl ring-1 ring-ink-200/70">
          <div className="relative aspect-video">
            {DEMO_VIDEO_URL && playing ? (
              <video src={DEMO_VIDEO_URL} controls autoPlay playsInline preload="none" className="absolute inset-0 size-full" />
            ) : (
              <button
                type="button"
                disabled={!DEMO_VIDEO_URL}
                onClick={() => setPlaying(true)}
                className="absolute inset-0 flex flex-col items-center justify-center gap-3 text-white disabled:cursor-default"
                aria-label={DEMO_VIDEO_URL ? 'Play the demo video' : 'Demo video coming soon'}
              >
                <PlayCircle className="size-16 opacity-90" aria-hidden="true" />
                <span className="text-sm font-medium text-white/80">{DEMO_VIDEO_URL ? 'Play the 2-minute tour' : 'Video coming soon'}</span>
              </button>
            )}
          </div>
        </div>
      </div>
    </section>
  )
}
