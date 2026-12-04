package com.studyhub.controller;

import com.studyhub.common.BaseResponse;
import com.studyhub.dto.DashboardDto;
import com.studyhub.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class DashboardController {

	private final DashboardService dashboardService;

	@GetMapping("/api/dashboard")
	public BaseResponse<DashboardDto> getDashboard() {
		return BaseResponse.ok(dashboardService.getDashboard());
	}
}
