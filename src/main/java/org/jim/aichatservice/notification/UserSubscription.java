package org.jim.aichatservice.notification;

import jakarta.persistence.*;
import lombok.*;
import org.jim.aichatservice.user.User;

import java.time.Instant;

@Entity
@Table(name = "user_subscriptions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String prompt;

    @Column(nullable = false, length = 10)
    @Builder.Default
    private String frequency = "DAILY";

    /** 0=Mon … 6=Sun; null for DAILY subscriptions. */
    @Column(name = "day_of_week")
    private Short dayOfWeek;

    @Column(name = "hour_utc", nullable = false)
    private short hourUtc;

    @Column(name = "minute_utc", nullable = false)
    @Builder.Default
    private short minuteUtc = 0;

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(name = "last_executed_at")
    private Instant lastExecutedAt;

    @Column(name = "next_execute_at", nullable = false)
    private Instant nextExecuteAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();
}
