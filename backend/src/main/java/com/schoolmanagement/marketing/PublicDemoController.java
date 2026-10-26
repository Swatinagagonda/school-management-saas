package com.schoolmanagement.marketing;

import com.schoolmanagement.common.error.TooManyRequestsException;
import com.schoolmanagement.finance.online.PublicRateLimiter;
import com.schoolmanagement.marketing.dto.DemoRequestDtos;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Book a demo" from the public landing page.
 *
 * <p>Open to anyone, so it is treated like every other public endpoint here:
 * rate limited per address, validated before anything is written, and
 * answering with a fixed thank-you that repeats none of what was sent.
 *
 * <p><strong>Nothing personal travels in the URL.</strong> The form is a POST
 * with a body; a GET with the details as query parameters would put a name
 * and a phone number into the browser history, the server log and any proxy
 * in between.
 */
@RestController
@Tag(name = "Demo requests (public)", description = "The landing page's book-a-demo form")
public class PublicDemoController {

    /** Per address, per minute. A person fills this in once. */
    static final int DEMO_PER_MINUTE = 5;

    private static final Logger log = LoggerFactory.getLogger(PublicDemoController.class);

    private final DemoRequestService service;
    private final PublicRateLimiter limiter;
    /** Per address, per day, on top of the minute limit (before-launch list, item 10). */
    private final int perDay;

    public PublicDemoController(DemoRequestService service, PublicRateLimiter limiter,
                                @Value("${app.security.rate-limits.demo-requests-per-day:20}") int perDay) {
        this.service = service;
        this.limiter = limiter;
        this.perDay = perDay;
    }

    @PostMapping("/api/v1/public/demo-requests")
    @Operation(summary = "Ask for a demonstration; answers with a thank-you and nothing else")
    public ResponseEntity<DemoRequestDtos.Response> book(
            @Valid @RequestBody DemoRequestDtos.Request request, HttpServletRequest http) {

        if (!limiter.allow("demo-request", http.getRemoteAddr(), DEMO_PER_MINUTE)) {
            throw TooManyRequestsException.slowDown();
        }
        if (!limiter.allowToday("demo-request", http.getRemoteAddr(), perDay)) {
            throw new TooManyRequestsException("Too many requests from this connection today. Please try again tomorrow.");
        }

        // The spam trap: the same thank-you, so a bot learns nothing, and no row.
        if (request.caughtInTrap()) {
            log.info("Demo request not stored: the hidden field was filled in");
            return ResponseEntity.status(HttpStatus.CREATED)
                    .cacheControl(CacheControl.noStore())
                    .body(DemoRequestDtos.Response.thankYou());
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(service.record(request));
    }
}
