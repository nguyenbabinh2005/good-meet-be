package com.practice.goodmeet.modules.identity.domain;

import java.util.List;
import java.util.Optional;

public interface PermissionRepository {

  Permission save(Permission permission);

  Optional<Permission> findByCode(String code);

  List<Permission> findAll();
}
