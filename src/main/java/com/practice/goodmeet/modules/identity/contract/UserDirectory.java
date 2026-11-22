package com.practice.goodmeet.modules.identity.contract;

import java.util.Optional;
import java.util.UUID;

public interface UserDirectory {

  Optional<String> findEmail(UUID userId);
}
