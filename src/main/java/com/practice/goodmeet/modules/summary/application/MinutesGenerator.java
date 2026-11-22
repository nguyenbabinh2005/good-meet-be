package com.practice.goodmeet.modules.summary.application;

import com.practice.goodmeet.modules.summary.domain.MinutesContent;
import com.practice.goodmeet.modules.transcript.contract.TranscriptLine;
import java.util.List;

public interface MinutesGenerator {

  GeneratedMinutes generate(String meetingTitle, List<TranscriptLine> lines);

  record GeneratedMinutes(String summaryText, MinutesContent content) {}
}
