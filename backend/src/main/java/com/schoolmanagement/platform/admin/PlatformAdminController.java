package com.schoolmanagement.platform.admin;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.platform.admin.PlatformDtos.EndingSoon;
import com.schoolmanagement.platform.admin.PlatformDtos.NotesRequest;
import com.schoolmanagement.platform.admin.PlatformDtos.PaymentPage;
import com.schoolmanagement.platform.admin.PlatformDtos.PaymentPreview;
import com.schoolmanagement.platform.admin.PlatformDtos.PaymentRow;
import com.schoolmanagement.platform.admin.PlatformDtos.PlanChange;
import com.schoolmanagement.platform.admin.PlatformDtos.PlatformSettingsUpdate;
import com.schoolmanagement.platform.admin.PlatformDtos.PlatformSettingsView;
import com.schoolmanagement.platform.admin.PlatformDtos.RecordPayment;
import com.schoolmanagement.platform.admin.PlatformDtos.SchoolDetail;
import com.schoolmanagement.platform.admin.PlatformDtos.SchoolRow;
import com.schoolmanagement.platform.admin.PlatformDtos.SchoolTotal;
import com.schoolmanagement.platform.admin.PlatformDtos.SuspendRequest;
import com.schoolmanagement.platform.admin.PlatformDtos.TestFlagRequest;
import com.schoolmanagement.platform.admin.PlatformDtos.TrialPreview;
import com.schoolmanagement.platform.admin.PlatformDtos.TrialRequest;
import com.schoolmanagement.platform.settings.PlatformSettings;
import com.schoolmanagement.platform.settings.PlatformSettingsService;
import com.schoolmanagement.platform.subscription.SubscriptionState;
import com.schoolmanagement.iam.access.AdminAccessController;
import com.schoolmanagement.iam.access.AdminAccessService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Super Admin (owner, 2026-11-07): schools, payments and the platform's own
 * settings. Only a platform account -- no school, platform:manage -- gets in.
 */
@RestController
@RequestMapping("/api/v1/platform")
@PreAuthorize(PlatformAccess.SUPER_ADMIN)
@Tag(name = "Super Admin", description = "Schools, subscriptions, payments and platform settings")
public class PlatformAdminController {

    private final PlatformSchoolService schools;
    private final PlatformPaymentService payments;
    private final PlatformSettingsService settings;
    private final PlatformAdminAccessService adminAccess;
    /** The provider adds a school with its principal, and keeps the principal's sign-in (owner, 2026-12-07). */
    private final PlatformPrincipals principals;

    public PlatformAdminController(PlatformSchoolService schools, PlatformPaymentService payments,
                                   PlatformSettingsService settings, PlatformAdminAccessService adminAccess,
                                   PlatformPrincipals principals) {
        this.adminAccess = adminAccess;
        this.principals = principals;
        this.schools = schools;
        this.payments = payments;
        this.settings = settings;
    }

    // ---- Schools

    @GetMapping("/schools")
    @Operation(summary = "Schools, newest first: search by school ID, name or admin email; filter by status")
    public PageResponse<SchoolRow> schools(@RequestParam(required = false) String search,
                                           @RequestParam(required = false) SubscriptionState.Phase status,
                                           @RequestParam(defaultValue = "true") boolean hideTest,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return schools.list(search, status, hideTest, page, size);
    }

    @GetMapping("/schools/ending-soon")
    @Operation(summary = "Trials and paid plans ending within the warning days, soonest first")
    public List<EndingSoon> endingSoon() {
        return schools.endingSoon();
    }

    @GetMapping("/schools/{id}")
    @Operation(summary = "One school: its dates, notes, history and payments")
    public SchoolDetail school(@PathVariable UUID id) {
        return schools.detail(id);
    }

    @GetMapping("/schools/{id}/admin-access")
    @Operation(summary = "A school's admin accounts and what is switched on for each: the fallback when it has no principal")
    public AdminAccessController.AdminAccessPage adminAccess(@PathVariable UUID id) {
        return adminAccess.page(id);
    }

