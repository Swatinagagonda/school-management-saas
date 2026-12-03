/**
 * A teacher's edited draft, handed to the question-paper printout in a new tab (owner, 2026-11-28). It holds
 * only the class, subject, topic and the questions: no student data. The print page reads it once.
 */
export interface QuestionPaper {
  title: string
  className: string
  subjectName: string
  topic: string
  text: string
}

export const QUESTION_PAPER_KEY = 'ai-question-paper'

export function saveQuestionPaper(paper: QuestionPaper) {
  localStorage.setItem(QUESTION_PAPER_KEY, JSON.stringify(paper))
  window.open('/print/question-paper', '_blank')
}

export function readQuestionPaper(): QuestionPaper | null {
  try {
    const raw = localStorage.getItem(QUESTION_PAPER_KEY)
    if (!raw) return null
    const paper = JSON.parse(raw) as Partial<QuestionPaper>
    return typeof paper.text === 'string' && typeof paper.className === 'string' ? (paper as QuestionPaper) : null
  } catch {
    return null
  }
}

/** The answer key is printed on its own page, so the questions can go to the class without it. */
export function splitAnswerKey(text: string): { questions: string; answers: string | null } {
  const match = /^\s*answer key\s*:?\s*$/im.exec(text)
  if (!match) return { questions: text.trim(), answers: null }
  return { questions: text.slice(0, match.index).trim(), answers: text.slice(match.index + match[0].length).trim() || null }
}
