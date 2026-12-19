package com.practice.goodmeet.modules.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "roles")
class RoleEntity {

  @Id private UUID id;

  @Column(name = "name", nullable = false, length = 50)
  private String name;

  @Column(name = "description", length = 200)
  private String description;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected RoleEntity() {}

  RoleEntity(UUID id, String name, String description, Instant createdAt) {
    this.id = id;
    this.name = name;
    this.description = description;
    this.createdAt = createdAt;
  }

  UUID getId() {
    return id;
  }

  String getName() {
    return name;
  }

  String getDescription() {
    return description;
  }

  Instant getCreatedAt() {
    return createdAt;
  }
}
