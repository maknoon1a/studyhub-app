package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.auth.OwnerPolicy;
import com.studyhub.common.ConflictException;
import com.studyhub.common.JsonCodec;
import com.studyhub.common.ResourceNotFoundException;
import com.studyhub.dto.CourseDtos.CourseDto;
import com.studyhub.dto.CourseDtos.CourseSectionDto;
import com.studyhub.dto.CourseDtos.CreateCourseRequest;
import com.studyhub.dto.CourseDtos.UpdateCourseRequest;
import com.studyhub.model.BuiltinCourseEntity;
import com.studyhub.model.BuiltinPackageEntity;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.QuizAttemptEntity;
import com.studyhub.model.UserCourseEntity;
import com.studyhub.repository.BuiltinCourseRepository;
import com.studyhub.repository.BuiltinPackageRepository;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import com.studyhub.repository.UserCourseRepository;
import java.util.ArrayList;
import java.util.HashSet;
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
	private final BuiltinCourseRepository builtinCourseRepository;
	private final BuiltinPackageRepository builtinPackageRepository;
	private final OwnerPolicy ownerPolicy;
	private final JsonCodec jsonCodec;

	@Transactional(readOnly = true)
	public List<CourseDto> listMyCourses() {
		String userId = AuthContext.requireUserId();
		Set<String> builtinCodes = loadBuiltinCodes();
		return courseRepository.findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(userId)
				.stream()
				.map(e -> toDto(e, builtinCodes))
				.toList();
	}

	@Transactional
	public CourseDto create(CreateCourseRequest req) {
		String userId = AuthContext.requireUserId();
		String code = sanitizeCode(req.code());
		String name = req.name() == null ? "" : req.name().trim();
		if (name.isEmpty()) {
			throw new IllegalArgumentException("Course name is required.");
		}
		String slug = toSlug(code);
		if (courseRepository.existsByOwnerUserIdAndCodeIgnoreCase(userId, code)
				|| courseRepository.existsByOwnerUserIdAndSlugIgnoreCase(userId, slug)) {
			throw new ConflictException("A course with code \"" + code + "\" already exists.");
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

		UserCourseEntity saved = courseRepository.save(entity);

		if (Boolean.TRUE.equals(req.syncToBuiltin()) && ownerPolicy.isCurrentUserOwner()) {
			upsertBuiltinCourse(code, slug, name, sections);
		}

		return toDto(saved, loadBuiltinCodes());
	}

	@Transactional
	public CourseDto update(String id, UpdateCourseRequest req) {
		String userId = AuthContext.requireUserId();
		UserCourseEntity entity = courseRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Course not found."));

		String oldCode = entity.getCode();
		if (req.code() != null && !req.code().isBlank()) {
			String newCode = sanitizeCode(req.code());
			String newSlug = toSlug(newCode);
			if (!newCode.equalsIgnoreCase(oldCode)) {
				if (courseRepository.existsByOwnerUserIdAndCodeIgnoreCase(userId, newCode)
						|| courseRepository.existsByOwnerUserIdAndSlugIgnoreCase(userId, newSlug)) {
					throw new ConflictException("Course code \"" + newCode + "\" is already in use.");
				}
				entity.setCode(newCode);
				entity.setSlug(newSlug);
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
				throw new IllegalArgumentException("Course name cannot be empty.");
			}
			entity.setName(trimmed);
		}
		if (req.sections() != null) {
			entity.setSectionsJson(jsonCodec.write(sanitizeSections(req.sections())));
		}
		if (req.active() != null) {
			entity.setActive(req.active());
		}

		UserCourseEntity saved = courseRepository.save(entity);

		if (Boolean.TRUE.equals(req.syncToBuiltin()) && ownerPolicy.isCurrentUserOwner()) {
			if (!oldCode.equalsIgnoreCase(saved.getCode()) && builtinCourseRepository.existsById(oldCode.toUpperCase(Locale.ROOT))) {
				builtinCourseRepository.deleteById(oldCode.toUpperCase(Locale.ROOT));
				List<BuiltinPackageEntity> oldBuiltins = builtinPackageRepository
						.findByCourseIgnoreCaseOrderBySectionAscIdAsc(oldCode);
				for (BuiltinPackageEntity bp : oldBuiltins) {
					bp.setCourse(saved.getCode());
				}
				builtinPackageRepository.saveAll(oldBuiltins);
			}
			upsertBuiltinCourse(saved.getCode(), saved.getSlug(), saved.getName(), parseSections(saved.getSectionsJson()));
		}

		return toDto(saved, loadBuiltinCodes());
	}

	@Transactional
	public CourseDto setActive(String id, boolean active) {
		String userId = AuthContext.requireUserId();
		UserCourseEntity entity = courseRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Course not found."));
		entity.setActive(active);
		return toDto(courseRepository.save(entity), loadBuiltinCodes());
	}

	/**
	 * Deletes ONLY the calling user's enrolled course along with their personal packages & attempts for it.
	 * NEVER modifies built-in courses or built-in packages.
	 */
	@Transactional
	public void deleteMyCourse(String id) {
		String userId = AuthContext.requireUserId();
		UserCourseEntity entity = courseRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Course not found."));
		String code = entity.getCode();
		List<QuizAttemptEntity> atts = attemptRepository.findByOwnerUserIdAndCourseIgnoreCase(userId, code);
		if (!atts.isEmpty()) {
			attemptRepository.deleteAll(atts);
		}
		List<PracticePackageEntity> pkgs = packageRepository
				.findByOwnerUserIdAndCourseIgnoreCaseOrderByCreatedAtAsc(userId, code);
		if (!pkgs.isEmpty()) {
			packageRepository.deleteAll(pkgs);
		}
		courseRepository.delete(entity);
	}

	private void upsertBuiltinCourse(String code, String slug, String name, List<CourseSectionDto> sections) {
		String upper = code.toUpperCase(Locale.ROOT);
		BuiltinCourseEntity existing = builtinCourseRepository.findById(upper).orElse(null);
		int sortOrder = existing != null
				? existing.getSortOrder()
				: (int) builtinCourseRepository.count() + 1;
		BuiltinCourseEntity target = existing != null
				? existing
				: BuiltinCourseEntity.builder().code(upper).sortOrder(sortOrder).build();
		target.setSlug(slug);
		target.setName(name);
		target.setSectionsJson(jsonCodec.write(sections));
		builtinCourseRepository.save(target);
	}

	private Set<String> loadBuiltinCodes() {
		Set<String> codes = new HashSet<>();
		for (BuiltinCourseEntity bc : builtinCourseRepository.findAll()) {
			codes.add(bc.getCode().toUpperCase(Locale.ROOT));
		}
		return codes;
	}

	private String sanitizeCode(String raw) {
		if (raw == null || raw.isBlank()) {
			throw new IllegalArgumentException("Course code is required.");
		}
		String cleaned = raw.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
		if (cleaned.length() < 2 || cleaned.length() > 24) {
			throw new IllegalArgumentException("Course code must be 2–24 characters (letters/numbers).");
		}
		return cleaned;
	}

	private String toSlug(String raw) {
		String slug = raw.trim().toLowerCase(Locale.ROOT)
				.replaceAll("[^a-z0-9]+", "-")
				.replaceAll("^-+|-+$", "");
		if (slug.isEmpty()) {
			throw new IllegalArgumentException("Invalid slug.");
		}
		return slug;
	}

	private List<CourseSectionDto> sanitizeSections(List<CourseSectionDto> incoming) {
		if (incoming == null || incoming.isEmpty()) {
			return List.of(
					new CourseSectionDto("practice", "Practice Sets"),
					new CourseSectionDto("review", "Review & Exams")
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
			throw new IllegalArgumentException("At least 1 section is required.");
		}
		return out;
	}

	private List<CourseSectionDto> parseSections(String sectionsJson) {
		List<CourseSectionDto> sections = new ArrayList<>();
		JsonNode arr = jsonCodec.readTree(sectionsJson);
		if (arr.isArray()) {
			for (JsonNode n : arr) {
				String sid = n.path("id").asString("").trim();
				String slabel = n.path("label").asString("").trim();
				if (!sid.isEmpty() && !slabel.isEmpty()) {
					sections.add(new CourseSectionDto(sid, slabel));
				}
			}
		}
		return sections;
	}

	public CourseDto toDto(UserCourseEntity e, Set<String> builtinCodes) {
		return new CourseDto(
				e.getId(),
				e.getCode(),
				e.getSlug(),
				e.getName(),
				parseSections(e.getSectionsJson()),
				e.isActive(),
				builtinCodes.contains(e.getCode().toUpperCase(Locale.ROOT)),
				e.getSortOrder(),
				e.getCreatedAt(),
				e.getUpdatedAt()
		);
	}
}
