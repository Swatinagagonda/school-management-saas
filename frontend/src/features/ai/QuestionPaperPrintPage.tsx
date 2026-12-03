import { useState } from 'react'
import { LetterheadBlock, Paper, PrintShell } from '@/features/finance/print/PrintShell'
import { readQuestionPaper, splitAnswerKey } from './questionPaper'

/**
 * A teacher's edited AI draft as a question paper on the school's letterhead (owner, 2026-11-28). Blank lines
 * for the student's name, roll number, time and marks. An answer key goes on its own page, for the teacher.
 */
export function QuestionPaperPrintPage() {
  const [paper] = useState(readQuestionPaper)
  const parts = paper ? splitAnswerKey(paper.text) : null

  return (
    <PrintShell
      title={paper ? `Question paper, ${paper.className}, ${paper.subjectName}` : 'Question paper'}
      isLoading={false}
      error={paper ? null : 'nothing to print'}
    >
      {paper && parts && (
        <>
          <Paper className="w-full max-w-[210mm] px-8 py-6 text-[12px] leading-snug">
            <div className="mb-3">
              <LetterheadBlock compact />
            </div>
            <header className="border-b-2 border-[#111] pb-2">
              <h2 className="text-lg font-bold">{paper.subjectName}: {paper.topic}</h2>
              <p className="text-sm font-semibold">{paper.className}</p>
            </header>
            <div className="mt-3 grid grid-cols-2 gap-x-8 gap-y-3 text-[12px]">
              <p>Name: ______________________________</p>
              <p>Roll number: ____________</p>
              <p>Time: ____________</p>
              <p>Marks: ____________</p>
            </div>
            <div className="mt-5 whitespace-pre-wrap break-words text-[13px] leading-relaxed">{parts.questions}</div>
          </Paper>
          {parts.answers && (
            <Paper className="w-full max-w-[210mm] px-8 py-6 text-[12px] leading-snug print:break-before-page">
              <header className="border-b-2 border-[#111] pb-2">
                <h2 className="text-lg font-bold">Answer key, for the teacher</h2>
                <p className="text-sm font-semibold">{paper.className} · {paper.subjectName}: {paper.topic}</p>
              </header>
              <div className="mt-4 whitespace-pre-wrap break-words text-[13px] leading-relaxed">{parts.answers}</div>
            </Paper>
          )}
        </>
      )}
    </PrintShell>
  )
}