    @PutMapping("/schools/{id}/admin-access/{adminId}")
    @Operation(summary = "Switch features on or off for one of a school's admins")
    public AdminAccessService.AdminView changeAdminAccess(@PathVariable UUID id, @PathVariable UUID adminId,
                                                          @Valid @RequestBody AdminAccessController.ChangeRequest request) {
        return adminAccess.change(id, adminId, AdminAccessService.parse(request.features()), request.campusId());
    }

    @PostMapping("/schools/{id}/admin-access")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add an admin to a school: sign-in off and nothing extra switched on")
    public AdminAccessService.AdminView addAdmin(@PathVariable UUID id,
                                                 @Valid @RequestBody AdminAccessController.AddRequest request) {
        return adminAccess.add(id, request.toNewAdmin());
    }

    @PostMapping(path = "/schools/{id}/admin-access/{adminId}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Set the photo of one of a school's admins")
    public AdminAccessService.AdminView adminPhoto(@PathVariable UUID id, @PathVariable UUID adminId,
                                                   @RequestParam("file") org.springframework.web.multipart.MultipartFile file)
            throws java.io.IOException {
        return adminAccess.uploadPhoto(id, adminId, file.getBytes());
    }

    @GetMapping("/schools/{id}/admin-access/{adminId}/photo")
    @Operation(summary = "The photo of one of a school's admins")
    public ResponseEntity<byte[]> adminPhoto(@PathVariable UUID id, @PathVariable UUID adminId) {
        return AdminAccessController.photoResponse(adminAccess.photo(id, adminId));
    }

    @PostMapping("/schools/{id}/admin-access/{adminId}/password")
    @Operation(summary = "Give one of a school's admins a new password they must change at their next sign-in")
    public AdminAccessService.AdminView adminPassword(@PathVariable UUID id, @PathVariable UUID adminId,
            @Valid @RequestBody com.schoolmanagement.iam.password.TemporaryPasswordRequest request) {
        return adminAccess.resetPassword(id, adminId, request.temporaryPassword());
    }

    // ---- Principals (owner, 2026-12-07): the provider gives the access; the principal adds admins and staff

    @PostMapping("/schools")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a school with its principal: an email and a password they change at first sign-in")
    public PlatformPrincipals.AddedSchool addSchool(@Valid @RequestBody PlatformPrincipals.NewSchool request) {
        return principals.addSchool(request);
    }

    @GetMapping("/schools/{id}/principals")
    @Operation(summary = "A school's principals and whether each can sign in")
    public List<PlatformPrincipals.PrincipalView> principals(@PathVariable UUID id) {
        return principals.principals(id);
    }

    @PostMapping("/schools/{id}/principals")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Give an existing school a principal")
    public PlatformPrincipals.PrincipalView addPrincipal(@PathVariable UUID id,
                                                         @Valid @RequestBody PlatformPrincipals.NewPrincipal request) {
        return principals.addPrincipal(id, request);
    }

    @PostMapping("/schools/{id}/principals/{principalId}/password")
    @Operation(summary = "Give a school's principal a new password they must change at their next sign-in")
    public PlatformPrincipals.PrincipalView principalPassword(@PathVariable UUID id, @PathVariable UUID principalId,
            @Valid @RequestBody com.schoolmanagement.iam.password.TemporaryPasswordRequest request) {
        return principals.resetPassword(id, principalId, request.temporaryPassword());
    }

    @PutMapping("/schools/{id}/principals/{principalId}/sign-in")
    @Operation(summary = "Switch a school's principal's sign-in on or off")
    public PlatformPrincipals.PrincipalView principalSignIn(@PathVariable UUID id, @PathVariable UUID principalId,
            @Valid @RequestBody AdminAccessController.SignInRequest request) {
        return principals.signIn(id, principalId, request.on());
    }

    @PutMapping("/schools/{id}/admin-access/{adminId}/sign-in")
    @Operation(summary = "Switch one of a school's admins' sign-in on or off")
    public AdminAccessService.AdminView adminSignIn(@PathVariable UUID id, @PathVariable UUID adminId,
                                                    @Valid @RequestBody AdminAccessController.SignInRequest request) {
        return adminAccess.signIn(id, adminId, request.on());
    }

