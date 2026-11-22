package com.practice.goodmeet.modules.transcript.contract;

import java.time.Instant;
import java.util.UUID;

public record TranscriptLine(
    UUID participantId, String speakerName, String content, String language, Instant spokenAt) {}
