package com.studyhub.controller;

import com.studyhub.common.BaseResponse;
import com.studyhub.service.PreferenceService;
import com.studyhub.service.SeedService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequiredArgsConstructor
public class SettingsController {

	private final PreferenceService preferenceService;
	private final SeedService seedService;

	@GetMapping("/api/preferences")
	public BaseResponse<Map<String, JsonNode>> listPreferences() {
		return BaseResponse.ok(preferenceService.listAll());
	}

	@PutMapping("/api/preferences/{key}")
	public BaseResponse<JsonNode> putPreference(@PathVariable String key, @RequestBody JsonNode value) {
		return BaseResponse.ok(preferenceService.put(key, value));
	}

	@PostMapping("/api/settings/reset-seed")
	public BaseResponse<Void> resetSeed() {
		seedService.resetCurrentUserToSeedData();
		return BaseResponse.ok("Data akun dikembalikan ke data bawaan", null);
	}
}
