package com.studyhub.auth;

import com.studyhub.common.BaseResponse;
import com.studyhub.common.JsonCodec;
import com.studyhub.model.UserEntity;
import com.studyhub.repository.UserRepository;
import com.studyhub.service.AuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

	private final JwtService jwtService;
	private final UserRepository userRepository;
	private final AuthService authService;
	private final JsonCodec jsonCodec;

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain
	) throws ServletException, IOException {
		String path = request.getRequestURI();
		String method = request.getMethod();

		// Let CORS preflight, non-API, auth config/login/register, and public read-only media images through.
		if ("OPTIONS".equalsIgnoreCase(method)
				|| !path.startsWith("/api/")
				|| path.equals("/api/auth/config")
				|| path.equals("/api/auth/login")
				|| path.equals("/api/auth/register")
				|| ("GET".equalsIgnoreCase(method) && path.startsWith("/api/assets/") && path.length() > "/api/assets/".length())) {
			filterChain.doFilter(request, response);
			return;
		}

		try {
			String header = request.getHeader("Authorization");
			if (header == null || !header.startsWith("Bearer ")) {
				writeUnauthorized(response, "No active session found. Please sign in again.");
				return;
			}
			String token = header.substring("Bearer ".length()).trim();
			AuthContext.AuthPrincipal principal = jwtService.verify(token);
			if (principal == null) {
				writeUnauthorized(response, "Your session is invalid or has expired.");
				return;
			}
			UserEntity user = userRepository.findById(principal.userId()).orElse(null);
			if (user == null) {
				writeUnauthorized(response, "Your session is invalid or has expired.");
				return;
			}
			if (!user.isActive()) {
				writeUnauthorized(response, "This account has been deactivated by an administrator.");
				return;
			}
			AuthContext.set(principal);
			if (!path.equals("/api/auth/logout")) {
				authService.touchPresence(user.getId());
			}
			filterChain.doFilter(request, response);
		} finally {
			AuthContext.clear();
		}
	}

	private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.setContentType("application/json");
		String body = jsonCodec.write(BaseResponse.error(401, message, null));
		response.getWriter().write(body);
	}
}
