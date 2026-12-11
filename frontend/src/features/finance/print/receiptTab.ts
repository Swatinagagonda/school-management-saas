/**
 * The receipt opens straight after a payment (owner, 2026-12-11). The tab is opened at the click, so the browser
 * allows it, and pointed at the receipt once the payment is saved; it closes again if saving fails. Where the browser
 * blocks it anyway, the "Print receipt" button beside "Payment recorded" still works.
 */
export function startReceiptTab(): { show: (paymentId: string) => void; cancel: () => void } {
  let tab: Window | null = null
  try {
    tab = window.open('', '_blank')
    if (tab) tab.opener = null
  } catch {
    tab = null
  }
  return {
    show: (paymentId) => {
      if (tab && !tab.closed) tab.location.href = `/print/receipt/${paymentId}`
    },
    cancel: () => {
      if (tab && !tab.closed) tab.close()
    },
  }
}
