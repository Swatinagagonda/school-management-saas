package com.schoolmanagement.reports;

import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportTable;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

/**
 * The report hub (DSH-7).
 *
 * <p>One set of endpoints for every report rather than one per report. The
 * catalogue describes what can be run and what it takes, so the hub screen and
 * any future report are served without a new route.
 *
 * <p><strong>There is no {@code @PreAuthorize} on the two run endpoints.</strong>
 * They serve five reports that cost two different permissions, so an
 * annotation could only name the union -- letting an accountant reach an
 * academic report -- or the intersection, locking everyone out of everything.
 * {@code ReportService} checks the permission the requested report actually
 * declares. The catalogue endpoint is annotated, since listing is common to
 * both families and holding neither means there is nothing to list.
 */
@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports", description = "Parameterised reports with CSV export")
public class ReportController {

    private final ReportService reports;
    private final com.schoolmanagement.platform.school.PrintLetterheadService letterheads;

    public ReportController(ReportService reports,
                            com.schoolmanagement.platform.school.PrintLetterheadService letterheads) {
        this.reports = reports;
        this.letterheads = letterheads;
    }

    /**
     * The report as a PDF with the school's letterhead (owner, 2026-11-06). Same permission rule as running
     * it, since it runs it; same 1000-row cap as the screen.
     */
    @GetMapping("/{id}/pdf")
    @Operation(summary = "A report as a PDF with the school's letterhead; at most 1000 rows")
    public ResponseEntity<byte[]> pdf(@PathVariable String id, @RequestParam Map<String, String> parameters) {
        ReportTable table = reports.run(id, new ReportParameters(parameters));
        byte[] pdf = ReportPdf.write(letterheads.head(), table);
        String name = reports.filenameFor(id).replaceAll("\\.csv$", ".pdf");
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"%s\"".formatted(name))
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(pdf);
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('report:academic', 'report:financial', 'staff_attendance:read')")
    @Operation(summary = "Reports this user may run, with the parameters each one takes")
    public ResponseEntity<List<ReportDefinition>> catalogue() {
        return ResponseEntity.ok(reports.catalogue());
    }

    /**
     * Runs a report for the screen.
     *
     * <p>{@code @RequestParam Map} rather than a typed signature: each report
     * declares its own parameters in the catalogue, and a fixed parameter list
     * here would have to be the union of all of them -- growing with every
     * report and documenting none of them accurately.
     */
    @GetMapping("/{id}")
    @Operation(summary = "Run a report and return its table, capped at 1000 rows")
    public ResponseEntity<ReportTable> run(@PathVariable String id,
                                           @RequestParam Map<String, String> parameters) {
        return ResponseEntity.ok(reports.run(id, new ReportParameters(parameters)));
    }

    /** The same report as an Excel file, every row (owner, 2026-11-06: Excel now carries what the CSV did). */
    @GetMapping("/{id}/xlsx")
    @Operation(summary = "Stream a report as an Excel file; no row limit")
    public void xlsx(@PathVariable String id, @RequestParam Map<String, String> parameters, HttpServletResponse response) {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"%s\"".formatted(reports.filenameFor(id).replaceAll("\\.csv$", ".xlsx")));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        try {
            reports.exportXlsx(id, new ReportParameters(parameters), response.getOutputStream());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed streaming the %s Excel file".formatted(id), e);
        }
    }

    /**
     * Streams the same report as CSV, with no row cap.
     *
     * <p>Writes to the response inside the service call rather than returning
     * a body. {@code ReportService.exportCsv} explains why that is required
     * rather than merely convenient: both the tenant ThreadLocal and the
     * PostgreSQL row-level security setting end when the request thread and
     * its transaction do, and a deferred write would silently produce an empty
     * file.
     */
    @GetMapping("/{id}/export")
    @Operation(summary = "Stream a report as CSV; no row limit")
    public void export(@PathVariable String id,
                       @RequestParam Map<String, String> parameters,
                       HttpServletResponse response) {

        // Set before anything is written: once the first byte of the body is
        // out, the headers are committed and a later Content-Disposition is
        // ignored, so the browser renders the CSV instead of saving it.
        response.setContentType("text/csv; charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"%s\"".formatted(reports.filenameFor(id)));
        // The export reflects the moment it ran; a cached copy would be shown
        // as today's figures tomorrow.
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");

        try {
            reports.exportCsv(id, new ReportParameters(parameters), response.getOutputStream());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed streaming the %s export".formatted(id), e);
        }
    }
}
