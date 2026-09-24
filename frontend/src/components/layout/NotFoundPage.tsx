import { SearchX } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Card, CardBody } from '@/components/ui/Card'
import { EmptyState } from '@/components/ui/States'
import { PageContainer } from './PageHeader'

/**
 * An address that matches no route.
 *
 * Rendered inside whichever shell the address falls under, so the navigation
 * stays on screen and the way back is one tap -- rather than the router's
 * bare "Unexpected Application Error" page.
 */
export function NotFoundPage({ home = '/' }: { home?: string }) {
  return (
    <PageContainer>
      <Card>
        <CardBody>
          <EmptyState
            icon={<SearchX className="size-6" aria-hidden="true" />}
            title="Page not found"
            description="This address does not match any page. It may have been mistyped, or the link may be out of date."
            action={
              <Link to={home} className="text-sm font-medium text-brand-600 hover:text-brand-700">
                Go to the home page
              </Link>
            }
          />
        </CardBody>
      </Card>
    </PageContainer>
  )
}
