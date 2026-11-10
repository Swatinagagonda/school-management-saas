import { useEffect, useState, type CSSProperties } from 'react'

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
    }, { rootMargin: '0px 0px 25% 0px' })
    for (const el of targets) {
      el.classList.add('reveal-armed')
      observer.observe(el)
    }
    return () => observer.disconnect()
  }, [])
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

/**
 * Marks a card to rise as its section scrolls in, the i-th a moment after the
 * one before (index.css: [data-rise]). Nothing moves with reduced motion.
 */
export function rise(i: number): { 'data-rise': string; style: CSSProperties } {
  return { 'data-rise': '', style: { '--rise-i': Math.min(i, 8) } as CSSProperties }
}
