import type { FlashKind } from './scanLogic'

/**
 * A short sound and buzz for each result, so the person scanning can keep
 * their eyes on the next card: one high beep for in, two low beeps for
 * "already marked", a low buzz for refused.
 *
 * Browsers only allow sound after the page has been touched, so the audio
 * context is created -- or resumed -- on the first tap. Until then the
 * coloured flash carries the result alone.
 */
let context: AudioContext | null = null

export function unlockSound(): void {
  try {
    const Ctor = window.AudioContext ?? (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext
    if (!Ctor) return
    context ??= new Ctor()
    if (context.state === 'suspended') void context.resume()
  } catch {
    // No audio on this device; the flash is enough.
  }
}

export function soundReady(): boolean {
  return context != null && context.state === 'running'
}

function tone(frequency: number, startSeconds: number, durationSeconds: number, type: OscillatorType = 'sine') {
  if (!context || context.state !== 'running') return
  const oscillator = context.createOscillator()
  const gain = context.createGain()
  oscillator.type = type
  oscillator.frequency.value = frequency
  const start = context.currentTime + startSeconds
  gain.gain.setValueAtTime(0.0001, start)
  gain.gain.exponentialRampToValueAtTime(0.25, start + 0.01)
  gain.gain.exponentialRampToValueAtTime(0.0001, start + durationSeconds)
  oscillator.connect(gain).connect(context.destination)
  oscillator.start(start)
  oscillator.stop(start + durationSeconds + 0.02)
}

export function signal(kind: FlashKind): void {
  try {
    switch (kind) {
      case 'present':
      case 'late':
        tone(1320, 0, 0.12)
        navigator.vibrate?.(60)
        break
      case 'duplicate':
        tone(520, 0, 0.09)
        tone(520, 0.14, 0.09)
        navigator.vibrate?.([40, 60, 40])
        break
      case 'refused':
        tone(160, 0, 0.35, 'square')
        navigator.vibrate?.(300)
        break
    }
  } catch {
    // Feedback is a nicety; never let it interrupt scanning.
  }
}
