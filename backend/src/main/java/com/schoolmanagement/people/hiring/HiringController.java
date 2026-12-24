package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.people.hiring.HiringService.CandidateDetail;
import com.schoolmanagement.people.hiring.HiringService.CandidateRequest;
import com.schoolmanagement.people.hiring.HiringService.CandidateView;
import com.schoolmanagement.people.hiring.HiringService.Counts;
import com.schoolmanagement.people.hiring.HiringJoinService.JoinForm;
import com.schoolmanagement.people.hiring.HiringJoinService.JoinRequest;
import com.schoolmanagement.people.hiring.HiringLetterService.ExperienceRequest;
import com.schoolmanagement.people.hiring.HiringLetterService.JoiningRequest;
import com.schoolmanagement.people.hiring.HiringLetterService.LetterFile;
import com.schoolmanagement.people.hiring.HiringService.LetterView;
import com.schoolmanagement.people.hiring.HiringLetterService.OfferRequest;
import com.schoolmanagement.people.hiring.HiringService.PayRequest;
import com.schoolmanagement.people.hiring.HiringService.RoundRequest;
import com.schoolmanagement.people.hiring.HiringService.StageRequest;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

/** Staff hiring, step H1: candidates and interview rounds, behind hiring:manage (owner, 2026-12-15). */
@RestController
@RequestMapping("/api/v1/hiring")
public class HiringController {

    private final HiringService service;
    private final HiringLetterService letters;
    private final HiringJoinService joining;
    private final HiringNotice notice;
    private final HiringResumeService resumes;

    public HiringController(HiringService service, HiringLetterService letters, HiringJoinService joining,
                            HiringNotice notice, HiringResumeService resumes) {
        this.service = service;
        this.letters = letters;
        this.joining = joining;
        this.notice = notice;
        this.resumes = resumes;
    }

    @GetMapping("/notice")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "The school's notice to candidates (DPDP Act), as they agree to it")
    public HiringNotice.Notice notice() {
        return notice.current();
    }

    @PutMapping(path = "/candidates/{id}/resume", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Add or replace the candidate's resume: a PDF or Word file, up to 5 MB")
    public CandidateDetail uploadResume(@PathVariable UUID id, @RequestParam("file") MultipartFile file) throws IOException {
        return resumes.attach(id, file.getOriginalFilename(), file.getBytes());
    }

    @DeleteMapping("/candidates/{id}/resume")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Remove the candidate's resume")
    public CandidateDetail removeResume(@PathVariable UUID id) {
        return resumes.remove(id);
    }

    @GetMapping("/candidates/{id}/resume")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "The candidate's resume: a PDF opens, a Word file downloads")
    public ResponseEntity<byte[]> resume(@PathVariable UUID id) {
        return HiringResumeService.send(resumes.file(id));
    }

    @GetMapping("/candidates/{id}/join-form")
    @PreAuthorize("hasAuthority('hiring:manage') and hasAuthority('staff:create')")
    @Operation(summary = "The staff form for a joining candidate, filled from the candidate (Offer sent only)")
    public JoinForm joinForm(@PathVariable UUID id) {
        return joining.form(id);
    }

    @PostMapping("/candidates/{id}/join")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('hiring:manage') and hasAuthority('staff:create')")
    @Operation(summary = "The candidate joins: their staff record is made and they are Joined, in one step, once only")
    public CandidateDetail join(@PathVariable UUID id, @Valid @RequestBody JoinRequest request) {
        return joining.join(id, request);
    }

    @PutMapping("/candidates/{id}/pay")
    @PreAuthorize("hasAuthority('hiring:manage') and hasAuthority('hiring:pay')")
    @Operation(summary = "Set the pay offered, a month (with the version seen)")
    public CandidateDetail pay(@PathVariable UUID id, @Valid @RequestBody PayRequest request) {
        return service.setPay(id, request);
    }

    @PostMapping("/candidates/{id}/offer")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('hiring:manage') and hasAuthority('hiring:pay')")
    @Operation(summary = "Issue an offer letter (a Selected candidate, or a new version for Offer sent)")
    public CandidateDetail offer(@PathVariable UUID id, @Valid @RequestBody OfferRequest request) {
        return letters.offer(id, request);
    }

    @GetMapping("/staff/{id}/letters")
    @PreAuthorize("hasAuthority('hiring:manage') and hasAuthority('staff:read')")
    @Operation(summary = "A staff member's hiring letters, newest first")
    public List<LetterView> staffLetters(@PathVariable UUID id) {
        return letters.staffLetters(id);
    }

    @PostMapping("/staff/{id}/joining-letter")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('hiring:manage') and hasAuthority('staff:read')")
    @Operation(summary = "Issue a joining letter for a staff member working here now")
    public List<LetterView> joiningLetter(@PathVariable UUID id, @Valid @RequestBody JoiningRequest request) {
        return letters.joining(id, request);
    }

    @PostMapping("/staff/{id}/experience-certificate")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('hiring:manage') and hasAuthority('staff:read')")
    @Operation(summary = "Issue an experience certificate from the staff record (working here, or left with a last working day)")
    public List<LetterView> experience(@PathVariable UUID id, @Valid @RequestBody ExperienceRequest request) {
        return letters.experience(id, request);
    }

    @GetMapping("/letters/{id}/pdf")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "A hiring letter as issued, as a PDF (an offer letter needs hiring:pay)")
    public ResponseEntity<byte[]> letter(@PathVariable UUID id) {
        LetterFile file = letters.pdf(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .body(file.pdf());
    }

    @GetMapping("/candidates")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Candidates, newest first; by name, phone or post, by stage, and by where they came from")
    public PageResponse<CandidateView> list(@RequestParam(required = false) String q,
                                            @RequestParam(required = false) HiringStage stage,
                                            @RequestParam(required = false) CandidateSource source,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "25") int size) {
        return service.list(q, stage, source, page, size);
    }

    @GetMapping("/candidates/counts")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "How many candidates are at each stage")
    public Counts counts() {
        return service.counts();
    }

    @GetMapping("/candidates/{id}")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "A candidate and their interview rounds")
    public CandidateDetail get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/candidates")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Add a candidate")
    public CandidateDetail add(@Valid @RequestBody CandidateRequest request) {
        return service.add(request);
    }

    @PutMapping("/candidates/{id}")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Change a candidate's details (with the version seen; 409 if someone changed it since)")
    public CandidateDetail update(@PathVariable UUID id, @Valid @RequestBody CandidateRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/candidates/{id}/stage")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Move a candidate to another stage (with the version seen)")
    public CandidateDetail stage(@PathVariable UUID id, @Valid @RequestBody StageRequest request) {
        return service.changeStage(id, request);
    }

    @DeleteMapping("/candidates/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Delete a candidate who has not joined")
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }

    @PostMapping("/candidates/{id}/rounds")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Add an interview round")
    public CandidateDetail addRound(@PathVariable UUID id, @Valid @RequestBody RoundRequest request) {
        return service.addRound(id, request);
    }

    @PutMapping("/rounds/{id}")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Change an interview round")
    public CandidateDetail updateRound(@PathVariable UUID id, @Valid @RequestBody RoundRequest request) {
        return service.updateRound(id, request);
    }

    @DeleteMapping("/rounds/{id}")
    @PreAuthorize("hasAuthority('hiring:manage')")
    @Operation(summary = "Delete an interview round")
    public CandidateDetail deleteRound(@PathVariable UUID id) {
        return service.deleteRound(id);
    }
}
