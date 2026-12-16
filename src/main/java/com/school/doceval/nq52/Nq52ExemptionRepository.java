package com.school.doceval.nq52;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface Nq52ExemptionRepository extends JpaRepository<Nq52Exemption, Long> {

    @Query("SELECT e FROM Nq52Exemption e " +
           "JOIN FETCH e.user u " +
           "LEFT JOIN FETCH u.department " +
           "LEFT JOIN FETCH u.campus " +
           "WHERE e.evalMonth = :month AND e.evalYear = :year")
    List<Nq52Exemption> findByPeriodWithUser(@Param("month") int month, @Param("year") int year);

    Optional<Nq52Exemption> findByUserIdAndEvalMonthAndEvalYear(Long userId, int evalMonth, int evalYear);

    boolean existsByUserIdAndEvalMonthAndEvalYear(Long userId, int evalMonth, int evalYear);

    void deleteByUserIdInAndEvalMonthAndEvalYear(List<Long> userIds, int evalMonth, int evalYear);
}
