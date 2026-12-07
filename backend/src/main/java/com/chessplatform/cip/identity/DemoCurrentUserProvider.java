package com.chessplatform.cip.identity;

import org.springframework.stereotype.Component;

@Component
public class DemoCurrentUserProvider implements CurrentUserProvider {

	private final AppUserRepository userRepository;

	public DemoCurrentUserProvider(AppUserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	public AppUserEntity getCurrentUser() {
		return userRepository.findFirstByDemoTrue()
				.orElseThrow(() -> new IllegalStateException("El usuario demo no ha sido sembrado."));
	}
}