import { useState } from 'react'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { Button } from '@/components/ui/Button'
import { useAuth } from '@/features/auth/AuthProvider'
import { ConcessionsSection } from './setup/ConcessionsSection'
import { FeeHeadsSection } from './setup/FeeHeadsSection'
import { FeeStructuresSection } from './setup/FeeStructuresSection'

type Tab = 'structures' | 'heads' | 'concessions'

const TABS: { id: Tab; label: string }[] = [
  { id: 'structures', label: 'Class fees' },
  { id: 'heads', label: 'Fee heads' },
  { id: 'concessions', label: 'Concessions' },
]

/**
 * Fee setup (FEE-1, FEE-2, FEE-4): what the school charges, per class, and
 * who pays less.
 *
 * Invoices are generated from what is set up here, so this is the first
 * finance screen a new school needs -- nothing can be billed until a class has
 * a fee structure.
 */
export function FeeSetupPage() {
  const { can } = useAuth()
  const [tab, setTab] = useState<Tab>('structures')

  return (
    <PageContainer>
      <PageHeader
        title="Fee setup"
        description="Fee heads, what each class pays, and concessions for individual students."
      />

      <div className="mb-5 flex flex-wrap gap-2" role="tablist" aria-label="Fee setup sections">
        {TABS.filter((t) => t.id !== 'concessions' || can('invoice:read')).map((t) => (
          <Button
            key={t.id}
            size="sm"
            role="tab"
            aria-selected={tab === t.id}
            variant={tab === t.id ? 'primary' : 'secondary'}
            onClick={() => setTab(t.id)}
          >
            {t.label}
          </Button>
        ))}
      </div>

      {tab === 'structures' && <FeeStructuresSection onNeedHeads={() => setTab('heads')} />}
      {tab === 'heads' && <FeeHeadsSection />}
      {tab === 'concessions' && <ConcessionsSection />}
    </PageContainer>
  )
}
