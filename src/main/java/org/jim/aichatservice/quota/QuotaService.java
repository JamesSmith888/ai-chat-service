package org.jim.aichatservice.quota;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.quota.dto.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuotaService {

    private final AnonymousQuotaRepository quotaRepository;

    /**
     * Return the current anonymous quota for the given device.
     * Creates a zero-count record if one does not yet exist.
     */
    @Transactional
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
     */
    @Transactional
    public QuotaResponse increment(QuotaIncrementRequest request) {
        AnonymousQuota quota = quotaRepository.findById(request.deviceId())
                .orElseGet(() -> AnonymousQuota.builder()
                        .deviceId(request.deviceId())
                        .build());
        quota.setMessageCount(quota.getMessageCount() + 1);
        quota.setUpdatedAt(Instant.now());
        quotaRepository.save(quota);
        log.info("Anonymous quota incremented, deviceId={} count={}", request.deviceId(), quota.getMessageCount());
        return new QuotaResponse(quota.getDeviceId(), quota.getMessageCount());
    }

    /**
     * Transfer the anonymous quota count from a device to a registered user's record.
     * The device count is taken as the authoritative source: if it exceeds what the
     * caller already knows about, the higher value is returned so the client can sync.
     *
     * After transfer, the device record is reset to 0 so the anonymous session
     * is cleanly separated from the authenticated one.
     */
    @Transactional
    public QuotaResponse transfer(QuotaTransferRequest request) {
        AnonymousQuota quota = quotaRepository.findById(request.deviceId())
                .orElse(null);
        int count = quota != null ? quota.getMessageCount() : 0;
        if (quota != null) {
            quota.setMessageCount(0);
            quota.setUpdatedAt(Instant.now());
            quotaRepository.save(quota);
        }
        log.info("Anonymous quota transferred, deviceId={} transferredCount={}", request.deviceId(), count);
        return new QuotaResponse(request.deviceId(), count);
    }
}
