import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { fetchFeeHeads } from '@/api/endpoints/finance'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { useAuth } from '@/features/auth/AuthProvider'
import { ConcessionsSection } from './setup/ConcessionsSection'
import { FeeHeadsSection } from './setup/FeeHeadsSection'
import { useSearchParams } from 'react-router-dom'
import { FeeSetupGuide, type SetupTab } from './setup/FeeSetupGuide'
import { FeeStructuresSection } from './setup/FeeStructuresSection'
import { LateFeeSection } from './setup/LateFeeSection'
import { PaymentPlansSection } from './setup/PaymentPlansSection'

type Tab = SetupTab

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
  // "?tab=plans" opens a tab straight away: the admission Fees step links to Payment plans (owner, 2026-12-11).
  const [params] = useSearchParams()
  const asked = params.get('tab') as Tab | null
  const linked = asked !== null && ['heads', 'structures', 'plans', 'concessions', 'late'].includes(asked)
  const [picked, setTab] = useState<Tab>(linked ? asked : 'structures')
  // A school with no fee heads yet starts at step 1 until a tab is chosen; afterwards Class fees, as before.
  const heads = useQuery({ queryKey: ['fees', 'heads'], queryFn: fetchFeeHeads })
  const [chosen, setChosen] = useState(linked)
  const tab: Tab = !chosen && heads.data?.length === 0 ? 'heads' : picked
  const open = (next: Tab) => {
    setChosen(true)
    setTab(next)
  }

  return (
    <PageContainer>
      <PageHeader
        title="Fee setup"
        description="Fee heads, what each class pays, concessions, the late fee and the bank details on vouchers."
      />

      <FeeSetupGuide current={tab} onOpen={open} showDiscounts={can('invoice:read')} />


      {tab === 'structures' && <FeeStructuresSection onNeedHeads={() => open('heads')} />}
      {tab === 'heads' && <FeeHeadsSection />}
      {tab === 'concessions' && <ConcessionsSection />}
      {tab === 'plans' && <PaymentPlansSection />}
      {tab === 'late' && <LateFeeSection />}
    </PageContainer>
  )
}
