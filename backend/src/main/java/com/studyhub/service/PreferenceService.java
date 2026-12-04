package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.common.JsonCodec;
import com.studyhub.model.AppPreferenceEntity;
import com.studyhub.repository.AppPreferenceRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class PreferenceService {

	private final AppPreferenceRepository repository;
	private final JsonCodec jsonCodec;

	@Transactional(readOnly = true)
	public Map<String, JsonNode> listAll() {
		String userId = AuthContext.requireUserId();
		Map<String, JsonNode> result = new LinkedHashMap<>();
		for (AppPreferenceEntity entity : repository.findByOwnerUserId(userId)) {
			result.put(entity.getPrefKey(), jsonCodec.readTree(entity.getPrefValueJson()));
		}
		return result;
	}

	@Transactional(readOnly = true)
	public JsonNode get(String key) {
		String userId = AuthContext.requireUserId();
		return repository.findByOwnerUserIdAndPrefKey(userId, key)
				.map(e -> jsonCodec.readTree(e.getPrefValueJson()))
				.orElse(null);
	}

	@Transactional
	public JsonNode put(String key, JsonNode value) {
		String userId = AuthContext.requireUserId();
		AppPreferenceEntity entity = repository.findByOwnerUserIdAndPrefKey(userId, key)
				.orElseGet(() -> AppPreferenceEntity.builder()
						.id(userId + "::" + key)
						.ownerUserId(userId)
						.prefKey(key)
						.build());
		entity.setPrefValueJson(jsonCodec.write(value));
		repository.save(entity);
		return value;
	}
}
