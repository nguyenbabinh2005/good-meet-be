package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "permissions")
class PermissionEntity {

  @Id private UUID id;

  @Column(name = "code", nullable = false, length = 100)
  private String code;

  @Column(name = "description", length = 200)
  private String description;

  protected PermissionEntity() {}

  PermissionEntity(UUID id, String code, String description) {
    this.id = id;
    this.code = code;
    this.description = description;
  }

  UUID getId() {
    return id;
  }

  String getCode() {
    return code;
  }

  String getDescription() {
    return description;
  }
}
