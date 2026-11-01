/**
 * The last exam and section someone chose on the exam pages, remembered while they stay signed in (owner,
 * 2026-11-01): kept for this browser tab, per user, and forgotten on sign-out. Never needed: if storage is
 * blocked the pages simply start empty.
 */
const PREFIX = 'exam-choice:'

export interface ExamChoice {
  examId?: string
  sectionId?: string
}

export function readExamChoice(userId: string | undefined): ExamChoice {
  if (!userId) return {}
  try {
    const stored = JSON.parse(sessionStorage.getItem(PREFIX + userId) ?? '{}')
    return typeof stored === 'object' && stored ? stored : {}
  } catch {
    return {}
  }
}

export function rememberExamChoice(userId: string | undefined, choice: ExamChoice) {
  if (!userId) return
  try {
    sessionStorage.setItem(PREFIX + userId, JSON.stringify({ ...readExamChoice(userId), ...choice }))
  } catch {
    // Not remembered; the page still works.
  }
}

/** On sign-out: nobody's choices outlive their session. */
export function forgetExamChoices() {
  try {
    for (let i = sessionStorage.length - 1; i >= 0; i--) {
      const key = sessionStorage.key(i)
      if (key?.startsWith(PREFIX)) sessionStorage.removeItem(key)
    }
  } catch {
    // Nothing to forget.
  }
}
