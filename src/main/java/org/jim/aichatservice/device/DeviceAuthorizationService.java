package org.jim.aichatservice.device;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.device.dto.AuthorizedDeviceForControllerItem;
import org.jim.aichatservice.device.dto.DeviceAuthResponse;
import org.jim.aichatservice.device.dto.PairingCodeResponse;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceAuthorizationService {

    private static final Duration PAIRING_CODE_TTL = Duration.ofMinutes(5);
    private static final int PAIRING_CODE_LENGTH = 6;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final DeviceAuthorizationRepository repository;
    private final UserRepository userRepository;

    /**
     * Check if a controller user is authorized to access a device.
     */
    public boolean isAuthorized(Long controllerUserId, String deviceId) {
        return repository.isAuthorized(controllerUserId, deviceId, Instant.now());
    }

    /**
     * Grant same-account authorization: the device owner authorizes themselves.
     * This is idempotent — returns existing active auth if one exists.
     */
    @Transactional
    public DeviceAuthResponse grantSameAccount(Long userId, String deviceId, String deviceName, String grantType) {
        if (repository.hasSameAccountAuth(userId, deviceId, Instant.now())) {
            List<DeviceAuthorization> existing = repository.findActiveByOwner(userId, Instant.now());
            return existing.stream()
                    .filter(da -> da.getDeviceId().equals(deviceId) && da.getController().getId().equals(userId))
                    .findFirst()
                    .map(this::toResponse)
                    .orElseThrow();
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadRequestException("User not found"));

        Instant expiresAt = resolveExpiry(grantType);
        DeviceAuthorization auth = DeviceAuthorization.builder()
                .owner(user)
                .controller(user)
                .deviceId(deviceId)
                .deviceName(deviceName)
                .grantType(grantType != null ? grantType : "permanent")
                .expiresAt(expiresAt)
                .build();
        repository.save(auth);
        log.info("Same-account authorization granted: userId={}, deviceId={}", userId, deviceId);
        return toResponse(auth);
    }

    /**
     * Create a pairing code for cross-account authorization.
     * The PC owner calls this; the code is shown on PC for the controller to enter.
     */
    @Transactional
    public PairingCodeResponse createPairingCode(Long ownerUserId, String deviceId, String deviceName) {
        String code = generatePairingCode();
        Instant expiresAt = Instant.now().plus(PAIRING_CODE_TTL);

        User owner = userRepository.findById(ownerUserId)
                .orElseThrow(() -> new BadRequestException("User not found"));

        // Create a placeholder with no controller yet — will be populated on claim
        DeviceAuthorization auth = DeviceAuthorization.builder()
                .owner(owner)
                .controller(owner) // placeholder; updated when claimed
                .deviceId(deviceId)
                .deviceName(deviceName)
                .grantType("permanent")
                .pairingCode(code)
                .expiresAt(expiresAt)
                .build();
        repository.save(auth);
        log.info("Pairing code created: ownerUserId={}, deviceId={}, expiresAt={}", ownerUserId, deviceId, expiresAt);
        return new PairingCodeResponse(code, expiresAt);
    }

    /**
     * Controller claims a pairing code, completing the authorization.
     * Supports both cross-account pairing (controller is a different user from the
     * device owner) and same-account pairing (controller is the same user, e.g.
     * the user's phone claiming a code generated on their laptop).
     * In both cases, possession of a time-limited code is sufficient proof of intent.
     */
    @Transactional
    public DeviceAuthResponse claimPairingCode(Long controllerUserId, String code, String grantType) {
        DeviceAuthorization auth = repository.findByPairingCode(code, Instant.now())
                .orElseThrow(() -> new BadRequestException("Invalid or expired pairing code"));

        boolean sameAccount = auth.getOwner().getId().equals(controllerUserId);
        // Same-account claims (e.g. phone + laptop on the same account) are
        // equivalent to grantSameAccount() and are fully valid — the user holds
        // a time-limited code they generated on their own device.

        User controller = userRepository.findById(controllerUserId)
                .orElseThrow(() -> new BadRequestException("User not found"));

        // Revoke the placeholder and create the real authorization
        repository.revokeById(auth.getId(), Instant.now(), "paired");

        Instant expiresAt = resolveExpiry(grantType);
        DeviceAuthorization newAuth = DeviceAuthorization.builder()
                .owner(auth.getOwner())
                .controller(controller)
                .deviceId(auth.getDeviceId())
                .deviceName(auth.getDeviceName())
                .grantType(grantType != null ? grantType : "permanent")
                .expiresAt(expiresAt)
                .build();
        repository.save(newAuth);
        log.info("Pairing code claimed: controllerUserId={}, ownerUserId={}, deviceId={}, sameAccount={}",
                controllerUserId, auth.getOwner().getId(), auth.getDeviceId(), sameAccount);
        return toResponse(newAuth);
    }

    /**
     * Revoke an authorization.
     */
    @Transactional
    public boolean revoke(UUID authId, Long userId) {
        int updated = repository.revokeById(authId, Instant.now(), "user:" + userId);
        return updated > 0;
    }

    /**
     * Emergency: revoke all authorizations for a device (used on disconnect/panic).
     */
    @Transactional
    public int revokeAllForDevice(String deviceId) {
        int count = repository.revokeAllByDeviceId(deviceId, Instant.now(), "emergency");
        if (count > 0) {
            log.warn("Emergency revoke: {} authorizations revoked for deviceId={}", count, deviceId);
        }
        return count;
    }

    /**
     * List active authorizations where the user is the device owner.
     */
    public List<DeviceAuthResponse> listByOwner(Long ownerUserId) {
        return repository.findActiveByOwner(ownerUserId, Instant.now()).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * List active authorizations where the user is the controller.
     */
    public List<DeviceAuthResponse> listByController(Long controllerUserId) {
        return repository.findActiveByController(controllerUserId, Instant.now()).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Internal: list authorized devices for a controller, returning compact info
     * for Python to do cross-account routing/discovery.
     * Returns only real cross-account authorizations (owner != controller).
     */
    public List<AuthorizedDeviceForControllerItem> listAuthorizedForControllerInternal(Long controllerUserId) {
        return repository.findActiveByController(controllerUserId, Instant.now()).stream()
                .filter(da -> !da.getOwner().getId().equals(controllerUserId)) // exclude same-account
                .map(da -> new AuthorizedDeviceForControllerItem(
                        da.getOwner().getId(),
                        da.getDeviceId(),
                        da.getDeviceName(),
                        da.getGrantType()
                ))
                .toList();
    }

    private DeviceAuthResponse toResponse(DeviceAuthorization da) {
        return new DeviceAuthResponse(
                da.getId(),
                da.getOwner().getId(),
                da.getController().getId(),
                da.getDeviceId(),
                da.getDeviceName(),
                da.getGrantType(),
                da.getExpiresAt(),
                da.getCreatedAt(),
                da.isActive()
        );
    }

    private Instant resolveExpiry(String grantType) {
        if (grantType == null) return null;
        return switch (grantType) {
            case "once" -> Instant.now().plus(Duration.ofMinutes(10));
            case "temporary" -> Instant.now().plus(Duration.ofHours(24));
            default -> null; // permanent
        };
    }

    private String generatePairingCode() {
        int code = RANDOM.nextInt(900000) + 100000; // 6-digit
        return String.valueOf(code);
    }
}
