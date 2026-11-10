package com.schoolmanagement.platform.demo;

import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Deletes old demo copies, and nothing else (owner, 2026-11-09).
 *
 * <p>The rules, each checked in code and again by the database:
 * <ul>
 *   <li>only schools marked demo (the mark never changes, V58), with no SCH number;</li>
 *   <li>only copies made more than {@value #KEEP_DAYS} days ago;</li>
 *   <li>never the live copy (the newest ready one);</li>
 *   <li>the targets are counted first, and nothing is deleted if any is not a
 *       demo copy or there are more than {@value #MAX_PER_CLEANUP};</li>
 *   <li>a database trigger refuses deleting any school not marked demo (V59).</li>
 * </ul>
 * Every cleanup, refused or done, is written to the history with its count.
 * One copy is deleted in one transaction: it goes completely or not at all.
 */
@Component
public class DemoCleanup {

    private static final Logger log = LoggerFactory.getLogger(DemoCleanup.class);

    static final int KEEP_DAYS = 7;
    /** More than this at once is unusual (one copy a night): refused, for a person to look at. */
    static final int MAX_PER_CLEANUP = 10;

    /** Tables with school_id that are not the school's own data and must survive it. */
    private static final Set<String> KEEP_TABLES = Set.of("schools", "demo_builds");

    public record Result(String status, int deleted, String detail) {
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final DemoHistory history;

    public DemoCleanup(JdbcTemplate jdbc, TransactionTemplate tx, DemoHistory history) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.history = history;
    }

    /** The live copy: the newest ready demo school, or null when there is none. */
    public Long liveCopyId() {
        List<Long> ids = jdbc.queryForList("SELECT id FROM schools WHERE is_demo AND demo_ready_at IS NOT NULL"
                + " ORDER BY demo_ready_at DESC, demo_number DESC LIMIT 1", Long.class);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    /** Deletes demo copies older than {@value #KEEP_DAYS} days, never the live one; writes the history. */
    public Result cleanup(DemoHistory.StartedBy by, String doneBy, Instant now) {
        Long live = liveCopyId();
        Instant cutoff = now.minus(Duration.ofDays(KEEP_DAYS));
        List<Map<String, Object>> targets = jdbc.queryForList(
                "SELECT id, is_demo, school_number, demo_number FROM schools"
                        + " WHERE is_demo AND created_at < ? AND id IS DISTINCT FROM ? ORDER BY id",
                java.sql.Timestamp.from(cutoff), live);

        // Count first, and check every target, before anything is deleted.
        String refusal = null;
        if (targets.size() > MAX_PER_CLEANUP) {
            refusal = "%d old demo copies found, more than the %d expected; nothing deleted."
                    .formatted(targets.size(), MAX_PER_CLEANUP);
        }
        for (Map<String, Object> t : targets) {
            if (!isDemoCopy(t) || Objects.equals(t.get("id"), live)) {
                refusal = "A cleanup target was not an old demo copy; nothing deleted.";
            }
        }
        if (refusal != null) {
            history.recordCleanup(by, doneBy, "REFUSED", 0, refusal);
            log.error("Demo cleanup refused: {}", refusal);
            return new Result("REFUSED", 0, refusal);
        }

        int deleted = 0;
        for (Map<String, Object> t : targets) {
            Long id = ((Number) t.get("id")).longValue();
            try {
                deleteCopy(id);
                deleted++;
            } catch (RuntimeException failed) {
                String detail = "Deleted %d of %d old demo copies; stopped at one that could not be deleted (%s)."
                        .formatted(deleted, targets.size(), failed.getMessage());
                history.recordCleanup(by, doneBy, "FAILED", deleted, detail);
                log.error("Demo cleanup stopped", failed);
                return new Result("FAILED", deleted, detail);
            }
        }
        String detail = deleted == 0 ? "No demo copies older than %d days.".formatted(KEEP_DAYS)
                : "Deleted %d demo cop%s older than %d days.".formatted(deleted, deleted == 1 ? "y" : "ies", KEEP_DAYS);
        history.recordCleanup(by, doneBy, "DONE", deleted, detail);
        return new Result("DONE", deleted, detail);
    }

    /**
     * Deletes every half-built copy (demo-marked, never ready) left by an
     * earlier failed or interrupted build. Called only by a rebuild, under its
     * lock, so no copy is being built at the time. A half-built copy was never
     * live: the demo door opens ready copies only.
     *
     * @return how many were removed
     */
    public int removeHalfBuilt() {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id, is_demo, school_number, demo_number FROM schools"
                + " WHERE is_demo AND demo_ready_at IS NULL ORDER BY id");
        int removed = 0;
        for (Map<String, Object> row : rows) {
            if (!isDemoCopy(row)) {
                continue;
            }
            Long id = ((Number) row.get("id")).longValue();
            try {
                deleteCopy(id);
                removed++;
            } catch (RuntimeException failed) {
                log.error("Could not remove half-built demo copy {}", id, failed);
            }
        }
        return removed;
    }

    /**
     * Deletes one demo copy and everything in it, in one transaction. Refuses a
     * school not marked demo, one with an SCH number, and the live copy.
     */
    public void deleteCopy(long schoolId) {
        Map<String, Object> row = jdbc.queryForList(
                "SELECT id, is_demo, school_number, demo_number FROM schools WHERE id = ?", schoolId)
                .stream().findFirst().orElseThrow(() -> new IllegalStateException("No school " + schoolId));
        if (!isDemoCopy(row)) {
            throw new IllegalStateException("School " + schoolId + " is not a demo copy; it is never deleted");
        }
        if (Objects.equals(liveCopyId(), schoolId)) {
            throw new IllegalStateException("School " + schoolId + " is the live demo copy; it is never deleted");
        }

        TenantContext.runAs(schoolId, () -> tx.executeWithoutResult(status -> jdbc.execute((ConnectionCallback<Void>) c -> {
            deleteAll(c, schoolId);
            return null;
        })));
        log.info("Deleted demo copy {}", schoolId);
    }

    static boolean isDemoCopy(Map<String, Object> row) {
        return Boolean.TRUE.equals(row.get("is_demo")) && row.get("school_number") == null && row.get("demo_number") != null;
    }

    private void deleteAll(Connection c, long schoolId) throws SQLException {
        // Rows that hang off this school's users and roles but carry no school_id.
        update(c, "DELETE FROM refresh_tokens WHERE user_id IN (SELECT id FROM users WHERE school_id = ?)", schoolId);
        update(c, "DELETE FROM password_reset_tokens WHERE user_id IN (SELECT id FROM users WHERE school_id = ?)", schoolId);
        update(c, "DELETE FROM user_roles WHERE user_id IN (SELECT id FROM users WHERE school_id = ?)", schoolId);
        update(c, "DELETE FROM role_permissions WHERE role_id IN (SELECT id FROM roles WHERE school_id = ?)", schoolId);

        // Every table with the school's rows, in whatever order the links allow:
        // a table still referenced is tried again on the next pass.
        Set<String> remaining = new LinkedHashSet<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT k.table_name FROM information_schema.columns k"
                + " JOIN information_schema.tables t ON t.table_schema = k.table_schema AND t.table_name = k.table_name"
                + " WHERE k.table_schema = 'public' AND k.column_name = 'school_id' AND t.table_type = 'BASE TABLE'"
                // Append-only tables (the audit log, online payments, mark corrections) refuse
                // deletes from the app; their rows go with the school row, below.
                + " AND has_table_privilege(current_user, format('%I.%I', k.table_schema, k.table_name), 'DELETE')"
                + " ORDER BY k.table_name")) {
            var rs = ps.executeQuery();
            while (rs.next()) {
                if (!KEEP_TABLES.contains(rs.getString(1))) {
                    remaining.add(rs.getString(1));
                }
            }
        }
        SQLException last = null;
        while (!remaining.isEmpty()) {
            List<String> done = new ArrayList<>();
            for (String table : remaining) {
                Savepoint sp = c.setSavepoint();
                try {
                    update(c, "DELETE FROM \"" + table.replace("\"", "") + "\" WHERE school_id = ?", schoolId);
                    c.releaseSavepoint(sp);
                    done.add(table);
                } catch (SQLException linked) {
                    c.rollback(sp);
                    last = linked;
                }
            }
            if (done.isEmpty()) {
                // The rest are held by rows only the school's own delete can remove
                // (the append-only tables): it removes them all in one statement.
                log.info("Demo copy {}: {} left to go with the school row", schoolId, remaining);
                break;
            }
            remaining.removeAll(done);
        }

        // Last, the school itself -- only as a demo copy; the trigger checks again.
        // Everything still linked to it goes with it, or nothing does.
        int gone;
        try {
            gone = update(c, "DELETE FROM schools WHERE id = ? AND is_demo AND school_number IS NULL", schoolId);
        } catch (SQLException failed) {
            throw new IllegalStateException("Could not delete demo copy " + schoolId
                    + (remaining.isEmpty() ? "" : " (still linked: " + remaining + ")"), last == null ? failed : last);
        }
        if (gone != 1) {
            throw new IllegalStateException("Demo copy " + schoolId + " was not deleted");
        }
    }

    private static int update(Connection c, String sql, long schoolId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, schoolId);
            return ps.executeUpdate();
        }
    }
}
