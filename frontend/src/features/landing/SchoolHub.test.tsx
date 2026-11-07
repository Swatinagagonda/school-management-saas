import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { SchoolHub } from './SchoolHub'

describe('Everything in one place (main page)', () => {
  it('shows the school drawing and eight feature cards, closed at first', () => {
    render(<SchoolHub />)
    expect(screen.getAllByRole('img', { name: /school building/ }).length).toBeGreaterThan(0)
    const titles = ['Students', 'Attendance', 'Exams & results', 'Fees & receipts', 'Staff & salary', 'Timetable', 'Notices & homework', 'Parent portal']
    for (const t of titles) expect(screen.getAllByRole('button', { name: t }).length).toBeGreaterThan(0)
    expect(screen.getAllByRole('button', { expanded: true })).toHaveLength(0)
  })

  it('a card opens to say what that part of the app does, and closes again', async () => {
    const user = userEvent.setup()
    render(<SchoolHub />)
    const button = screen.getAllByRole('button', { name: 'Fees & receipts' })[0]!
    await user.click(button)
    expect(button).toHaveAttribute('aria-expanded', 'true')
    const panel = document.getElementById(button.getAttribute('aria-controls')!)!
    expect(within(panel).getByText('Collect fees and print the receipt')).toBeVisible()
    await user.click(button)
    expect(button).toHaveAttribute('aria-expanded', 'false')
  })
})

describe('Sign-in side panel per portal', () => {
  it("the principal's page promises the principal's own view", () => {
    render(<AuthLayout illustrated role="principal" title="Principal sign-in"><p>form</p></AuthLayout>)
    expect(screen.getByText('Your whole school, at a glance.')).toBeInTheDocument()
    expect(screen.getByText('Leave requests waiting for you')).toBeInTheDocument()
  })

  it("the staff page promises the day's work", () => {
    render(<AuthLayout illustrated role="staff" title="Staff sign-in"><p>form</p></AuthLayout>)
    expect(screen.getByText('Mark attendance and enter marks')).toBeInTheDocument()
    expect(screen.queryByText('Your whole school, at a glance.')).not.toBeInTheDocument()
  })

  it('without a portal, the general words stay', () => {
    render(<AuthLayout illustrated audience="family" title="Sign in"><p>form</p></AuthLayout>)
    expect(screen.getByText('Follow your child’s school life, any time.')).toBeInTheDocument()
  })
})
