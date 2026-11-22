package com.practice.goodmeet.modules.summary.domain;

import java.util.List;

public record MinutesContent(
    List<String> discussionPoints, List<String> decisions, List<ActionItem> actionItems) {}
