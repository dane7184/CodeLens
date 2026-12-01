CREATE TABLE analyses (
    id             UUID                     NOT NULL PRIMARY KEY,
    user_id        UUID                     NOT NULL,
    title          VARCHAR(200)             NOT NULL,
    language       VARCHAR(20)              NOT NULL,
    analysis_mode  VARCHAR(20)              NOT NULL,
    analysis_depth VARCHAR(20)              NOT NULL,
    source_code    TEXT                     NOT NULL,
    status         VARCHAR(20)              NOT NULL,
    stage          VARCHAR(30)              NOT NULL,
    summary        TEXT,
    -- Structured explanation (purpose, execution flow, components,
    -- recommendations, warnings) serialized as JSON.
    explanation    TEXT,
    corrected_code TEXT,
    issue_count    INTEGER                  NOT NULL DEFAULT 0,
    llm_provider   VARCHAR(50),
    llm_model      VARCHAR(100),
    static_tools   VARCHAR(200),
    error_message  VARCHAR(500),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at   TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_analyses_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_analyses_user_created ON analyses (user_id, created_at DESC);

CREATE TABLE analysis_issues (
    id             UUID         NOT NULL PRIMARY KEY,
    analysis_id    UUID         NOT NULL,
    sort_order     INTEGER      NOT NULL,
    title          VARCHAR(300) NOT NULL,
    category       VARCHAR(30)  NOT NULL,
    severity       VARCHAR(10)  NOT NULL,
    -- Null for rule-based findings, which do not carry a model confidence.
    confidence     DOUBLE PRECISION,
    -- Null when the location could not be established.
    start_line     INTEGER,
    end_line       INTEGER,
    description    TEXT         NOT NULL,
    root_cause     TEXT,
    impact         TEXT,
    suggested_fix  TEXT,
    corrected_code TEXT,
    -- AI, STATIC or MERGED (reported by both).
    source_type    VARCHAR(10)  NOT NULL,
    tool           VARCHAR(50),
    rule_id        VARCHAR(200),
    CONSTRAINT fk_analysis_issues_analysis FOREIGN KEY (analysis_id) REFERENCES analyses (id) ON DELETE CASCADE
);

CREATE INDEX idx_analysis_issues_analysis ON analysis_issues (analysis_id, sort_order);
