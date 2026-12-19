package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import com.practice.goodmeet.modules.identity.domain.RbacAuditLog;
import com.practice.goodmeet.modules.identity.domain.RbacAuditLogRepository;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
class JpaRbacAuditLogRepository implements RbacAuditLogRepository {

  private final SpringDataRbacAuditLogRepository repository;

  JpaRbacAuditLogRepository(SpringDataRbacAuditLogRepository repository) {
    this.repository = repository;
  }

  @Override
  public RbacAuditLog save(RbacAuditLog log) {
    return toDomain(
        repository.save(
            new RbacAuditLogEntity(
                log.id(),
                log.actorUserId(),
                log.action(),
                log.targetUserId(),
                log.roleName(),
                log.permissionCode(),
                log.detail(),
                log.createdAt())));
  }

  @Override
  public List<RbacAuditLog> findAllOrderByCreatedAtDesc() {
    return repository.findAllByOrderByCreatedAtDesc().stream()
        .map(JpaRbacAuditLogRepository::toDomain)
        .toList();
  }

  private static RbacAuditLog toDomain(RbacAuditLogEntity entity) {
    return new RbacAuditLog(
        entity.getId(),
        entity.getActorUserId(),
        entity.getAction(),
        entity.getTargetUserId(),
        entity.getRoleName(),
        entity.getPermissionCode(),
        entity.getDetail(),
        entity.getCreatedAt());
  }
}
