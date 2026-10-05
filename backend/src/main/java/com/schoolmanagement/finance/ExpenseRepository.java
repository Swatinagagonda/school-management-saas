package com.schoolmanagement.finance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    Optional<Expense> findByUuid(UUID uuid);

    @EntityGraph(attributePaths = "campus")
    Page<Expense> findAllByOrderByExpenseDateDescIdDesc(Pageable pageable);

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM Expense e "
            + "WHERE e.expenseDate BETWEEN :from AND :to")
    BigDecimal sumBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("SELECT e.category, COALESCE(SUM(e.amount), 0) FROM Expense e "
            + "WHERE e.expenseDate BETWEEN :from AND :to "
            + "GROUP BY e.category ORDER BY SUM(e.amount) DESC")
    List<Object[]> sumByCategoryBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** One day's expenses, in the order recorded, campus fetched: the day-end cash. */
    @Query("SELECT e FROM Expense e LEFT JOIN FETCH e.campus WHERE e.expenseDate = :day ORDER BY e.id")
    List<Expense> findOnDate(@Param("day") LocalDate day);

    /** The expenses report: a range, oldest first, campus fetched. */
    @Query("SELECT e FROM Expense e LEFT JOIN FETCH e.campus "
            + "WHERE e.expenseDate BETWEEN :from AND :to ORDER BY e.expenseDate, e.id")
    List<Expense> findForReport(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** {@link #sumBetween} per calendar month: year, month, amount. */
    @Query("SELECT year(e.expenseDate), month(e.expenseDate), COALESCE(SUM(e.amount), 0) FROM Expense e "
            + "WHERE e.expenseDate BETWEEN :from AND :to "
            + "GROUP BY year(e.expenseDate), month(e.expenseDate)")
    List<Object[]> sumByMonth(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
