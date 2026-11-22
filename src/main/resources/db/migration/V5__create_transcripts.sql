CREATE TABLE transcripts
(
    id             UUID         NOT NULL,
    meeting_id     UUID         NOT NULL,
    session_id     UUID         NOT NULL,
    participant_id UUID         NOT NULL,
    speaker_name   VARCHAR(100) NOT NULL,
    content        TEXT         NOT NULL,
    language       VARCHAR(20),
    spoken_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT pk_transcripts PRIMARY KEY (id),
    CONSTRAINT fk_transcripts_meeting FOREIGN KEY (meeting_id) REFERENCES meetings (id),
    CONSTRAINT fk_transcripts_session FOREIGN KEY (session_id) REFERENCES meeting_sessions (id),
    CONSTRAINT fk_transcripts_participant FOREIGN KEY (participant_id) REFERENCES participants (id)
);

CREATE INDEX ix_transcripts_meeting_spoken_at ON transcripts (meeting_id, spoken_at);
