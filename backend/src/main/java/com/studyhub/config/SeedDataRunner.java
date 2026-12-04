package com.studyhub.config;

import com.studyhub.service.SeedService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SeedDataRunner implements ApplicationRunner {

	private final SeedService seedService;

	@Override
	public void run(ApplicationArguments args) {
		seedService.seedSharedAssetsIfMissing();
	}
}
