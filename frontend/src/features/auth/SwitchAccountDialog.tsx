import { UserRoundPlus } from 'lucide-react'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Avatar } from '@/components/ui/Avatar'
import { Button } from '@/components/ui/Button'
import { Modal } from '@/components/ui/Modal'
import { useAuth } from './AuthProvider'
import { forgetAccounts, recentAccounts, signInPath } from './recentAccounts'

/**
 * "Switch account": the other accounts used on this device, by name and
 * role. Choosing one signs this one out and opens its sign-in page with the
 * email filled in, so only the password is typed. Nothing stays signed in.
 */
export function SwitchAccountDialog({ onClose }: { onClose: () => void }) {
  const { user, signOut } = useAuth()
  const navigate = useNavigate()
  const [accounts, setAccounts] = useState(() =>
    recentAccounts().filter((a) => a.email.toLowerCase() !== user?.email?.toLowerCase()))

  async function go(path: string) {
    await signOut()
    navigate(path, { replace: true })
  }

  return (
    <Modal
      open
      onClose={onClose}
      title="Switch account"
      description="You will be signed out of this account first."
      footer={
        <>
          {accounts.length > 0 && (
            <Button
              variant="ghost"
              onClick={() => {
                forgetAccounts()
                setAccounts([])
              }}
            >
              Forget these accounts
            </Button>
          )}
          <Button variant="secondary" onClick={() => void go('/login')} leftIcon={<UserRoundPlus className="size-4" aria-hidden="true" />}>
            Use another account
          </Button>
        </>
      }
    >
      {accounts.length === 0 ? (
        <p className="text-sm text-ink-600">
          No other account has been used on this device yet. Choose “Use another account” to sign in with a different email.
        </p>
      ) : (
        <ul className="space-y-2" aria-label="Accounts used on this device">
          {accounts.map((account) => (
            <li key={account.email}>
              <button
                type="button"
                onClick={() => void go(signInPath(account))}
                className="flex w-full items-center gap-3 rounded-lg border border-ink-200 px-3 py-2.5 text-left hover:border-brand-300 hover:bg-brand-50"
              >
                <Avatar name={account.name} size="sm" />
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-medium text-ink-900">{account.name}</span>
                  <span className="block truncate text-xs text-ink-600">{account.role} · {account.email}</span>
                </span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </Modal>
  )
}
