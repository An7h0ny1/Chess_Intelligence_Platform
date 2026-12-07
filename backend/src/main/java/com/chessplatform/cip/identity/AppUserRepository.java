package com.chessplatform.cip.identity;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUserEntity, UUID> {
	Optional<AppUserEntity> findFirstByDemoTrue();
	Optional<AppUserEntity> findByUsername(String username);
}