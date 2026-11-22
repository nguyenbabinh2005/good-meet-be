package com.practice.goodmeet.modules.identity.application;

import com.practice.goodmeet.modules.identity.contract.UserDirectory;
import com.practice.goodmeet.modules.identity.domain.User;
import com.practice.goodmeet.modules.identity.domain.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class UserDirectoryService implements UserDirectory {

  private final UserRepository userRepository;

  UserDirectoryService(UserRepository userRepository) {
    this.userRepository = userRepository;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<String> findEmail(UUID userId) {
    return userRepository.findById(userId).map(User::email);
  }
}
