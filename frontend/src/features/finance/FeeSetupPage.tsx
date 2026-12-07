import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { fetchFeeHeads } from '@/api/endpoints/finance'
import { PageContainer, PageHeader } from '@/components/layout/PageHeader'
import { useAuth } from '@/features/auth/AuthProvider'
import { ConcessionsSection } from './setup/ConcessionsSection'
import { FeeHeadsSection } from './setup/FeeHeadsSection'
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
  const [picked, setTab] = useState<Tab>('structures')
  // A school with no fee heads yet starts at step 1 until a tab is chosen; afterwards Class fees, as before.
  const heads = useQuery({ queryKey: ['fees', 'heads'], queryFn: fetchFeeHeads })
  const [chosen, setChosen] = useState(false)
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
