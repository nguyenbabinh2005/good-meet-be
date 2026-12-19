package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import com.practice.goodmeet.modules.identity.domain.Permission;
import com.practice.goodmeet.modules.identity.domain.PermissionRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
class JpaPermissionRepository implements PermissionRepository {

  private final SpringDataPermissionRepository repository;

  JpaPermissionRepository(SpringDataPermissionRepository repository) {
    this.repository = repository;
  }

  @Override
  public Permission save(Permission permission) {
    return toDomain(
        repository.save(
            new PermissionEntity(permission.id(), permission.code(), permission.description())));
  }

  @Override
  public Optional<Permission> findByCode(String code) {
    return repository.findByCode(code).map(JpaPermissionRepository::toDomain);
  }

  @Override
  public List<Permission> findAll() {
    return repository.findAll().stream().map(JpaPermissionRepository::toDomain).toList();
  }

  private static Permission toDomain(PermissionEntity entity) {
    return new Permission(entity.getId(), entity.getCode(), entity.getDescription());
  }
}
