package org.jim.aichatservice.skills;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.skills.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserSkillService {

    private final UserSkillRepository repository;

    @Transactional
    public UserSkillResponse create(User user, UserSkillCreateRequest request) {
        if (repository.existsByUserIdAndName(user.getId(), request.name())) {
            throw new BadRequestException("Skill name already exists: " + request.name());
        }
        UserSkill skill = UserSkill.builder()
                .user(user)
                .name(request.name())
                .description(request.description())
                .body(request.body() != null ? request.body() : "")
                .build();
        skill = repository.save(skill);
        log.info("User skill created, userId={} name={}", user.getId(), skill.getName());
        return toResponse(skill);
    }

    @Transactional(readOnly = true)
    public UserSkillListResponse listByUser(User user) {
        List<UserSkillResponse> skills = repository
                .findAllByUserIdOrderByCreatedAtAsc(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
        return new UserSkillListResponse(skills);
    }

    @Transactional
    public UserSkillResponse update(User user, UserSkillUpdateRequest request) {
        UserSkill skill = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("Skill not found"));
        skill.setDescription(request.description());
        skill.setBody(request.body() != null ? request.body() : "");
        skill.setUpdatedAt(Instant.now());
        skill = repository.save(skill);
        log.info("User skill updated, userId={} id={}", user.getId(), request.id());
        return toResponse(skill);
    }

    @Transactional
    public void delete(User user, UserSkillDeleteRequest request) {
        UserSkill skill = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("Skill not found"));
        repository.delete(skill);
        log.info("User skill deleted, userId={} id={}", user.getId(), request.id());
    }

    @Transactional
    public UserSkillResponse toggle(User user, UserSkillToggleRequest request) {
        UserSkill skill = repository.findByIdAndUserId(request.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("Skill not found"));
        skill.setEnabled(request.enabled());
        skill.setUpdatedAt(Instant.now());
        skill = repository.save(skill);
        log.info("User skill toggled, userId={} id={} enabled={}", user.getId(), request.id(), request.enabled());
        return toResponse(skill);
    }

    @Transactional(readOnly = true)
    public UserSkillInternalListResponse listEnabledByUserId(Long userId) {
        List<UserSkillInternalListResponse.UserSkillInternalItem> skills = repository
                .findAllByUserIdAndEnabledTrueOrderByCreatedAtAsc(userId)
                .stream()
                .map(s -> new UserSkillInternalListResponse.UserSkillInternalItem(
                        s.getName(), s.getDescription(), s.getBody()))
                .toList();
        return new UserSkillInternalListResponse(skills);
    }

    private UserSkillResponse toResponse(UserSkill skill) {
        return new UserSkillResponse(
                skill.getId(),
                skill.getName(),
                skill.getDescription(),
                skill.getBody(),
                skill.isEnabled(),
                skill.getCreatedAt()
        );
    }
}
