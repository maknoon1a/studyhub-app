package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.common.ConflictException;
import com.studyhub.common.JsonCodec;
import com.studyhub.common.ResourceNotFoundException;
import com.studyhub.dto.CourseDtos.CourseDto;
import com.studyhub.dto.CourseDtos.CourseSectionDto;
import com.studyhub.dto.CourseDtos.CreateCourseRequest;
import com.studyhub.dto.CourseDtos.UpdateCourseRequest;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.QuizAttemptEntity;
import com.studyhub.model.UserCourseEntity;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import com.studyhub.repository.UserCourseRepository;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class CourseService {

	private final UserCourseRepository courseRepository;
	private final PracticePackageRepository packageRepository;
	private final QuizAttemptRepository attemptRepository;
	private final JsonCodec jsonCodec;

	@Transactional(readOnly = true)
	public List<CourseDto> listMyCourses() {
		String userId = AuthContext.requireUserId();
		return courseRepository.findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(userId)
				.stream()
				.map(this::toDto)
				.toList();
	}

	@Transactional
	public CourseDto create(CreateCourseRequest req) {
		String userId = AuthContext.requireUserId();
		String code = sanitizeCode(req.code());
		String name = req.name() == null ? "" : req.name().trim();
		if (name.isEmpty()) {
			throw new IllegalArgumentException("Nama mata kuliah wajib diisi.");
		}
		String slug = toSlug(code);
		if (courseRepository.existsByOwnerUserIdAndCodeIgnoreCase(userId, code)
				|| courseRepository.existsByOwnerUserIdAndSlugIgnoreCase(userId, slug)) {
			throw new ConflictException("Mata kuliah dengan kode \"" + code + "\" sudah ada.");
		}

		List<CourseSectionDto> sections = sanitizeSections(req.sections());
		List<UserCourseEntity> existing = courseRepository.findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(userId);
		int nextOrder = existing.stream().mapToInt(UserCourseEntity::getSortOrder).max().orElse(0) + 1;

		UserCourseEntity entity = UserCourseEntity.builder()
				.id("crs-" + UUID.randomUUID().toString().substring(0, 10))
				.ownerUserId(userId)
				.code(code)
				.slug(slug)
				.name(name)
				.sectionsJson(jsonCodec.write(sections))
				.active(true)
				.sortOrder(nextOrder)
				.build();

		return toDto(courseRepository.save(entity));
	}

	@Transactional
	public CourseDto update(String id, UpdateCourseRequest req) {
		String userId = AuthContext.requireUserId();
		UserCourseEntity entity = courseRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Mata kuliah tidak ditemukan."));

		String oldCode = entity.getCode();
		if (req.code() != null && !req.code().isBlank()) {
			String newCode = sanitizeCode(req.code());
			String newSlug = toSlug(newCode);
			if (!newCode.equalsIgnoreCase(oldCode)) {
				if (courseRepository.existsByOwnerUserIdAndCodeIgnoreCase(userId, newCode)
						|| courseRepository.existsByOwnerUserIdAndSlugIgnoreCase(userId, newSlug)) {
					throw new ConflictException("Kode mata kuliah \"" + newCode + "\" sudah dipakai.");
				}
				entity.setCode(newCode);
				entity.setSlug(newSlug);
				// Cascade course code rename cleanly to existing packages & attempts of this user
				List<PracticePackageEntity> pkgs = packageRepository
						.findByOwnerUserIdAndCourseIgnoreCaseOrderByCreatedAtAsc(userId, oldCode);
				for (PracticePackageEntity p : pkgs) {
					p.setCourse(newCode);
				}
				packageRepository.saveAll(pkgs);
				List<QuizAttemptEntity> atts = attemptRepository.findByOwnerUserIdAndCourseIgnoreCase(userId, oldCode);
				for (QuizAttemptEntity a : atts) {
					a.setCourse(newCode);
				}
				attemptRepository.saveAll(atts);
			}
		}

		if (req.name() != null) {
			String trimmed = req.name().trim();
			if (trimmed.isEmpty()) {
				throw new IllegalArgumentException("Nama mata kuliah tidak boleh kosong.");
			}
			entity.setName(trimmed);
		}
		if (req.sections() != null) {
			entity.setSectionsJson(jsonCodec.write(sanitizeSections(req.sections())));
		}
		if (req.active() != null) {
			entity.setActive(req.active());
		}

		return toDto(courseRepository.save(entity));
	}

	@Transactional
	public CourseDto setActive(String id, boolean active) {
		String userId = AuthContext.requireUserId();
		UserCourseEntity entity = courseRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Mata kuliah tidak ditemukan."));
		entity.setActive(active);
		return toDto(courseRepository.save(entity));
	}

	private String sanitizeCode(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("Kode mata kuliah wajib diisi.");
		}
		String cleaned = raw.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
		if (cleaned.length() < 2 || cleaned.length() > 24) {
			throw new IllegalArgumentException("Kode mata kuliah harus 2–24 karakter (huruf/angka).");
		}
		return cleaned;
	}

	private String toSlug(String raw) {
		String slug = raw.trim().toLowerCase(Locale.ROOT)
				.replaceAll("[^a-z0-9]+", "-")
				.replaceAll("^-+|-+$", "");
		if (slug.isEmpty()) {
			throw new IllegalArgumentException("Slug tidak valid.");
		}
		return slug;
	}

	private List<CourseSectionDto> sanitizeSections(List<CourseSectionDto> incoming) {
		if (incoming == null || incoming.isEmpty()) {
			return List.of(
					new CourseSectionDto("latihan-scele", "Latihan SCELE"),
					new CourseSectionDto("latihan-slide", "Latihan Slide")
			);
		}
		List<CourseSectionDto> out = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>();
		for (CourseSectionDto s : incoming) {
			if (s == null || s.label() == null || s.label().isBlank()) continue;
			String label = s.label().trim();
			String id = (s.id() != null && !s.id().isBlank()) ? toSlug(s.id()) : toSlug(label);
			if (seen.add(id)) {
				out.add(new CourseSectionDto(id, label));
			}
		}
		if (out.isEmpty()) {
			throw new IllegalArgumentException("Minimal harus ada 1 bagian/subsidebar latihan.");
		}
		return out;
	}

	public CourseDto toDto(UserCourseEntity e) {
		List<CourseSectionDto> sections = new ArrayList<>();
		JsonNode arr = jsonCodec.readTree(e.getSectionsJson());
		if (arr.isArray()) {
			for (JsonNode n : arr) {
				String sid = n.path("id").asString("").trim();
				String slabel = n.path("label").asString("").trim();
				if (!sid.isEmpty() && !slabel.isEmpty()) {
					sections.add(new CourseSectionDto(sid, slabel));
				}
			}
		}
		return new CourseDto(
				e.getId(),
				e.getCode(),
				e.getSlug(),
				e.getName(),
				sections,
				e.isActive(),
				e.getSortOrder(),
				e.getCreatedAt(),
				e.getUpdatedAt()
		);
	}
}
