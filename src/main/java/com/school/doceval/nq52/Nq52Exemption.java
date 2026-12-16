package com.school.doceval.nq52;

import com.school.doceval.user.User;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * Lưu danh sách nhân sự được miễn / không làm phiếu đánh giá NQ52 & Tự đánh giá kết quả trong tháng.
 */
@Entity
@Table(name = "nq52_exemptions",
       uniqueConstraints = @UniqueConstraint(name = "uq_nq52_exemptions_user_period",
               columnNames = {"user_id", "eval_month", "eval_year"}))
public class Nq52Exemption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "eval_month", nullable = false)
    private Integer evalMonth;

    @Column(name = "eval_year", nullable = false)
    private Integer evalYear;

    @Column(name = "reason", nullable = false, length = 255)
    private String reason = "Không làm việc";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Integer getEvalMonth() { return evalMonth; }
    public void setEvalMonth(Integer evalMonth) { this.evalMonth = evalMonth; }

    public Integer getEvalYear() { return evalYear; }
    public void setEvalYear(Integer evalYear) { this.evalYear = evalYear; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public User getCreatedBy() { return createdBy; }
    public void setCreatedBy(User createdBy) { this.createdBy = createdBy; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
