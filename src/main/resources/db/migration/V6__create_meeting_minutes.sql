CREATE TABLE meeting_minutes
(
    id            UUID        NOT NULL,
    meeting_id    UUID        NOT NULL,
    session_id    UUID        NOT NULL,
    status        VARCHAR(20) NOT NULL,
    summary_text  TEXT,
    content       JSONB,
    error_message TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_meeting_minutes PRIMARY KEY (id),
    CONSTRAINT fk_meeting_minutes_meeting FOREIGN KEY (meeting_id) REFERENCES meetings (id),
    CONSTRAINT fk_meeting_minutes_session FOREIGN KEY (session_id) REFERENCES meeting_sessions (id),
    CONSTRAINT uq_meeting_minutes_session UNIQUE (session_id),
    CONSTRAINT ck_meeting_minutes_status CHECK (status IN ('GENERATING', 'COMPLETED', 'FAILED'))
);

CREATE INDEX ix_meeting_minutes_meeting_created_at ON meeting_minutes (meeting_id, created_at DESC);
