package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataRbacAuditLogRepository extends JpaRepository<RbacAuditLogEntity, UUID> {

  List<RbacAuditLogEntity> findAllByOrderByCreatedAtDesc();
}
