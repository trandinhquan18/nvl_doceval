package com.school.doceval.mail;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface EmailOutboxRepository extends JpaRepository<EmailOutbox, Long> {

    @Query("""
        SELECT e FROM EmailOutbox e
        WHERE e.status = 'PENDING'
          AND e.nextAttemptAt <= :now
        ORDER BY e.nextAttemptAt ASC, e.id ASC
    """)
    List<EmailOutbox> findPendingEmails(@Param("now") Instant now, Pageable pageable);

    @Query("""
        SELECT e FROM EmailOutbox e
        WHERE e.status = 'PENDING'
          AND e.nextAttemptAt <= :now
        ORDER BY e.nextAttemptAt ASC, e.id ASC
    """)
    List<EmailOutbox> findPendingEmails(@Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM EmailOutbox e WHERE e.toEmail = :email AND e.status = 'PENDING'")
    void deletePendingByEmail(@Param("email") String email);

    @Query("""
        SELECT e FROM EmailOutbox e
        WHERE e.template = 'mail/mail-account-created'
          AND (:status IS NULL OR :status = '' OR e.status = :status)
          AND (:search IS NULL OR :search = '' OR LOWER(e.toEmail) LIKE LOWER(CONCAT('%', :search, '%')))
        ORDER BY e.createdAt DESC
    """)
    org.springframework.data.domain.Page<EmailOutbox> findAccountEmailLogs(
            @Param("status") String status,
            @Param("search") String search,
            Pageable pageable);

    long countByTemplateAndStatus(String template, String status);

    List<EmailOutbox> findByTemplateAndStatusOrderByCreatedAtAscIdAsc(String template, String status);
}
