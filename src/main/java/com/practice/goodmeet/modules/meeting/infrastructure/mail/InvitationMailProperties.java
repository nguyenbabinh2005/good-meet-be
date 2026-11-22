package com.practice.goodmeet.modules.meeting.infrastructure.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("application.mail")
public record InvitationMailProperties(String from, String meetingBaseUrl, String timeZone) {}
