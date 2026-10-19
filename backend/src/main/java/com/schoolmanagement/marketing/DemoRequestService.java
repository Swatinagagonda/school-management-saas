package com.schoolmanagement.marketing;

import com.schoolmanagement.marketing.dto.DemoRequestDtos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;

/**
 * Recording a request for a demonstration.
 *
 * <p>Runs {@code REQUIRES_NEW} and outside any tenant: this is the one write
 * in the application made by somebody who belongs to no school, and it must
 * not inherit a tenant from whatever happened to be on the thread.
 */
@Service
public class DemoRequestService {

    private static final Logger log = LoggerFactory.getLogger(DemoRequestService.class);

    private final DemoRequestRepository repository;

    public DemoRequestService(DemoRequestRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public DemoRequestDtos.Response record(DemoRequestDtos.Request request) {
        DemoRequest saved = repository.save(new DemoRequest(
                request.fullName().trim(),
                request.schoolName().trim(),
                request.city().trim(),
                request.phone().trim(),
                request.email().trim().toLowerCase(Locale.ROOT),
                // The server's clock, not the browser's: a timestamp the
                // sender could choose is not evidence of anything.
                Instant.now()));

        // The uuid only. A log line is the easiest place to leak a form, and
        // this one would otherwise hold a name, a phone and an email.
        log.info("Demo request {} recorded", saved.getUuid());

        return DemoRequestDtos.Response.thankYou();
    }
}
