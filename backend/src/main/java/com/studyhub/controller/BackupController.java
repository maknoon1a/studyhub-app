package com.studyhub.controller;

import com.studyhub.common.BaseResponse;
import com.studyhub.service.BackupService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/backup")
@RequiredArgsConstructor
public class BackupController {

	private final BackupService backupService;

	@GetMapping
	public BaseResponse<Map<String, Object>> exportAll() {
		return BaseResponse.ok(backupService.exportBackup());
	}

	@PostMapping("/restore")
	public BaseResponse<Map<String, Integer>> restoreAll(@RequestBody JsonNode backupEnvelope) {
		return BaseResponse.ok("Backup berhasil dipulihkan", backupService.restoreBackup(backupEnvelope));
	}
}
