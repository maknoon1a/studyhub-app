package com.studyhub.common;

import java.time.Instant;

public record BaseResponse<T>(
		int status,
		String message,
		Instant timestamp,
		T data
) {
	public static <T> BaseResponse<T> ok(T data) {
		return new BaseResponse<>(200, "OK", Instant.now(), data);
	}

	public static <T> BaseResponse<T> ok(String message, T data) {
		return new BaseResponse<>(200, message, Instant.now(), data);
	}

	public static <T> BaseResponse<T> created(String message, T data) {
		return new BaseResponse<>(201, message, Instant.now(), data);
	}

	public static <T> BaseResponse<T> error(int status, String message, T data) {
		return new BaseResponse<>(status, message, Instant.now(), data);
	}
}