    @GetMapping("/schools/{id}/trial-preview")
    @Operation(summary = "The trial's new end date for N more days, before saving")
    public TrialPreview trialPreview(@PathVariable UUID id, @RequestParam int days) {
        return schools.trialPreview(id, days);
    }

    @PostMapping("/schools/{id}/trial")
    @Operation(summary = "Give or extend a trial by N days")
    public SchoolDetail trial(@PathVariable UUID id, @Valid @RequestBody TrialRequest request) {
        return schools.extendTrial(id, request.days());
    }

    @PostMapping("/schools/{id}/plan")
    @Operation(summary = "Change the school's plan")
    public SchoolDetail plan(@PathVariable UUID id, @Valid @RequestBody PlanChange request) {
        return schools.changePlan(id, request.planCode());
    }

    @PostMapping("/schools/{id}/suspend")
    @Operation(summary = "Suspend the school: nobody in it can sign in until reactivated")
    public SchoolDetail suspend(@PathVariable UUID id, @Valid @RequestBody SuspendRequest request) {
        return schools.suspend(id, request.reason());
    }

    @PostMapping("/schools/{id}/reactivate")
    @Operation(summary = "Reactivate a suspended school")
    public SchoolDetail reactivate(@PathVariable UUID id) {
        return schools.reactivate(id);
    }

    @PutMapping("/schools/{id}/notes")
    @Operation(summary = "The Super Admin's notes on the school (never shown to the school)")
    public SchoolDetail notes(@PathVariable UUID id, @Valid @RequestBody NotesRequest request) {
        return schools.notes(id, request.notes());
    }

    @PutMapping("/schools/{id}/test")
    @Operation(summary = "Mark a school as a test school (hidden from the list by default), or as real")
    public SchoolDetail test(@PathVariable UUID id, @Valid @RequestBody TestFlagRequest request) {
        return schools.markTest(id, request.test());
    }

    // ---- Payments

    @GetMapping("/payments/preview")
    @Operation(summary = "The new paid-until date and the plan's price for a period, before recording")
    public PaymentPreview preview(@RequestParam UUID schoolId, @RequestParam(required = false) String planCode,
                                  @RequestParam int periodMonths) {
        return payments.preview(schoolId, planCode, periodMonths);
    }

    @PostMapping("/payments")
    @Operation(summary = "Record a payment and activate the school, together")
    public PaymentRow record(@Valid @RequestBody RecordPayment request) {
        return payments.record(request);
    }

    @GetMapping("/payments")
    @Operation(summary = "Payments, newest first, with totals; filter by school and date range")
    public PaymentPage payments(@RequestParam(required = false) String school,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                @RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "20") int size) {
        return payments.list(school, from, to, page, size);
    }

    @GetMapping("/payments/by-school")
    @Operation(summary = "Each school's total paid, highest first")
    public List<SchoolTotal> bySchool(@RequestParam(required = false) String school,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return payments.bySchool(school, from, to);
    }

    @GetMapping("/payments.csv")
    @Operation(summary = "The payments matching the filters, as CSV")
    public ResponseEntity<byte[]> paymentsCsv(@RequestParam(required = false) String school,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        byte[] body = PlatformPaymentService.csv(payments.all(school, from, to)).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"Payments-" + LocalDate.now() + ".csv\"")
                .body(body);
    }

    // ---- Platform settings

    @GetMapping("/settings")
    @Operation(summary = "Trial days for new schools, grace days and warning days")
    public PlatformSettingsView platformSettings() {
        return view(settings.current());
    }

    @PutMapping("/settings")
    @Operation(summary = "Change the trial, grace and warning days")
    public PlatformSettingsView changeSettings(@Valid @RequestBody PlatformSettingsUpdate update) {
        return view(settings.change(update.defaultTrialDays(), update.graceDays(), update.warningDays(),
                schools.signedInName()));
    }

    private static PlatformSettingsView view(PlatformSettings s) {
        return new PlatformSettingsView(s.getDefaultTrialDays(), s.getGraceDays(), s.getWarningDays());
    }
}
