package org.jim.aichatservice.quota;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AnonymousQuotaRepository extends JpaRepository<AnonymousQuota, String> {
}
