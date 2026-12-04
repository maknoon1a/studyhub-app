package com.studyhub.auth;

import com.studyhub.common.JsonCodec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class JwtService {

	private static final Base64.Encoder URL_ENC = Base64.getUrlEncoder().withoutPadding();
	private static final Base64.Decoder URL_DEC = Base64.getUrlDecoder();
	private static final String HEADER_B64 = URL_ENC.encodeToString(
			"{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

	private final byte[] secretBytes;
	private final long expirationDays;
	private final JsonCodec jsonCodec;

	public JwtService(
			@Value("${app.jwt.secret:studyhub-local-dev-secret-change-in-azure-production-min-32-chars}") String secret,
			@Value("${app.jwt.expiration-days:30}") long expirationDays,
			JsonCodec jsonCodec
	) {
		this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
		this.expirationDays = Math.max(1L, expirationDays);
		this.jsonCodec = jsonCodec;
	}

	public String issueToken(String userId, String username, String displayName) {
		Instant now = Instant.now();
		Instant exp = now.plus(expirationDays, ChronoUnit.DAYS);
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("sub", userId);
		payload.put("username", username);
		payload.put("name", displayName);
		payload.put("iat", now.getEpochSecond());
		payload.put("exp", exp.getEpochSecond());

		String payloadB64 = URL_ENC.encodeToString(jsonCodec.write(payload).getBytes(StandardCharsets.UTF_8));
		String signingInput = HEADER_B64 + "." + payloadB64;
		String sigB64 = URL_ENC.encodeToString(hmacSha256(signingInput));
		return signingInput + "." + sigB64;
	}

	public AuthContext.AuthPrincipal verify(String token) {
		if (token == null || token.isBlank()) return null;
		String[] parts = token.trim().split("\\.");
		if (parts.length != 3) return null;

		try {
			String signingInput = parts[0] + "." + parts[1];
			byte[] expectedSig = hmacSha256(signingInput);
			byte[] providedSig = URL_DEC.decode(parts[2]);
			if (!MessageDigest.isEqual(expectedSig, providedSig)) {
				return null;
			}
			String payloadJson = new String(URL_DEC.decode(parts[1]), StandardCharsets.UTF_8);
			JsonNode payload = jsonCodec.readTree(payloadJson);
			long exp = payload.path("exp").asLong(0L);
			if (exp <= Instant.now().getEpochSecond()) {
				return null;
			}
			String sub = payload.path("sub").asString("").trim();
			String username = payload.path("username").asString("").trim();
			String name = payload.path("name").asString("").trim();
			if (sub.isEmpty() || username.isEmpty()) return null;
			return new AuthContext.AuthPrincipal(sub, username, name.isEmpty() ? username : name);
		} catch (Exception ignored) {
			return null;
		}
	}

	private byte[] hmacSha256(String data) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
			return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
		} catch (Exception e) {
			throw new IllegalStateException("Failed to sign JWT", e);
		}
	}
}
