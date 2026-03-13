package org.jim.aichatservice.quota;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.ApiResponse;
import org.jim.aichatservice.quota.dto.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/quota")
@RequiredArgsConstructor
public class QuotaController {

    private final QuotaService quotaService;

    /**
     * Retrieve (or initialize) the anonymous message quota for a device.
     * Called on app start to restore the persisted count.
     */
    @PostMapping("/anonymous/get")
    public ResponseEntity<ApiResponse<QuotaResponse>> getAnonymousQuota(
            @RequestBody @Valid QuotaGetRequest request) {
        QuotaResponse response = quotaService.getOrCreate(request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Increment the anonymous message quota for a device by one.
     * Called each time an anonymous user sends a message.
     */
    @PostMapping("/anonymous/increment")
    public ResponseEntity<ApiResponse<QuotaResponse>> incrementAnonymousQuota(
            @RequestBody @Valid QuotaIncrementRequest request) {
        QuotaResponse response = quotaService.increment(request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    /**
     * Transfer the anonymous quota from a device to an authenticated session.
     * Called immediately after login or registration so the count is preserved.
     * Returns the count that was transferred; the device quota is reset to 0.
     */
    @PostMapping("/anonymous/transfer")
    public ResponseEntity<ApiResponse<QuotaResponse>> transferAnonymousQuota(
            @RequestBody @Valid QuotaTransferRequest request) {
        QuotaResponse response = quotaService.transfer(request);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
