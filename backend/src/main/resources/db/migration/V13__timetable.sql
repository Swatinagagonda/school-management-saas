-- ==========================================================================
-- V13 -- Period slots and the weekly timetable.
--
-- The phase whose interesting work happens in the schema rather than in Java.
--
-- TTB-3 says a teacher cannot be double-booked. That is a CONCURRENCY rule:
-- two administrators editing two sections at the same moment can both read
-- "Mr Khan is free at Monday period 2", both decide it is safe, and both
-- write. An application check cannot see the other transaction's uncommitted
-- row, so it passes for both and the database ends up with a teacher in two
-- rooms at once. A unique index is evaluated by the one component that sees
-- everything, and the second writer gets an error instead of a clash.
--
-- So the rule lives in uq_teacher_slot below. The service turns the violation
-- into a readable 409 naming the conflict; it does not try to prevent it.
-- ==========================================================================


-- --------------------------------------------------------------------------
-- period_slots  (TTB-1)
--
-- The bell schedule: period 1 is 08:00-08:40, period 2 is 08:45-09:25, and so
-- on. Breaks are slots too -- a timetable that cannot show morning break has
-- to fake it with a gap, and then nobody can tell a break from an unassigned
-- period.
-- --------------------------------------------------------------------------
CREATE TABLE period_slots (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid           UUID         NOT NULL,

    school_id      BIGINT       NOT NULL,

    -- NULL means "the whole school". A single-campus school never has to
    -- think about campuses; a multi-campus one can give a second site its own
    -- bell schedule when its buses arrive later.
    campus_id      BIGINT,

    period_number  SMALLINT     NOT NULL,
    label          VARCHAR(40),
    start_time     TIME         NOT NULL,
    end_time       TIME         NOT NULL,
    is_break       BOOLEAN      NOT NULL DEFAULT FALSE,

    created_at     TIMESTAMPTZ  NOT NULL,
    created_by     VARCHAR(100),
    updated_at     TIMESTAMPTZ  NOT NULL,
    updated_by     VARCHAR(100),
    version        BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_period_slots_uuid UNIQUE (uuid),

    CONSTRAINT fk_period_slots_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_period_slots_campus FOREIGN KEY (campus_id)
        REFERENCES campuses (id) ON DELETE CASCADE,

    CONSTRAINT ck_period_slots_number CHECK (period_number > 0 AND period_number <= 20),
    CONSTRAINT ck_period_slots_times CHECK (end_time > start_time)
);

-- Uniqueness of (school, campus, period_number) needs TWO indexes, not one.
--
-- In SQL, NULL is not equal to NULL, so a plain UNIQUE over a nullable
-- campus_id would happily accept period 1 twice for the school-wide schedule.
-- Splitting it on the null-ness of campus_id is what actually enforces the
-- rule the design asks for.
CREATE UNIQUE INDEX uq_period_slots_campus
    ON period_slots (school_id, campus_id, period_number)
    WHERE campus_id IS NOT NULL;

CREATE UNIQUE INDEX uq_period_slots_schoolwide
    ON period_slots (school_id, period_number)
    WHERE campus_id IS NULL;

CREATE INDEX idx_period_slots_school ON period_slots (school_id);
-- The bell schedule is always read in bell order.
CREATE INDEX idx_period_slots_order ON period_slots (school_id, start_time);


