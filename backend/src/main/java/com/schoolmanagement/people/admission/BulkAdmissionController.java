package com.schoolmanagement.people.admission;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Preview;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bulk admission from an Excel file (STEP 2B-b), for whoever may admit a
 * student. The school is the caller's; the section is looked up within it.
 */
@RestController
@RequestMapping("/api/v1/students/bulk")
@Tag(name = "Bulk admission", description = "Admit a section's students from an Excel file")
public class BulkAdmissionController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final BulkAdmissionService service;

    public BulkAdmissionController(BulkAdmissionService service) {
        this.service = service;
    }

    @GetMapping("/sample")
    @PreAuthorize("hasAuthority('student:create')")
    @Operation(summary = "The sample file: the columns, an example row and instructions")
    public ResponseEntity<byte[]> sample() {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(AdmissionSample.FILE_NAME).build().toString())
                .body(service.sample());
    }

    @PostMapping(path = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('student:create')")
    @Operation(summary = "Check a file without saving anything: every row's problems, and parents already on file")
    public ResponseEntity<Preview> preview(@RequestParam("file") MultipartFile file,
                                           @RequestParam("sectionId") UUID sectionId,
                                           @RequestParam(name = "admissionDate", required = false)
                                           @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate admissionDate)
            throws IOException {
        return ResponseEntity.ok(service.preview(sectionId, admissionDate, file.getBytes()));
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('student:create')")
    @Operation(summary = "Admit every row of the previewed file, all or nothing")
    public ResponseEntity<Result> importFile(@RequestParam("file") MultipartFile file,
                                             @RequestParam("sectionId") UUID sectionId,
                                             @RequestParam(name = "admissionDate", required = false)
                                             @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate admissionDate,
                                             @RequestParam("fileHash") String fileHash,
                                             @RequestParam(name = "link", required = false) List<String> link)
            throws IOException {
        return ResponseEntity.ok(service.importFile(sectionId, admissionDate, file.getBytes(), fileHash, links(link)));
    }

    /** "9845012345=<guardian id>": a parent in the file, and who on file the clerk said it is. */
    private static Map<String, UUID> links(List<String> link) {
        Map<String, UUID> links = new LinkedHashMap<>();
        if (link == null) {
            return links;
        }
        for (String pair : link) {
            int at = pair.indexOf('=');
            try {
                if (at < 1 || links.put(pair.substring(0, at), UUID.fromString(pair.substring(at + 1))) != null) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException malformed) {
                throw new BusinessRuleException("A parent choice could not be read. Preview the file again.");
            }
        }
        return links;
    }
}
