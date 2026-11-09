package com.schoolmanagement.platform.demo;

import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.ErrorCode;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/**
 * The demo school's history (owner, 2026-11-09, V59): every rebuild and every
 * cleanup, with how many copies a cleanup deleted. A RUNNING rebuild row is
 * also the lock: the database allows only one, so a second rebuild is told
 * one is already running. Platform data, outside every school's boundary.
 */
@Component
public class DemoHistory {

    public enum StartedBy { NIGHTLY, BY_HAND, TEST }

    public record Entry(long id, String kind, String status, String startedBy, String doneBy, Instant startedAt,
                        Instant finishedAt, String demoId, Integer deletedCount, String detail) {
    }

    private final JdbcTemplate jdbc;

    public DemoHistory(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Takes the lock: a RUNNING rebuild row. Refused while another rebuild runs. */
    public long startRebuild(StartedBy by, String doneBy) {
        try {
            Long id = jdbc.queryForObject("INSERT INTO demo_builds (kind, status, started_by, done_by)"
                    + " VALUES ('REBUILD', 'RUNNING', ?, ?) RETURNING id", Long.class, by.name(), doneBy);
            return id == null ? -1 : id;
        } catch (DuplicateKeyException running) {
            throw new AlreadyRunningException();
        }
    }

    /** Ends the rebuild and releases the lock. */
    public void finishRebuild(long id, boolean done, Long schoolId, String demoId, String detail) {
        jdbc.update("UPDATE demo_builds SET status = ?, finished_at = now(), school_id = ?, demo_id = ?, detail = ?"
                + " WHERE id = ? AND status = 'RUNNING'", done ? "DONE" : "FAILED", schoolId, demoId, clip(detail), id);
    }

    /** One cleanup: DONE with the number deleted, or REFUSED with the reason. */
    public void recordCleanup(StartedBy by, String doneBy, String status, int deleted, String detail) {
        jdbc.update("INSERT INTO demo_builds (kind, status, started_by, done_by, finished_at, deleted_count, detail)"
                + " VALUES ('CLEANUP', ?, ?, ?, now(), ?, ?)", status, by.name(), doneBy, deleted, clip(detail));
    }

    public boolean running() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM demo_builds WHERE status = 'RUNNING'", Integer.class);
        return n != null && n > 0;
    }

    public List<Entry> latest(int limit) {
        return jdbc.query("SELECT id, kind, status, started_by, done_by, started_at, finished_at, demo_id, deleted_count, detail"
                + " FROM demo_builds ORDER BY started_at DESC, id DESC LIMIT ?", (rs, i) -> new Entry(
                rs.getLong("id"), rs.getString("kind"), rs.getString("status"), rs.getString("started_by"),
                rs.getString("done_by"), instant(rs.getTimestamp("started_at")), instant(rs.getTimestamp("finished_at")),
                rs.getString("demo_id"), (Integer) rs.getObject("deleted_count"), rs.getString("detail")), limit);
    }

    /** A restart stops a rebuild halfway: it is written down as failed, which frees the lock. */
    @EventListener(ApplicationReadyEvent.class)
    public void closeInterrupted() {
        jdbc.update("UPDATE demo_builds SET status = 'FAILED', finished_at = now(),"
                + " detail = coalesce(detail || ' ', '') || 'Stopped by a server restart.' WHERE status = 'RUNNING'");
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private static String clip(String s) {
        return s == null || s.length() <= 2000 ? s : s.substring(0, 2000);
    }

    /** 409: one rebuild at a time. */
    public static class AlreadyRunningException extends ApiException {
        public AlreadyRunningException() {
            super(HttpStatus.CONFLICT, ErrorCode.BUSINESS_RULE_VIOLATION,
                    "A demo rebuild is already running. Please wait for it to finish.");
        }
    }
}