-- --------------------------------------------------------------------------
-- timetable_entries  (TTB-2, TTB-3)
--
-- One cell of the weekly grid: this section, this weekday, this period.
--
-- Hard-deleted rather than soft-deleted, deliberately. A timetable is
-- current state, not a ledger: clearing a slot means the slot is free, and a
-- tombstone that still occupied its unique index would keep it occupied
-- forever. "Who removed period 3?" belongs in the audit log (V14), not in a
-- deleted_at column that every query and both unique rules would have to
-- remember to filter.
-- --------------------------------------------------------------------------
CREATE TABLE timetable_entries (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    uuid            UUID         NOT NULL,

    school_id       BIGINT       NOT NULL,
    session_id      BIGINT       NOT NULL,
    section_id      BIGINT       NOT NULL,

    -- ISO-8601: 1 = Monday .. 7 = Sunday, matching DayOfWeek.getValue() and
    -- attendance_settings.working_days, so no translation table is needed.
    day_of_week     SMALLINT     NOT NULL,
    period_slot_id  BIGINT       NOT NULL,

    subject_id      BIGINT       NOT NULL,
    -- Nullable: a school often schedules the subject before it knows who will
    -- teach it. An unstaffed period is a real, useful intermediate state.
    staff_id        BIGINT,
    room            VARCHAR(60),

    created_at      TIMESTAMPTZ  NOT NULL,
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ  NOT NULL,
    updated_by      VARCHAR(100),
    version         BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_timetable_entries_uuid UNIQUE (uuid),

    -- One subject per slot per section. Two would mean a class is in two
    -- lessons at once, which is the section-side twin of TTB-3.
    CONSTRAINT uq_timetable_section_slot
        UNIQUE (school_id, session_id, section_id, day_of_week, period_slot_id),

    CONSTRAINT fk_timetable_entries_school FOREIGN KEY (school_id)
        REFERENCES schools (id) ON DELETE CASCADE,
    CONSTRAINT fk_timetable_entries_session FOREIGN KEY (session_id)
        REFERENCES academic_sessions (id) ON DELETE CASCADE,
    CONSTRAINT fk_timetable_entries_section FOREIGN KEY (section_id)
        REFERENCES sections (id) ON DELETE CASCADE,
    CONSTRAINT fk_timetable_entries_slot FOREIGN KEY (period_slot_id)
        REFERENCES period_slots (id) ON DELETE RESTRICT,
    CONSTRAINT fk_timetable_entries_subject FOREIGN KEY (subject_id)
        REFERENCES subjects (id) ON DELETE RESTRICT,
    -- SET NULL, not CASCADE: a teacher leaving must empty their periods, not
    -- silently delete the lessons those periods represent.
    CONSTRAINT fk_timetable_entries_staff FOREIGN KEY (staff_id)
        REFERENCES staff (id) ON DELETE SET NULL,

    CONSTRAINT ck_timetable_entries_day CHECK (day_of_week BETWEEN 1 AND 7)
);

-- TTB-3, and the reason this phase exists.
--
-- Partial on staff_id IS NOT NULL, because the nulls are the unstaffed
-- periods and any number of those may share a slot. The moment a teacher is
-- named, the pair (teacher, slot) becomes unique across the whole session --
-- across every section, which is exactly the clash a per-section check would
-- never see.
CREATE UNIQUE INDEX uq_teacher_slot
    ON timetable_entries (school_id, session_id, staff_id, day_of_week, period_slot_id)
    WHERE staff_id IS NOT NULL;

CREATE INDEX idx_timetable_entries_school ON timetable_entries (school_id);
-- The section grid: one query, one index.
CREATE INDEX idx_timetable_entries_section
    ON timetable_entries (school_id, session_id, section_id, day_of_week);
-- The teacher grid (TTB-4), and the lookup behind every conflict message.
CREATE INDEX idx_timetable_entries_staff
    ON timetable_entries (school_id, session_id, staff_id, day_of_week);


-- ==========================================================================
-- Row-level security: the same four steps every tenant table gets.
-- ==========================================================================
DO $$
DECLARE
    tenant_table TEXT;
BEGIN
    FOREACH tenant_table IN ARRAY ARRAY[
        'period_slots', 'timetable_entries'
    ]
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', tenant_table);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', tenant_table);

        EXECUTE format($policy$
            CREATE POLICY tenant_isolation ON %I
                USING      (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
                WITH CHECK (school_id = NULLIF(current_setting('app.current_school', true), '')::BIGINT)
        $policy$, tenant_table);
    END LOOP;
END $$;
