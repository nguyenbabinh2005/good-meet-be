package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDataRoleRepository extends JpaRepository<RoleEntity, UUID> {

  @Query("SELECT r FROM RoleEntity r WHERE upper(r.name) = upper(:name)")
  Optional<RoleEntity> findByName(@Param("name") String name);
}
