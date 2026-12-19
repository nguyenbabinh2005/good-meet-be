package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataPermissionRepository extends JpaRepository<PermissionEntity, UUID> {

  @Query("SELECT p FROM PermissionEntity p WHERE lower(p.code) = lower(:code)")
  Optional<PermissionEntity> findByCode(@Param("code") String code);
}
