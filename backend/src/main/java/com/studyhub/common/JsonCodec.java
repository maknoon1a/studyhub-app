package com.studyhub.common;

import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class JsonCodec {

	private final ObjectMapper objectMapper;

	public String write(Object value) {
		if (value == null) return "null";
		return objectMapper.writeValueAsString(value);
	}

	public JsonNode readTree(String json) {
		if (json == null || json.isBlank()) return objectMapper.nullNode();
		return objectMapper.readTree(json);
	}

	public List<String> readStringList(String json) {
		if (json == null || json.isBlank()) return Collections.emptyList();
		return objectMapper.readValue(json, new TypeReference<List<String>>() {});
	}

	public <T> T readValue(String json, TypeReference<T> typeRef) {
		return objectMapper.readValue(json, typeRef);
	}

	public ObjectMapper mapper() {
		return objectMapper;
	}
}
