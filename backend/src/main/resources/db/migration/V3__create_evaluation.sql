CREATE TABLE evaluation_datasets (
    id                       VARCHAR(60)  NOT NULL PRIMARY KEY,
    sort_order               INTEGER      NOT NULL,
    title                    VARCHAR(200) NOT NULL,
    language                 VARCHAR(20)  NOT NULL,
    category                 VARCHAR(30)  NOT NULL,
    severity                 VARCHAR(10)  NOT NULL,
    source_code              TEXT         NOT NULL,
    expected_issue           TEXT         NOT NULL,
    expected_start_line      INTEGER      NOT NULL,
    expected_end_line        INTEGER      NOT NULL,
    corrected_reference_code TEXT         NOT NULL,
    -- JSON object: keyword groups that identify the defect, plus tolerated extras.
    match_rules              TEXT         NOT NULL,
    -- JSON object with regular expressions a valid fix must / must not match.
    fix_checks               TEXT         NOT NULL,
    expected_detected        BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE evaluation_runs (
    id                  UUID                     NOT NULL PRIMARY KEY,
    started_by          UUID,
    status              VARCHAR(20)              NOT NULL,
    total_cases         INTEGER                  NOT NULL,
    completed_cases     INTEGER                  NOT NULL DEFAULT 0,
    true_positives      INTEGER                  NOT NULL DEFAULT 0,
    false_positives     INTEGER                  NOT NULL DEFAULT 0,
    false_negatives     INTEGER                  NOT NULL DEFAULT 0,
    detection_rate      DOUBLE PRECISION,
    precision_score     DOUBLE PRECISION,
    f1_score            DOUBLE PRECISION,
    fixes_attempted     INTEGER                  NOT NULL DEFAULT 0,
    fixes_validated     INTEGER                  NOT NULL DEFAULT 0,
    fix_validation_rate DOUBLE PRECISION,
    llm_provider        VARCHAR(50),
    llm_model           VARCHAR(100),
    static_tools        VARCHAR(200),
    error_message       VARCHAR(500),
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at        TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_evaluation_runs_user FOREIGN KEY (started_by) REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_evaluation_runs_created ON evaluation_runs (created_at DESC);

CREATE TABLE evaluation_case_results (
    id               UUID         NOT NULL PRIMARY KEY,
    run_id           UUID         NOT NULL,
    dataset_id       VARCHAR(60)  NOT NULL,
    sort_order       INTEGER      NOT NULL,
    -- DETECTED, MISSED or ERROR.
    outcome          VARCHAR(20)  NOT NULL,
    reported_issues  INTEGER      NOT NULL DEFAULT 0,
    false_positives  INTEGER      NOT NULL DEFAULT 0,
    matched_title    VARCHAR(300),
    matched_start    INTEGER,
    matched_end      INTEGER,
    matched_source   VARCHAR(10),
    -- Null when fix validation was not attempted.
    fix_validated    BOOLEAN,
    fix_note         VARCHAR(500),
    -- JSON array describing every reported finding and how it was classified.
    findings         TEXT,
    error_message    VARCHAR(500),
    duration_ms      BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT fk_case_results_run FOREIGN KEY (run_id) REFERENCES evaluation_runs (id) ON DELETE CASCADE,
    CONSTRAINT fk_case_results_dataset FOREIGN KEY (dataset_id) REFERENCES evaluation_datasets (id) ON DELETE CASCADE
);

CREATE INDEX idx_case_results_run ON evaluation_case_results (run_id, sort_order);
