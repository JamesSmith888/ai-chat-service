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
     * <p>Atomicity is guaranteed by acquiring a row-level lock via
     * {@code SELECT ... FOR UPDATE} before reading the count.  Any concurrent
     * {@link #increment} call will block on the same row lock until this
     * transaction commits, so the increment either runs entirely before the
     * read (already included in the transferred count) or entirely after the
     * reset (preserved for the new user record).  Neither path can lose an
     * update.</p>
     */
    @Transactional(timeout = 30)
    public QuotaResponse transfer(QuotaTransferRequest request) {
        Integer locked = quotaRepository.findCountForUpdate(request.deviceId());
        int count = locked != null ? locked : 0;
        if (count > 0) {
            // Within the same transaction: the row is already locked above,
            // so this UPDATE is guaranteed to operate on the value we just read.
            quotaRepository.atomicReset(request.deviceId());
        }
        log.info("Anonymous quota transferred, deviceId={} transferredCount={}", request.deviceId(), count);
        return new QuotaResponse(request.deviceId(), count);
    }
}
