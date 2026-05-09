package org.jim.aichatservice.skills;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.marketplace.MarketplaceInstallRepository;
import org.jim.aichatservice.marketplace.MarketplaceItemRepository;
import org.jim.aichatservice.skills.dto.*;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserSkillService {

    private final UserSkillRepository repository;
    private final UserSkillFileRepository fileRepository;
    private final MarketplaceItemRepository marketplaceItemRepository;
    private final MarketplaceInstallRepository marketplaceInstallRepository;
    private final UserRepository userRepository;

    // ── Public API ────────────────────────────────────────────────────────────

    @Transactional(timeout = 30)
    public UserSkillResponse create(User user, UserSkillCreateRequest request) {
        if (repository.existsByUserIdAndName(user.getId(), request.name())) {
            throw new BadRequestException("Skill name already exists: " + request.name());
        }
        UserSkill skill = UserSkill.builder()
                .user(user)
                .name(request.name())
                .description(request.description())
                .body(request.body() != null ? request.body() : "")
                .license(request.license())
                .compatibility(request.compatibility())
                .metadata(request.metadata())
                .allowedTools(request.allowedTools())
                .build();
        skill = repository.save(skill);

        List<SkillFileResponse> fileResponses = createFiles(skill, request.files());

        log.info("User skill created, userId={} name={} files={}", user.getId(), skill.getName(), fileResponses.size());
        return toResponse(skill, fileResponses);
    }

    @Transactional(readOnly = true)
    public UserSkillListResponse listByUser(User user) {
        List<UserSkill> skills = repository.findAllByUserIdOrderByCreatedAtAsc(user.getId());
        if (skills.isEmpty()) return new UserSkillListResponse(List.of());
        // Batch-load all files in a single query to avoid N+1 database round-trips.
        Map<UUID, List<SkillFileResponse>> filesBySkillId = batchLoadFileResponses(
                skills.stream().map(UserSkill::getId).toList());
        List<UserSkillResponse> result = skills.stream()
                .map(skill -> toResponse(skill, filesBySkillId.getOrDefault(skill.getId(), List.of())))
                .toList();
        return new UserSkillListResponse(result);
    }

    @Transactional(timeout = 30)
    public UserSkillResponse update(User user, UserSkillUpdateRequest request) {
        UserSkill skill = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("Skill not found"));
        skill.setDescription(request.description());
        skill.setBody(request.body() != null ? request.body() : "");
        skill.setLicense(request.license());
        skill.setCompatibility(request.compatibility());
        skill.setMetadata(request.metadata());
        skill.setAllowedTools(request.allowedTools());
        skill.setUpdatedAt(Instant.now());
        skill = repository.save(skill);

        // Full replace semantics for files when the list is explicitly provided.
        List<SkillFileResponse> fileResponses;
        if (request.files() != null) {
            fileRepository.deleteAllBySkillId(skill.getId());
            fileResponses = createFiles(skill, request.files());
        } else {
            fileResponses = toFileResponses(fileRepository.findAllBySkillIdOrderByFilenameAsc(skill.getId()));
        }

        log.info("User skill updated, userId={} id={} files={}", user.getId(), request.id(), fileResponses.size());
        return toResponse(skill, fileResponses);
    }

    @Transactional(timeout = 30)
    public void delete(User user, UserSkillDeleteRequest request) {
        UserSkill skill = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("Skill not found"));
        String skillName = skill.getName();
        repository.delete(skill);  // files cascade via DB FK ON DELETE CASCADE
        log.info("User skill deleted, userId={} id={}", user.getId(), request.id());

        // If this skill was installed from the marketplace, clean up the install
        // record so the item's status correctly reverts to "not installed" in the
        // marketplace UI.  We access the repositories directly (rather than via
        // MarketplaceService) to avoid a circular Spring bean dependency.
        //
        // Atomic pattern: deleteAndCountByUserIdAndItemId() deletes the row and
        // returns the number of rows affected (0 or 1) in a single statement.
        // Only decrement when the delete succeeds, preventing double-decrement under
        // concurrent requests (TOCTOU-safe replacement for existsBy + deleteBy).
        marketplaceItemRepository.findByItemTypeAndName("SKILL", skillName).ifPresent(item -> {
            int deleted = marketplaceInstallRepository
                    .deleteAndCountByUserIdAndItemId(user.getId(), item.getId());
            if (deleted > 0) {
                int updated = marketplaceItemRepository.decrementInstallCount(item.getId());
                if (updated == 0) {
                    log.warn("decrementInstallCount no-op — installCount was already 0, itemId={}", item.getId());
                }
                log.info("Marketplace install cleaned up after skill delete, userId={} itemId={} name={}",
                        user.getId(), item.getId(), skillName);
            }
        });
    }

    @Transactional(timeout = 30)
    public void deleteByNameIfExists(User user, String name) {
        repository.findByUserIdAndName(user.getId(), name).ifPresent(skill -> {
            repository.delete(skill);  // files cascade via DB FK ON DELETE CASCADE
            log.info("User skill deleted via marketplace uninstall, userId={} name={}", user.getId(), name);
        });
    }

    @Transactional(timeout = 30)
    public UserSkillResponse toggle(User user, UserSkillToggleRequest request) {
        UserSkill skill = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("Skill not found"));
        skill.setEnabled(request.enabled());
        skill.setUpdatedAt(Instant.now());
        skill = repository.save(skill);
        log.info("User skill toggled, userId={} id={} enabled={}", user.getId(), request.id(), request.enabled());
        return toResponse(skill, toFileResponses(fileRepository.findAllBySkillIdOrderByFilenameAsc(skill.getId())));
    }

    @Transactional(readOnly = true)
    public SkillFileContentResponse getFileContent(User user, SkillFileContentRequest request) {
        // Verify skill ownership
        UserSkill skill = repository.findByIdAndUserId(request.skillId(), user.getId())
                .orElseThrow(() -> new BadRequestException("Skill not found"));
        UserSkillFile file = fileRepository.findBySkillIdAndFilename(skill.getId(), request.filename())
                .orElseThrow(() -> new BadRequestException("File not found: " + request.filename()));
        return new SkillFileContentResponse(file.getFilename(), file.getContent());
    }

    // ── Internal API (Python agent) ───────────────────────────────────────────

    @Transactional(readOnly = true)
    public UserSkillInternalListResponse listEnabledByUserId(Long userId) {
        List<UserSkill> skills = repository.findAllByUserIdAndEnabledTrueOrderByCreatedAtAsc(userId);
        if (skills.isEmpty()) return new UserSkillInternalListResponse(List.of());
        // Batch-load all files in a single query to avoid N+1 database round-trips.
        // This endpoint is called by the Python agent on every chat request, so
        // reducing DB round-trips is critical for p99 latency.
        Map<UUID, List<UserSkillFile>> filesBySkillId = fileRepository
                .findAllBySkillIdIn(skills.stream().map(UserSkill::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(f -> f.getSkill().getId()));
        List<UserSkillInternalListResponse.UserSkillInternalItem> result = skills.stream()
                .map(s -> {
                    List<String> filenames = filesBySkillId
                            .getOrDefault(s.getId(), List.of())
                            .stream()
                            .map(UserSkillFile::getFilename)
                            .toList();
                    return new UserSkillInternalListResponse.UserSkillInternalItem(
                            s.getName(),
                            s.getDescription(),
                            s.getBody(),
                            s.getCompatibility(),
                            s.getMetadata(),
                            s.getAllowedTools(),
                            filenames);
                })
                .toList();
        return new UserSkillInternalListResponse(result);
    }

    @Transactional(readOnly = true)
    public SkillFileContentResponse getFileContentInternal(UUID skillId, String filename) {
        UserSkillFile file = fileRepository.findBySkillIdAndFilename(skillId, filename)
                .orElseThrow(() -> new BadRequestException("File not found: " + filename));
        return new SkillFileContentResponse(file.getFilename(), file.getContent());
    }

    @Transactional(readOnly = true)
    public SkillFileContentResponse getFileContentInternalByName(Long userId, String skillName, String filename) {
        UserSkill skill = repository.findByUserIdAndName(userId, skillName)
                .orElseThrow(() -> new BadRequestException("Skill not found: " + skillName));
        UserSkillFile file = fileRepository.findBySkillIdAndFilename(skill.getId(), filename)
                .orElseThrow(() -> new BadRequestException("File not found: " + filename));
        return new SkillFileContentResponse(file.getFilename(), file.getContent());
    }

    /**
     * Record an activation event for a skill.
     *
     * <p>Uses an atomic single-statement UPDATE to avoid a read-modify-write race
     * condition (constraint #9). The skill is looked up by name within the user's
     * scope so that the Python agent only needs the skill name and user id — not
     * an opaque skill UUID.</p>
     *
     * <p>Silently ignores the call when the skill is not found (e.g. deleted
     * between activation and the fire-and-forget POST).</p>
     */
    @Transactional(timeout = 10)
    public void recordActivation(Long userId, String skillName) {
        repository.findByUserIdAndName(userId, skillName).ifPresent(skill -> {
            int updated = repository.incrementActivationCount(skill.getId(), Instant.now());
            if (updated > 0) {
                log.debug("Skill activation recorded, userId={} name={}", userId, skillName);
            }
        });
    }

    /**
     * Create a skill on behalf of the Python Agent (internal JWT auth).
     * Resolves the User entity from userId internally.
     */
    @Transactional(timeout = 30)
    public UserSkillResponse createInternal(Long userId, UserSkillCreateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadRequestException("User not found"));
        return create(user, request);
    }

    /**
     * Update a skill on behalf of the Python Agent (internal JWT auth).
     *
    * <p>Resolves the skill by {@code (userId, name)} so the Agent does not
    * need to know the opaque UUID.  Supports the same optional SKILL.md
    * frontmatter fields as create; files use explicit full-replace semantics
    * when the list is provided.</p>
     */
    @Transactional(timeout = 30)
    public UserSkillResponse updateInternalByName(Long userId, UserSkillInternalUpdateRequest request) {
        UserSkill skill = repository.findByUserIdAndName(userId, request.name())
                .orElseThrow(() -> new BadRequestException("Skill not found: " + request.name()));
        if (request.description() != null && !request.description().isBlank()) {
            skill.setDescription(request.description());
        }
        if (request.body() != null) {
            skill.setBody(request.body());
        }
        if (request.license() != null) {
            skill.setLicense(request.license());
        }
        if (request.compatibility() != null) {
            skill.setCompatibility(request.compatibility());
        }
        if (request.metadata() != null) {
            skill.setMetadata(request.metadata());
        }
        if (request.allowedTools() != null) {
            skill.setAllowedTools(request.allowedTools());
        }
        skill.setUpdatedAt(Instant.now());
        skill = repository.save(skill);

        List<SkillFileResponse> fileResponses;
        if (request.files() != null) {
            fileRepository.deleteAllBySkillId(skill.getId());
            fileResponses = createFiles(skill, request.files());
        } else {
            fileResponses = toFileResponses(fileRepository.findAllBySkillIdOrderByFilenameAsc(skill.getId()));
        }
        log.info("User skill updated (internal), userId={} name={}", userId, request.name());
        return toResponse(skill, fileResponses);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private List<SkillFileResponse> createFiles(UserSkill skill, List<SkillFileEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return Collections.emptyList();
        }
        return entries.stream().map(entry -> {
            UserSkillFile file = UserSkillFile.builder()
                    .skill(skill)
                    .filename(entry.filename())
                    .content(entry.content() != null ? entry.content() : "")
                    .build();
            file = fileRepository.save(file);
            return new SkillFileResponse(file.getId(), file.getFilename(), file.getCreatedAt(), file.getUpdatedAt());
        }).toList();
    }

    private List<SkillFileResponse> toFileResponses(List<UserSkillFile> files) {
        return files.stream()
                .map(f -> new SkillFileResponse(f.getId(), f.getFilename(), f.getCreatedAt(), f.getUpdatedAt()))
                .toList();
    }

    /**
     * Batch-load files for multiple skills in a single query and convert them to
     * {@link SkillFileResponse} lists keyed by skill ID.
     */
    private Map<UUID, List<SkillFileResponse>> batchLoadFileResponses(List<UUID> skillIds) {
        return fileRepository.findAllBySkillIdIn(skillIds)
                .stream()
                .collect(Collectors.groupingBy(
                        f -> f.getSkill().getId(),
                        Collectors.mapping(
                                f -> new SkillFileResponse(f.getId(), f.getFilename(), f.getCreatedAt(), f.getUpdatedAt()),
                                Collectors.toList())));
    }

    private UserSkillResponse toResponse(UserSkill skill, List<SkillFileResponse> files) {
        return new UserSkillResponse(
                skill.getId(),
                skill.getName(),
                skill.getDescription(),
                skill.getBody(),
                skill.isEnabled(),
                skill.getCreatedAt(),
                skill.getLicense(),
                skill.getCompatibility(),
                skill.getMetadata(),
                skill.getAllowedTools(),
                files
        );
    }
}

