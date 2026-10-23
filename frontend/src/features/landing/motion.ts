import { useEffect, useRef, useState } from 'react'

/**
 * Small motion helpers for the homepage. No library: IntersectionObserver
 * and requestAnimationFrame. Each one does nothing when the visitor asked
 * for reduced motion, and nothing ever starts hidden that is already on
 * screen.
 */

export function prefersReducedMotion(): boolean {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

/**
 * Fades in every `[data-reveal]` inside the page as it scrolls into view.
 * Only sections still below the screen are hidden first, so the first
 * screen never flickers.
 */
export function useReveal() {
  useEffect(() => {
    if (prefersReducedMotion() || typeof IntersectionObserver === 'undefined') return
    const targets = [...document.querySelectorAll<HTMLElement>('[data-reveal]')]
      .filter((el) => el.getBoundingClientRect().top > window.innerHeight)
    if (targets.length === 0) return
    const observer = new IntersectionObserver((entries) => {
      for (const entry of entries) {
        if (!entry.isIntersecting) continue
        entry.target.classList.add('reveal-shown')
        entry.target.classList.remove('reveal-armed')
        observer.unobserve(entry.target)
      }
    }, { rootMargin: '0px 0px -8% 0px' })
    for (const el of targets) {
      el.classList.add('reveal-armed')
      observer.observe(el)
    }
    return () => observer.disconnect()
  }, [])
}

/** True once the element has been on screen. Immediately true with reduced motion. */
export function useSeen<T extends Element>() {
  const ref = useRef<T>(null)
  const [seen, setSeen] = useState(() => prefersReducedMotion() || typeof IntersectionObserver === 'undefined')
  useEffect(() => {
    if (seen || !ref.current) return
    const observer = new IntersectionObserver(([entry]) => {
      if (entry?.isIntersecting) {
        setSeen(true)
        observer.disconnect()
      }
    }, { threshold: 0.4 })
    observer.observe(ref.current)
    return () => observer.disconnect()
  }, [seen])
  return [ref, seen] as const
}

/** Counts from 0 to `target` over `ms` once `run` is true; jumps straight there with reduced motion. */
export function useCountUp(target: number, run: boolean, ms = 1200) {
  const [value, setValue] = useState(() => (prefersReducedMotion() ? target : 0))
  useEffect(() => {
    if (!run) return
    if (prefersReducedMotion()) {
      setValue(target)
      return
    }
    let frame = 0
    const start = performance.now()
    // performance.now() each frame, not the frame's own timestamp: some
    // browsers (and test environments) time that from a different origin.
    const tick = () => {
      const t = Math.min(1, (performance.now() - start) / ms)
      setValue(Math.round(target * (1 - Math.pow(1 - t, 3))))
      if (t < 1) frame = requestAnimationFrame(tick)
    }
    frame = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(frame)
  }, [run, target, ms])
  return value
}

/** True once the page has scrolled past `offset` px, for the header's shadow. */
export function useScrolled(offset = 8) {
  const [scrolled, setScrolled] = useState(false)
  useEffect(() => {
    const update = () => setScrolled(window.scrollY > offset)
    update()
    window.addEventListener('scroll', update, { passive: true })
    return () => window.removeEventListener('scroll', update)
  }, [offset])
  return scrolled
}
