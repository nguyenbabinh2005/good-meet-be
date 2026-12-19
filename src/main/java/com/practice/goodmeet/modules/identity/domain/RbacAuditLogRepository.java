package com.practice.goodmeet.modules.identity.domain;

import java.util.List;

public interface RbacAuditLogRepository {

  RbacAuditLog save(RbacAuditLog log);

  List<RbacAuditLog> findAllOrderByCreatedAtDesc();
}
