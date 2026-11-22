CREATE TABLE recordings
(
    id                        UUID         NOT NULL,
    meeting_id                UUID         NOT NULL,
    session_id                UUID         NOT NULL,
    started_by_participant_id UUID         NOT NULL,
    egress_id                 VARCHAR(100) NOT NULL,
    status                    VARCHAR(20)  NOT NULL,
    file_location             VARCHAR(500) NOT NULL,
    started_at                TIMESTAMPTZ  NOT NULL,
    ended_at                  TIMESTAMPTZ,
    CONSTRAINT pk_recordings PRIMARY KEY (id),
    CONSTRAINT fk_recordings_meeting FOREIGN KEY (meeting_id) REFERENCES meetings (id),
    CONSTRAINT fk_recordings_session FOREIGN KEY (session_id) REFERENCES meeting_sessions (id),
    CONSTRAINT fk_recordings_started_by FOREIGN KEY (started_by_participant_id) REFERENCES participants (id),
    CONSTRAINT uq_recordings_egress UNIQUE (egress_id),
    CONSTRAINT ck_recordings_status CHECK (status IN ('RECORDING', 'COMPLETED', 'FAILED'))
);

CREATE INDEX ix_recordings_meeting_started_at ON recordings (meeting_id, started_at DESC);
