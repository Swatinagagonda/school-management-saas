package com.schoolmanagement.finance.online;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.Invoice;
import com.schoolmanagement.finance.InvoiceRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.portal.PortalAccessResolver;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * "Pay now" in the parent portal: the same pay page a reminder links to, for
 * an invoice of a child this parent may see (resolved through the parent's
 * own links; anyone else's is a 404).
 */
@Service
public class PortalPayService {

    private final PortalAccessResolver access;
    private final InvoiceRepository invoices;
    private final PayLinkService payLinks;

    public PortalPayService(PortalAccessResolver access, InvoiceRepository invoices, PayLinkService payLinks) {
        this.access = access;
        this.invoices = invoices;
        this.payLinks = payLinks;
    }

    @Transactional(readOnly = true)
    public boolean available() {
        return payLinks.available();
    }

    @Transactional
    public String payLink(UUID childId, UUID invoiceId) {
        Student child = access.child(childId).getStudent();
        Invoice invoice = invoices.findByUuid(invoiceId)
                .filter(i -> i.getStudent().getId().equals(child.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("No such fee bill for this child"));
        if (!payLinks.available()) {
            throw new BusinessRuleException("The school does not take payments online now.");
        }
        return payLinks.urlFor(invoice);
    }
}
