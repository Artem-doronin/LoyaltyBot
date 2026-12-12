package com.example.LoyaltyBot.repository;

import com.example.LoyaltyBot.entity.outbox.OutboxMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Repository
public interface OutboxMessageRepository extends JpaRepository<OutboxMessage, Long> {

    @Query(value = """
            WITH locked AS (
                SELECT id
                FROM outbox_message
                WHERE status IN ('NEW', 'FAILED')
                  AND next_attempt_at <= now()
                ORDER BY next_attempt_at, id
                LIMIT :batchSize
                FOR UPDATE SKIP LOCKED
            )
            UPDATE outbox_message m
            SET status = 'PROCESSING',
                locked_by = :workerId,
                locked_until = :lockedUntil
            FROM locked
            WHERE m.id = locked.id
            RETURNING m.*
            """, nativeQuery = true)
    List<OutboxMessage> claimBatch(@Param("batchSize") int batchSize,
                                   @Param("workerId") String workerId,
                                   @Param("lockedUntil") Instant lockedUntil);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE outbox_message
            SET status = 'SENT',
                locked_by = NULL,
                locked_until = NULL,
                error_message = NULL
            WHERE id = :id
            """, nativeQuery = true)
    void markSent(@Param("id") Long id);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE outbox_message
            SET status = :status,
                attempts = attempts + 1,
                error_message = :error,
                next_attempt_at = :nextAttemptAt,
                locked_by = NULL,
                locked_until = NULL
            WHERE id = :id
            """, nativeQuery = true)
    void markFailed(@Param("id") Long id,
                    @Param("status") String status,
                    @Param("error") String error,
                    @Param("nextAttemptAt") Instant nextAttemptAt);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE outbox_message
            SET status = 'NEW',
                locked_by = NULL,
                locked_until = NULL
            WHERE status = 'PROCESSING'
              AND locked_until < now()
            """, nativeQuery = true)
    int releaseStale();

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = """
            UPDATE outbox_message
            SET status = 'DEAD',
                locked_by = NULL,
                attempts = attempts + 1,
                locked_until = NULL,
                error_message = :error
            WHERE id = :id
            """, nativeQuery = true)
    void markDead(@Param("id") Long id,
                  @Param("error") String error);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = """
            DELETE FROM outbox_message
            WHERE status
            IN ('SENT', 'DEAD')
            AND created_at < now() - make_interval(days => :days)
            """, nativeQuery = true)
    int deleteOld(@Param("days") int days);

    List<OutboxMessage> findByCampaignExecutionId(Long campaignExecutionId);
}