package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.error.TooManyRequestsException;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.finance.online.PublicRateLimiter;
import com.schoolmanagement.people.hiring.HiringApplyService.ApplyForm;
import com.schoolmanagement.people.hiring.HiringApplyService.PublicPage;
import com.schoolmanagement.people.staff.StaffType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

/**
 * The public apply page (owner, 2026-12-16, step A2): no sign-in, the link's code is the key. Rate-limited per
 * address; a hidden spam trap; the school's own limit a day. It shows the school, its open posts and its notice, and
 * accepts an application; nothing else, and never anything about another candidate.
 */
@RestController
@Tag(name = "Apply for a job (public)", description = "A school's apply link: its form and sending an application")
public class PublicApplyController {

    /** Opening the page: per address, a minute. */
    static final int PAGE_PER_MINUTE = 60;
    /** Sending an application: per address, a minute and a day. */
    static final int APPLY_PER_MINUTE = 5;
    static final int APPLY_PER_DAY = 20;
    /** Applications one school takes a day through its link, from everyone together. */
    static final int SCHOOL_PER_DAY = 500;
    static final Map<String, String> THANKS = Map.of("message",
            "Thank you. Your application has been sent; the school will contact you.");

    private final HiringApplyService service;
    private final PublicRateLimiter limiter;

    public PublicApplyController(HiringApplyService service, PublicRateLimiter limiter) {
        this.service = service;
        this.limiter = limiter;
    }

    @GetMapping("/api/v1/public/apply/{code}")
    @Operation(summary = "The apply page: the school, its open posts and its notice")
    public ResponseEntity<PublicPage> page(@PathVariable String code, HttpServletRequest http) {
        limit("apply-page", http.getRemoteAddr(), PAGE_PER_MINUTE);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.page(code));
    }

    @GetMapping("/api/v1/public/apply/{code}/logo")
    @Operation(summary = "The school's logo for the apply page")
    public ResponseEntity<byte[]> logo(@PathVariable String code, HttpServletRequest http) {
        limit("apply-page", http.getRemoteAddr(), PAGE_PER_MINUTE);
        return service.logo(code)
                .map(bytes -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(ImageType.detect(bytes).map(ImageType::contentType).orElse("application/octet-stream")))
                        .header("X-Content-Type-Options", "nosniff")
                        .cacheControl(CacheControl.noStore()).body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping(path = "/api/v1/public/apply/{code}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Send an application; the same thank-you whatever happens to it")
    public ResponseEntity<Map<String, String>> apply(
            @PathVariable String code,
            @RequestParam(required = false) String firstName, @RequestParam(required = false) String lastName,
            @RequestParam(required = false) String phone, @RequestParam(required = false) String email,
            @RequestParam(required = false) String post, @RequestParam(required = false) StaffType staffType,
            @RequestParam(required = false) String qualification, @RequestParam(required = false) Integer experienceYears,
            @RequestParam(defaultValue = "false") boolean agreed, @RequestParam(defaultValue = "false") boolean keepOnFile,
            @RequestParam(required = false) String website,
            @RequestParam(value = "resume", required = false) MultipartFile resume,
            HttpServletRequest http) throws IOException {
        String address = http.getRemoteAddr();
        limit("apply-send", address, APPLY_PER_MINUTE);
        if (!limiter.allowToday("apply-send-day", address, APPLY_PER_DAY)
                || !limiter.allowToday("apply-school-day", HiringApplyService.hash(code == null ? "" : code), SCHOOL_PER_DAY)) {
            throw TooManyRequestsException.slowDown();
        }
        ApplyForm form = new ApplyForm(firstName, lastName, phone, email, post, staffType, qualification, experienceYears,
                agreed, keepOnFile, website);
        service.apply(code, form, resume == null ? null : resume.getOriginalFilename(), resume == null ? null : resume.getBytes());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(THANKS);
    }

    private void limit(String bucket, String address, int perMinute) {
        if (!limiter.allow(bucket, address, perMinute)) {
            throw TooManyRequestsException.slowDown();
        }
    }
}
