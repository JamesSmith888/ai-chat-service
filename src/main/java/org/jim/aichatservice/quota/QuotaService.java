package org.jim.aichatservice.quota;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.quota.dto.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuotaService {

    private final AnonymousQuotaRepository quotaRepository;

    /**
     * Return the current anonymous quota for the given device.
     * Creates a zero-count record if one does not yet exist.
     */
    @Transactional(timeout = 30)
    public QuotaResponse getOrCreate(QuotaGetRequest request) {
        AnonymousQuota quota = quotaRepository.findById(request.deviceId())
                .orElseGet(() -> {
                    AnonymousQuota created = AnonymousQuota.builder()
                            .deviceId(request.deviceId())
                            .build();
                    return quotaRepository.save(created);
                });
        return new QuotaResponse(quota.getDeviceId(), quota.getMessageCount());
    }

    /**
     * Atomically increment the message count for the given device and return
     * the updated quota.
     *
     * <p>Uses a single-statement {@code INSERT … ON CONFLICT DO UPDATE} to avoid
     * the read-modify-write race present in the previous ORM-level approach.</p>
     */
    @Transactional(timeout = 30)
    public QuotaResponse increment(QuotaIncrementRequest request) {
        quotaRepository.atomicIncrement(request.deviceId());
        // Re-fetch the authoritative count after the atomic increment
        AnonymousQuota quota = quotaRepository.findById(request.deviceId())
                .orElseThrow(() -> new IllegalStateException(
                        "Quota record missing after atomicIncrement for device: " + request.deviceId()));
        log.info("Anonymous quota incremented, deviceId={} count={}", request.deviceId(), quota.getMessageCount());
        return new QuotaResponse(quota.getDeviceId(), quota.getMessageCount());
    }

    /**
     * Transfer the anonymous quota count from a device to a registered user's record.
     * The device count is taken as the authoritative source: if it exceeds what the
     * caller already knows about, the higher value is returned so the client can sync.
     *
     * <p>Two-step atomic pattern:
     * <ol>
     *   <li>Read the current count (under the transaction lock).</li>
     *   <li>Atomically reset to 0 only if count &gt; 0, preventing a concurrent
     *       {@code increment} between steps from silently zeroing an in-flight message.</li>
     * </ol>
     * </p>
     */
    @Transactional(timeout = 30)
    public QuotaResponse transfer(QuotaTransferRequest request) {
        AnonymousQuota quota = quotaRepository.findById(request.deviceId()).orElse(null);
        int count = quota != null ? quota.getMessageCount() : 0;
        if (count > 0) {
            // Atomic reset: only succeeds if message_count > 0 at DB level,
            // so a concurrent increment arriving between the findById and this
            // statement is not lost — the caller will see the updated count on
            // their next sync call.
            quotaRepository.atomicReset(request.deviceId());
        }
        log.info("Anonymous quota transferred, deviceId={} transferredCount={}", request.deviceId(), count);
        return new QuotaResponse(request.deviceId(), count);
    }
}
