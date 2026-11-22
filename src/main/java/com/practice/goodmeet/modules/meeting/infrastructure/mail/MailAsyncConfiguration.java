package com.practice.goodmeet.modules.meeting.infrastructure.mail;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

@Configuration(proxyBeanMethods = false)
@EnableAsync
class MailAsyncConfiguration {}
