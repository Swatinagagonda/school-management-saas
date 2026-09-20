package com.schoolmanagement.finance;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.dto.ExpenseRequest;
import com.schoolmanagement.finance.dto.ExpenseResponse;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Money going out: the other half of the simple ledger (assumption A5).
 *
 * <p>Deliberately thin. An expense is a recorded fact with no downstream
 * consequences -- no allocation, no balance, no status machine -- which is
 * exactly why a simple ledger is enough for v1.0.
 */
@Service
public class ExpenseService {

    private final ExpenseRepository expenseRepository;
    private final CampusRepository campusRepository;
    private final CurrentUser currentUser;

    public ExpenseService(ExpenseRepository expenseRepository,
                          CampusRepository campusRepository,
                          CurrentUser currentUser) {
        this.expenseRepository = expenseRepository;
        this.campusRepository = campusRepository;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> list(Pageable pageable) {
        Page<Expense> page = expenseRepository.findAllByOrderByExpenseDateDescIdDesc(pageable);
        return PageResponse.from(page.map(ExpenseService::toResponse));
    }

    @Transactional
    public ExpenseResponse record(ExpenseRequest request) {
        Expense expense = new Expense(
                request.category(), request.description(), request.amount(),
                request.expenseDate());

        apply(expense, request);
        // Who entered it. Cash going out with no accountable person is the
        // gap that makes a ledger unauditable.
        expense.setRecordedBy(currentUser.id());

        return toResponse(expenseRepository.save(expense));
    }

    @Transactional
    public ExpenseResponse update(UUID id, ExpenseRequest request) {
        Expense expense = find(id);

        expense.setCategory(request.category());
        expense.setDescription(request.description());
        expense.setAmount(request.amount());
        expense.setExpenseDate(request.expenseDate());
        apply(expense, request);

        return toResponse(expenseRepository.save(expense));
    }

    /**
     * Removes an expense.
     *
     * <p>A hard delete, unlike anything on the income side. An expense is a
     * single standalone record with nothing allocated against it, so a
     * mistyped entry is best simply removed -- and the audit log in Phase 17
     * will carry the fact that it was.
     */
    @Transactional
    public void delete(UUID id) {
        expenseRepository.delete(find(id));
    }

    private void apply(Expense expense, ExpenseRequest request) {
        expense.setPaymentMethod(request.paymentMethod());
        expense.setVendor(request.vendor());
        expense.setReferenceNumber(request.referenceNumber());

        expense.setCampus(request.campusId() == null ? null
                : campusRepository.findByUuid(request.campusId())
                        .orElseThrow(() -> ResourceNotFoundException.of("Campus", request.campusId())));
    }

    private Expense find(UUID id) {
        return expenseRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Expense", id));
    }

    static ExpenseResponse toResponse(Expense expense) {
        return new ExpenseResponse(
                expense.getUuid(), expense.getCategory(), expense.getDescription(),
                Money.format(expense.getAmount()), expense.getExpenseDate(),
                expense.getPaymentMethod(), expense.getVendor(), expense.getReferenceNumber(),
                expense.getCampus() == null ? null : expense.getCampus().getUuid(),
                expense.getCampus() == null ? null : expense.getCampus().getName());
    }
}
