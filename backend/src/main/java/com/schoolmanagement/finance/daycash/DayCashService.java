package com.schoolmanagement.finance.daycash;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.Expense;
import com.schoolmanagement.finance.ExpenseRepository;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.finance.Payment;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentService;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.ClassScope;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * The day-end cash (STEP 2D-c): the expenses dated one day, and each
 * person's cash for that day.
 *
 * <p>Cash only. UPI, card, cheque and bank transfer are in the receipts and
 * totals by method on the sheet, but nobody hands them over. A reversal is a
 * minus receipt dated the day it was done and credited to whoever did it, so
 * it comes off that person's cash on that day; the original stays on its own
 * day. An expense counts against the person who recorded it.
 */
@Service
public class DayCashService {

    private final PaymentService payments;
    private final ExpenseRepository expenses;
    private final UserRepository users;
    private final SchoolClock clock;

    public DayCashService(PaymentService payments, ExpenseRepository expenses, UserRepository users,
                          SchoolClock clock) {
        this.payments = payments;
        this.expenses = expenses;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DayCash forDay(LocalDate date, UUID campusId) {
        LocalDate day = date == null ? clock.today() : date;
        if (day.isAfter(clock.today())) {
            throw new BusinessRuleException("The date must not be in the future");
        }
        boolean allCampuses = campusId == null;

        List<Payment> fees = payments.paymentsOn(day, new ClassScope(campusId, null, null));
        List<Expense> spent = expenses.findOnDate(day).stream()
                .filter(e -> allCampuses || onCampus(e.getCampus(), campusId))
                .toList();

        Map<Long, String> names = names(Stream.of(
                fees.stream().map(Payment::getReceivedBy),
                spent.stream().map(Expense::getRecordedBy)).flatMap(s -> s).toList());

        // Per person: fees and spent -- cash only.
        Map<Long, BigDecimal[]> cash = new LinkedHashMap<>();
        for (Payment p : fees) {
            if (p.getMethod() == PaymentMethod.CASH) {
                add(cash, p.getReceivedBy(), 0, p.getAmount());
            }
        }
        for (Expense e : spent) {
            if (e.getPaymentMethod() == PaymentMethod.CASH) {
                add(cash, e.getRecordedBy(), 1, e.getAmount());
            }
        }

        BigDecimal[] totals = zero();
        List<DayCash.PersonCash> people = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal[]> entry : cash.entrySet()) {
            BigDecimal[] v = entry.getValue();
            for (int i = 0; i < 2; i++) {
                totals[i] = totals[i].add(v[i]);
            }
            people.add(person(entry.getKey() == null ? null : names.get(entry.getKey()), v));
        }
        people.sort(Comparator.comparing(DayCash.PersonCash::name,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        List<DayCash.ExpenseLine> expenseLines = spent.stream().map(e -> new DayCash.ExpenseLine(
                e.getCategory(), e.getDescription(), e.getPaymentMethod().name(), Money.format(e.getAmount()),
                names.get(e.getRecordedBy()))).toList();
        return new DayCash(day, allCampuses,
                expenseLines, Money.format(sum(spent.stream().map(Expense::getAmount))),
                people, person(null, totals));
    }

    private static boolean onCampus(Campus campus, UUID campusId) {
        return campus != null && campus.getUuid().equals(campusId);
    }

    private static void add(Map<Long, BigDecimal[]> cash, Long who, int column, BigDecimal amount) {
        cash.computeIfAbsent(who, k -> zero())[column] = cash.get(who)[column].add(amount);
    }

    private static BigDecimal[] zero() {
        return new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO};
    }

    private static DayCash.PersonCash person(String name, BigDecimal[] v) {
        return new DayCash.PersonCash(name, Money.format(v[0]), Money.format(v[1]),
                Money.format(v[0].subtract(v[1])));
    }

    private static BigDecimal sum(Stream<BigDecimal> amounts) {
        return amounts.reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Map<Long, String> names(List<Long> ids) {
        Map<Long, String> names = new HashMap<>();
        List<Long> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (!wanted.isEmpty()) {
            for (User user : users.findAllById(wanted)) {
                names.put(user.getId(), user.fullName());
            }
        }
        return names;
    }
}
