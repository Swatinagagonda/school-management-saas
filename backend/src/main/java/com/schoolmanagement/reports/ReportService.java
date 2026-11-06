package com.schoolmanagement.reports;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportTable;
import com.schoolmanagement.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The report hub: the catalogue, the JSON runner and the CSV exporter.
 *
 * <h2>Why the transaction wraps the download</h2>
 *
 * <p>{@link #exportCsv} is annotated {@code @Transactional} and writes to the
 * response inside it. That looks like holding a transaction open for the
 * length of a network transfer, which is normally something to avoid, and
 * here it is load-bearing for two independent reasons.
 *
 * <p><strong>Row-level security is transaction-scoped.</strong>
 * {@code TenantAwareTransactionManager} publishes the school with
 * {@code set_config('app.current_school', ..., true)} -- the {@code true} is
 * {@code is_local}, so the setting dies with the transaction. Stream rows
 * after it commits and every policy compares against NULL, which matches no
 * rows: the download would succeed and be empty.
 *
 * <p><strong>The tenant lives in a ThreadLocal.</strong> The obvious Spring
 * answer, returning a {@code StreamingResponseBody}, runs the body on a
 * different thread after the controller returns.
 * {@code TenantContext} would be unset there, so the transaction manager would
 * publish nothing -- the same empty file, arrived at by a second route. The
 * controller therefore hands its {@code OutputStream} to this method and the
 * whole export happens on the request thread, before the response completes.
 *
 * <p>Both failures are silent and identical from the outside: a valid CSV with
 * a header and no rows. That is the argument for the shape of this class.
 */
@Service
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    private final Map<String, Report> reports;
    private final CurrentUser currentUser;

    /**
     * Spring injects every {@link Report} bean. The map is built once and
     * keyed by id, so a new report needs no registration step that somebody
     * could forget.
     */
    public ReportService(List<Report> discovered, CurrentUser currentUser) {
        this.currentUser = currentUser;
        this.reports = new LinkedHashMap<>();

        discovered.stream()
                .sorted(Comparator.comparing(report -> report.definition().name()))
                .forEach(report -> reports.put(report.definition().id(), report));

        log.info("Report catalogue: {}", reports.keySet());
    }

    /**
     * The reports this caller may actually run.
     *
     * <p>Filtered here rather than in the client. An accountant who cannot run
     * academic reports is not shown them, and a client that chose to render
     * them anyway would still be refused by {@link #require}.
     */
    @Transactional(readOnly = true)
    public List<ReportDefinition> catalogue() {
        return reports.values().stream()
                .map(Report::definition)
                .filter(definition -> currentUser.has(definition.permission()))
                .toList();
    }

    /** Column headers for a report, so the CSV and the screen agree. */
    public List<ReportColumn> columns(String id) {
        return require(id).columns();
    }

    /**
     * Runs a report for the screen.
     *
     * <p>Capped at {@link ReportTable#JSON_ROW_LIMIT}. The full result is what
     * the CSV is for, and the response says when it has been cut short rather
     * than letting a thousand rows pass for the whole answer.
     */
    @Transactional(readOnly = true)
    public ReportTable run(String id, ReportParameters parameters) {
        Report report = require(id);
        CollectingRowSink sink = new CollectingRowSink();

        report.produce(parameters, sink);

        return new ReportTable(
                report.definition().id(),
                report.definition().name(),
                report.columns(),
                sink.summaryItems(),
                sink.rows(),
                sink.total(),
                sink.truncated(),
                parameters.applied());
    }

    /**
     * Streams a report to the response as CSV. No row limit.
     *
     * <p>See the class comment for why this writes inside the transaction
     * rather than returning something for Spring to write later.
     */
    @Transactional(readOnly = true)
    public void exportCsv(String id, ReportParameters parameters, OutputStream out) {
        Report report = require(id);

        try (CsvWriter writer = new CsvWriter(out)) {
            report.produce(parameters, new CsvRowSink(writer, report.columns()));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed writing the %s export".formatted(id), e);
        }
    }

    /**
     * Streams a report as an Excel file with every row, as the CSV does (owner, 2026-11-06). Written inside
     * the transaction for the same reason as {@link #exportCsv}.
     */
    @Transactional(readOnly = true)
    public void exportXlsx(String id, ReportParameters parameters, OutputStream out) {
        Report report = require(id);
        try {
            org.dhatim.fastexcel.Workbook workbook = new org.dhatim.fastexcel.Workbook(out, "EasyFlowSchool", "1.0");
            String name = report.definition().name();
            org.dhatim.fastexcel.Worksheet sheet = workbook.newWorksheet(name.length() > 31 ? name.substring(0, 31) : name);
            report.produce(parameters, new XlsxRowSink(sheet, report.columns()));
            workbook.finish();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed writing the %s Excel file".formatted(id), e);
        }
    }

    /** The filename offered to the browser. */
    public String filenameFor(String id) {
        return "%s-%s.csv".formatted(id, java.time.LocalDate.now());
    }

    /**
     * Finds a report and checks the caller may run it.
     *
     * <p>The permission lives on the definition rather than in a
     * {@code @PreAuthorize} on the controller, because the controller has one
     * method for all five reports and they do not cost the same authority --
     * an annotation there could only express the union or the intersection,
     * and both are wrong.
     *
     * <p>An unknown id is a 404 and an unauthorised one a 403: the reports are
     * a fixed, published catalogue, so which ones exist is not a secret worth
     * hiding behind a misleading status.
     */
    private Report require(String id) {
        Report report = reports.get(id);

        if (report == null) {
            throw ResourceNotFoundException.of("Report", id);
        }
        if (!currentUser.has(report.definition().permission())) {
            throw new AccessDeniedException(
                    "Running the %s report requires %s"
                            .formatted(report.definition().name(),
                                    report.definition().permission()));
        }
        return report;
    }
}
