package com.schoolmanagement.messaging;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.dto.AttendanceSettingsRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.AudienceResolver;
import com.schoolmanagement.communication.NotificationDispatcher;
import com.schoolmanagement.communication.NotificationRepository;
import com.schoolmanagement.communication.NotificationType;
import com.schoolmanagement.exams.ExamService;
import com.schoolmanagement.exams.ExamType;
import com.schoolmanagement.exams.MarksService;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.finance.ConcessionType;
import com.schoolmanagement.finance.FeeFrequency;
import com.schoolmanagement.finance.FeeHeadType;
import com.schoolmanagement.finance.FeeSetupService;
import com.schoolmanagement.finance.InvoiceService;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentService;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.messaging.dto.MessagingDtos;
import com.schoolmanagement.messaging.provider.MessageProvider;
import com.schoolmanagement.messaging.provider.MessageProviders;
import com.schoolmanagement.messaging.provider.TestMessageProvider;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Parent alerts by SMS and WhatsApp (STEP 2G-a), in test mode.
 *
 * <p>Grade 5 A: Asha, whose primary guardian is her mother Lata (and whose
 * father Mohan is also on file), and Ravi, whose father's number is a
 * landline: his messages are recorded as skipped, never sent. Quiet hours are switched off for these tests, so they mean the
 * same at any hour; quiet hours themselves are tested on their own.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Parent alerts")
class ParentAlertsTest {

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private ParentAlertService alerts;
    @Autowired private MessageSender sender;
    @Autowired private FeeReminderService reminders;
    @Autowired private MessagingService messaging;
    @Autowired private MessagingController controller;
    @Autowired private OutboxMessageRepository outbox;
    @Autowired private MessagingSettingsRepository settingsRepository;
    @Autowired private AudienceResolver audiences;
    @Autowired private NotificationDispatcher dispatcher;
    @Autowired private NotificationRepository notifications;
    @Autowired private AcademicStructureService academics;
    @Autowired private StudentService students;
    @Autowired private AttendanceService attendance;
    @Autowired private AttendanceCalendarService calendar;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;
    @Autowired private FeeSetupService feeSetup;
    @Autowired private InvoiceService invoices;
    @Autowired private PaymentService payments;
    @Autowired private SchoolClock clock;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private LocalDate today;
    private ClassResponse grade5;
    private SectionResponse fiveA;
    private StudentDetail asha;
    private StudentDetail ravi;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Alerts");
        signInAs(schoolId, "SCHOOL_ADMIN");
        today = as(() -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        as(() -> sessionRepository.save(new AcademicSession("Current", start, start.plusYears(1).minusDays(1), true)));
        grade5 = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        fiveA = as(() -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));

        asha = admit("Asha", new GuardianRequest("Lata", "Rao", "98450 00001",
                null, null, null, null, Relationship.MOTHER, true, false, false, null));
        as(() -> students.addGuardian(asha.id(), new GuardianRequest("Mohan", "Rao", "+919845000002",
                null, null, null, null, Relationship.FATHER, false, false, false, null)));
        ravi = admit("Ravi", new GuardianRequest("Arun", "Das", "0821 234567",
                null, null, null, null, Relationship.FATHER, true, false, false, null));

        // Every day a school day, guardians told of absences; no quiet hours.
        as(() -> calendar.updateSettings(new AttendanceSettingsRequest(
                EnumSet.allOf(DayOfWeek.class), new BigDecimal("75.00"), true, false)));
        settings(s -> new MessagingDtos.Settings(s.absenceEnabled(), s.absenceRoute(), s.feeRemindersEnabled(),
                s.feeRoute(), s.resultsEnabled(), s.resultsRoute(), s.reminderDaysBefore(), s.overdueRepeatDays(),
                s.overdueMax(), s.remindLateFeeExempt(), LocalTime.MIDNIGHT, LocalTime.MIDNIGHT, s.dailyCap(), s.paymentReceiptsEnabled()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // ------------------------------------------------------------- absence

    @Test
    @DisplayName("an absence queues one SMS to the primary guardian only, and test mode sends nothing out")
    void absence() {
        markAbsent(asha);

        List<OutboxMessage> rows = all();
        assertThat(rows).singleElement().satisfies(m -> {
            assertThat(m.getAlert()).isEqualTo(ParentAlert.ABSENCE);
            assertThat(m.getRecipientName()).isEqualTo("Lata Rao");
            assertThat(m.getPhone()).isEqualTo("+919845000001");
            assertThat(m.getChannel()).isEqualTo(MessageChannel.SMS);
            assertThat(m.getStatus()).isEqualTo(OutboxStatus.QUEUED);
            assertThat(m.getBody()).startsWith("Dear parent, Asha Rao (Grade 5 - A) was marked absent on ");
        });

        assertThat(sender.sendDue(schoolId)).isEqualTo(1);
        assertThat(all()).singleElement().satisfies(m -> {
            assertThat(m.getStatus()).isEqualTo(OutboxStatus.TEST);
            assertThat(m.getProvider()).isEqualTo("test");
            assertThat(m.getDetail()).isEqualTo("Test mode: nothing was sent");
        });
    }

    @Test
    @DisplayName("absent, present, then absent again on one day is one message")
    void absenceOncePerDay() {
        markAbsent(asha);
        as(() -> attendance.mark(new MarkAttendanceRequest(fiveA.id(), today,
                List.of(new StudentAttendanceEntry(asha.id(), AttendanceStatus.PRESENT, null)), false)));
        markAbsent(asha);
        assertThat(all()).hasSize(1);
    }

    @Test
    @DisplayName("a parent who agreed to WhatsApp gets WhatsApp; SMS-only and WhatsApp-only routes are honoured")
    void routes() {
        UUID lata = asha.guardians().stream().filter(g -> g.primary()).findFirst().orElseThrow().id();
        as(() -> {
            messaging.setGuardianAlerts(asha.id(), lata, new MessagingDtos.GuardianAlerts(false, true));
            return null;
        });
        assertThat(as(() -> students.get(asha.id())).guardians()).filteredOn(g -> g.primary()).singleElement()
                .satisfies(g -> assertThat(g.whatsappAgreedOn()).isEqualTo(today));
        markAbsent(asha);
        assertThat(all()).singleElement().satisfies(m -> assertThat(m.getChannel()).isEqualTo(MessageChannel.WHATSAPP));

        // SMS only: SMS even though Lata agreed to WhatsApp.
        settings(s -> withRoutes(s, AlertRoute.SMS));
        as(() -> alerts.raise(ParentAlert.ABSENCE, studentId(asha), "absence-test:sms", "Hello"));
        assertThat(byKey("absence-test:sms").getChannel()).isEqualTo(MessageChannel.SMS);

        // WhatsApp only, once Lata withdraws her agreement: not messaged, and the log says why.
        as(() -> {
            messaging.setGuardianAlerts(asha.id(), lata, new MessagingDtos.GuardianAlerts(false, false));
            return null;
        });
        settings(s -> withRoutes(s, AlertRoute.WHATSAPP));
        as(() -> alerts.raise(ParentAlert.ABSENCE, studentId(asha), "absence-test:wa", "Hello"));
        assertThat(byKey("absence-test:wa").getStatus()).isEqualTo(OutboxStatus.SKIPPED);
        assertThat(byKey("absence-test:wa").getDetail()).contains("has not agreed to WhatsApp");
    }

    @Test
    @DisplayName("an opted-out parent or an unusable number is not messaged, and the log says why")
    void skipped() {
        UUID lata = asha.guardians().stream().filter(g -> g.primary()).findFirst().orElseThrow().id();
        as(() -> {
            messaging.setGuardianAlerts(asha.id(), lata, new MessagingDtos.GuardianAlerts(true, false));
            return null;
        });
        markAbsent(asha);
        markAbsent(ravi);

        assertThat(all()).extracting(OutboxMessage::getRecipientName, OutboxMessage::getStatus, OutboxMessage::getDetail)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("Lata Rao", OutboxStatus.SKIPPED, "The parent opted out of alerts"),
                        org.assertj.core.groups.Tuple.tuple("Arun Das", OutboxStatus.SKIPPED,
                                "The phone number on file cannot take messages"));
        assertThat(sender.sendDue(schoolId)).isZero();
    }

    @Test
    @DisplayName("an alert the school switched off is not queued at all")
    void switchedOff() {
        settings(s -> new MessagingDtos.Settings(false, s.absenceRoute(), s.feeRemindersEnabled(), s.feeRoute(),
                s.resultsEnabled(), s.resultsRoute(), s.reminderDaysBefore(), s.overdueRepeatDays(), s.overdueMax(),
                s.remindLateFeeExempt(), s.quietFrom(), s.quietUntil(), s.dailyCap(), s.paymentReceiptsEnabled()));
        markAbsent(asha);
        assertThat(all()).isEmpty();
    }

    // ------------------------------------------------------------- results

    @Test
    @DisplayName("publishing results queues one message per child who sat, with no marks in it")
    void results() {
        SubjectResponse maths = as(() -> academics.createSubject(new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
        as(() -> academics.addSubjectToClass(grade5.id(), new ClassSubjectRequest(maths.id(), 100, 40, false)));
        ExamResponse exam = as(() -> exams.create(new ExamRequest("Unit Test", ExamType.TEST, new BigDecimal("100"),
                today.minusDays(2), today.minusDays(1))));
        ExamScheduleResponse paper = as(() -> exams.addSchedule(exam.id(), new ExamScheduleRequest(grade5.id(), maths.id(),
                today.minusDays(2), null, null, new BigDecimal("100"), new BigDecimal("40"), null)));
        as(() -> marks.save(new SaveMarksRequest(paper.id(), List.of(
                new MarkEntry(asha.id(), new BigDecimal("87"), false, null),
                new MarkEntry(ravi.id(), new BigDecimal("55"), false, null))), fiveA.id()));
        as(() -> exams.publish(exam.id()));

        List<OutboxMessage> rows = all();
        assertThat(rows).extracting(OutboxMessage::getAlert).containsOnly(ParentAlert.RESULTS_PUBLISHED);
        assertThat(rows).hasSize(2);
        OutboxMessage ashas = rows.stream().filter(m -> m.getRecipientName().equals("Lata Rao")).findFirst().orElseThrow();
        assertThat(ashas.getBody()).isEqualTo("Dear parent, the Unit Test results for Asha Rao are now published. "
                + "Please see the parent portal or contact " + schoolName() + ".");
        assertThat(ashas.getBody()).doesNotContain("87");
    }

    // -------------------------------------------------------- fee reminders

    @Test
    @DisplayName("fee reminders: 3 days before, the day after, then weekly, at most 3 after; never twice; never once paid")
    void feeReminders() {
        InvoiceSummary invoice = bill();
        LocalDate due = invoice.dueDate();

        // Two a time: Asha's, and Ravi's (recorded as skipped: a landline).
        assertThat(remind(due.minusDays(4))).isZero();
        assertThat(remind(due.minusDays(3))).isEqualTo(2);
        assertThat(remind(due.minusDays(2))).isZero(); // the same reminder, not again
        assertThat(remind(due)).isZero();
        assertThat(remind(due.plusDays(1))).isEqualTo(2);
        assertThat(remind(due.plusDays(2))).isZero();
        assertThat(remind(due.plusDays(8))).isEqualTo(2);
        assertThat(remind(due.plusDays(15))).isEqualTo(2);
        assertThat(remind(due.plusDays(22))).isZero(); // at most 3 after the due date

        List<OutboxMessage> sent = all().stream().filter(m -> m.getStudentId().equals(studentId(asha))).toList();
        assertThat(sent).extracting(OutboxMessage::getAlert).containsExactlyInAnyOrder(ParentAlert.FEE_DUE_SOON,
                ParentAlert.FEE_OVERDUE, ParentAlert.FEE_OVERDUE, ParentAlert.FEE_OVERDUE);
        assertThat(sent).filteredOn(m -> m.getAlert() == ParentAlert.FEE_DUE_SOON).singleElement()
                .satisfies(m -> assertThat(m.getBody()).contains("fee of Rs 5,000.00 for Asha Rao is due on"));
    }

    @Test
    @DisplayName("a paid invoice gets no reminder")
    void paidNoReminder() {
        InvoiceSummary invoice = bill();
        as(() -> payments.record(new RecordPaymentRequest(asha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                null, null, null, List.of())));
        remind(invoice.dueDate().minusDays(3));
        remind(invoice.dueDate().plusDays(1));
        assertThat(all()).noneMatch(m -> m.getStudentId().equals(studentId(asha)));
    }

    @Test
    @DisplayName("no overdue reminder for a student exempt from late fees, unless the school switches it on")
    void lateFeeExempt() {
        InvoiceSummary invoice = bill();
        as(() -> feeSetup.grantConcession(new ConcessionRequest(asha.id(), null, ConcessionType.FIXED,
                BigDecimal.ZERO, "Staff child", today.minusMonths(1), null, true)));

        remind(invoice.dueDate().minusDays(3));
        remind(invoice.dueDate().plusDays(1));
        assertThat(all().stream().filter(m -> m.getStudentId().equals(studentId(asha))))
                .extracting(OutboxMessage::getAlert).containsExactly(ParentAlert.FEE_DUE_SOON);

        settings(s -> new MessagingDtos.Settings(s.absenceEnabled(), s.absenceRoute(), s.feeRemindersEnabled(),
                s.feeRoute(), s.resultsEnabled(), s.resultsRoute(), s.reminderDaysBefore(), s.overdueRepeatDays(),
                s.overdueMax(), true, s.quietFrom(), s.quietUntil(), s.dailyCap(), s.paymentReceiptsEnabled()));
        remind(invoice.dueDate().plusDays(2));
        assertThat(all().stream().filter(m -> m.getStudentId().equals(studentId(asha))))
                .extracting(OutboxMessage::getAlert).containsExactlyInAnyOrder(ParentAlert.FEE_DUE_SOON, ParentAlert.FEE_OVERDUE);
    }

    // ------------------------------------------------------ cap and retries

    @Test
    @DisplayName("the daily cap stops sending and tells the administrators once that day")
    void dailyCap() {
        settings(s -> new MessagingDtos.Settings(s.absenceEnabled(), s.absenceRoute(), s.feeRemindersEnabled(),
                s.feeRoute(), s.resultsEnabled(), s.resultsRoute(), s.reminderDaysBefore(), s.overdueRepeatDays(),
                s.overdueMax(), s.remindLateFeeExempt(), s.quietFrom(), s.quietUntil(), 1, s.paymentReceiptsEnabled()));
        for (int i = 0; i < 3; i++) {
            int n = i;
            as(() -> alerts.raise(ParentAlert.ABSENCE, studentId(asha), "cap:" + n, "Hello " + n));
        }

        assertThat(sender.sendDue(schoolId)).isEqualTo(1);
        assertThat(all()).extracting(OutboxMessage::getStatus)
                .containsExactlyInAnyOrder(OutboxStatus.TEST, OutboxStatus.SKIPPED, OutboxStatus.SKIPPED);
        assertThat(all()).filteredOn(m -> m.getStatus() == OutboxStatus.SKIPPED)
                .extracting(OutboxMessage::getDetail).containsOnly("Daily limit of 1 messages reached");
        assertThat(as(() -> messaging.summary()).capReached()).isTrue();

        // Once more today: still capped, and no second warning.
        as(() -> alerts.raise(ParentAlert.ABSENCE, studentId(asha), "cap:later", "Later"));
        sender.sendDue(schoolId);
        assertThat(as(() -> notifications.findAll()).stream().filter(n -> n.getType() == NotificationType.SYSTEM))
                .singleElement().satisfies(n -> assertThat(n.getTitle()).isEqualTo("Daily message limit reached"));
    }

    @Test
    @DisplayName("a failure is retried up to 3 times; a WhatsApp message that fails for good goes again as an SMS")
    void retriesAndFallback() {
        UUID lata = asha.guardians().stream().filter(g -> g.primary()).findFirst().orElseThrow().id();
        as(() -> {
            messaging.setGuardianAlerts(asha.id(), lata, new MessagingDtos.GuardianAlerts(false, true));
            return null;
        });
        AtomicInteger whatsAppCalls = new AtomicInteger();
        MessageProvider failingWhatsApp = new MessageProvider() {
            public MessageChannel channel() { return MessageChannel.WHATSAPP; }
            public String name() { return "flaky"; }
            public boolean isTest() { return false; }
            public Result send(String phone, String text) {
                whatsAppCalls.incrementAndGet();
                return Result.retryable("Gateway timeout");
            }
        };
        MessageSender flaky = new MessageSender(outbox, alerts,
                new MessageProviders(new TestMessageProvider(MessageChannel.SMS), failingWhatsApp),
                settingsRepository, audiences, dispatcher, clock, transactionTemplate);

        as(() -> alerts.raise(ParentAlert.ABSENCE, studentId(asha), "retry:1", "Hello"));
        flaky.sendDue(schoolId);
        assertThat(byKey("retry:1").getStatus()).isEqualTo(OutboxStatus.QUEUED);
        assertThat(byKey("retry:1").getDetail()).isEqualTo("Gateway timeout");

        // Wind the clock on by making the retries due now, twice.
        for (int i = 0; i < 2; i++) {
            as(() -> {
                OutboxMessage m = outbox.findAll().stream().filter(x -> x.getDedupeKey().equals("retry:1")).findFirst().orElseThrow();
                m.retry("flaky", m.getDetail(), java.time.Instant.now().minusSeconds(1));
                return outbox.save(m);
            });
            flaky.sendDue(schoolId);
        }
        flaky.sendDue(schoolId);
        assertThat(whatsAppCalls.get()).isEqualTo(3);
        assertThat(byKey("retry:1").getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(byKey("retry:1").getAttempts()).isEqualTo(3);
        // The SMS fallback was queued and went (in test mode).
        assertThat(byKey("retry:1:sms").getChannel()).isEqualTo(MessageChannel.SMS);
        assertThat(byKey("retry:1:sms").getStatus()).isEqualTo(OutboxStatus.TEST);
    }

    // ------------------------------------------------- log and send again

    @Test
    @DisplayName("send again: a skipped message goes once the cause is fixed, and is refused while it is not")
    void sendAgain() {
        UUID lata = asha.guardians().stream().filter(g -> g.primary()).findFirst().orElseThrow().id();
        as(() -> {
            messaging.setGuardianAlerts(asha.id(), lata, new MessagingDtos.GuardianAlerts(true, false));
            return null;
        });
        markAbsent(asha);
        UUID id = all().getFirst().getUuid();
        assertThatThrownBy(() -> as(() -> messaging.sendAgain(id)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("opted out");

        as(() -> {
            messaging.setGuardianAlerts(asha.id(), lata, new MessagingDtos.GuardianAlerts(false, false));
            return null;
        });
        assertThat(as(() -> messaging.sendAgain(id)).status()).isEqualTo(OutboxStatus.QUEUED);
        sender.sendDue(schoolId);
        assertThat(all().getFirst().getStatus()).isEqualTo(OutboxStatus.TEST);
        assertThatThrownBy(() -> as(() -> messaging.sendAgain(id)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Only a failed or skipped");
    }

    @Test
    @DisplayName("the log masks numbers; the summary says test mode")
    void logAndSummary() {
        markAbsent(asha);
        sender.sendDue(schoolId);
        var page = as(() -> messaging.log(null, null, null, null, 0, 25));
        assertThat(page.content()).singleElement().satisfies(e -> {
            assertThat(e.phone()).isEqualTo("+91 ******0001");
            assertThat(e.studentName()).isEqualTo("Asha Rao");
            assertThat(e.status()).isEqualTo(OutboxStatus.TEST);
        });
        MessagingDtos.Summary summary = as(() -> messaging.summary());
        assertThat(summary.testMode()).isTrue();
        assertThat(summary.handedToday()).isEqualTo(1);
        assertThat(summary.thisMonth()).isEqualTo(1);
    }

    @Test
    @DisplayName("settings, the log and send again are for school admins; a teacher is refused")
    void permissions() {
        signInAs(schoolId, "TEACHER");
        assertThatThrownBy(() -> as(() -> controller.settings())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> as(() -> controller.log(null, null, null, null, 0, 25)))
                .isInstanceOf(AccessDeniedException.class);
        signInAs(schoolId, "ACCOUNTANT");
        assertThatThrownBy(() -> as(() -> controller.summary())).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("another school sees none of this school's messages")
    void schoolsKeptApart() {
        markAbsent(asha);
        Long other = newSchool("Other");
        signInAs(other, "SCHOOL_ADMIN");
        assertThat(in(other, () -> outbox.findAll())).isEmpty();
        UUID id = all().getFirst().getUuid();
        assertThatThrownBy(() -> in(other, () -> messaging.sendAgain(id))).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("an unknown provider name stops the application rather than sending nothing quietly")
    void unknownProvider() {
        assertThatThrownBy(() -> new MessageProviders("msg91", "test"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("No SMS provider called 'msg91'");
        assertThat(new MessageProviders("test", " TEST ").allTest()).isTrue();
    }

    // ---------------------------------------------------------------- helpers

    private void markAbsent(StudentDetail who) {
        as(() -> attendance.mark(new MarkAttendanceRequest(fiveA.id(), today,
                List.of(new StudentAttendanceEntry(who.id(), AttendanceStatus.ABSENT, null)), false)));
    }

    private InvoiceSummary bill() {
        var tuition = as(() -> feeSetup.createHead(new FeeHeadRequest(
                "Tuition", "TUITION", FeeHeadType.RECURRING, new BigDecimal("5000.00"), false, 0)));
        as(() -> feeSetup.createStructure(new FeeStructureRequest("Grade 5 fees", grade5.id(), null,
                List.of(new FeeStructureItemRequest(tuition.id(), new BigDecimal("5000.00"), FeeFrequency.MONTHLY, 10)))));
        as(() -> invoices.generate(new GenerateInvoicesRequest(YearMonth.from(today).toString(), today, null, null)));
        return as(() -> invoices.forStudent(asha.id())).getFirst();
    }

    private int remind(LocalDate on) {
        return as(() -> reminders.remind(on));
    }

    private void settings(java.util.function.UnaryOperator<MessagingDtos.Settings> change) {
        as(() -> messaging.updateSettings(change.apply(messaging.settings())));
    }

    private static MessagingDtos.Settings withRoutes(MessagingDtos.Settings s, AlertRoute route) {
        return new MessagingDtos.Settings(s.absenceEnabled(), route, s.feeRemindersEnabled(), route,
                s.resultsEnabled(), route, s.reminderDaysBefore(), s.overdueRepeatDays(), s.overdueMax(),
                s.remindLateFeeExempt(), s.quietFrom(), s.quietUntil(), s.dailyCap(), s.paymentReceiptsEnabled());
    }

    private List<OutboxMessage> all() {
        return as(() -> outbox.findAll());
    }

    private OutboxMessage byKey(String key) {
        return all().stream().filter(m -> m.getDedupeKey().equals(key)).findFirst().orElseThrow();
    }

    private Long studentId(StudentDetail who) {
        return as(() -> outboxStudentId(who.id()));
    }

    @Autowired private com.schoolmanagement.people.student.StudentRepository studentRepository;

    private Long outboxStudentId(UUID uuid) {
        return studentRepository.findByUuid(uuid).orElseThrow().getId();
    }

    private String schoolName() {
        return as(() -> schoolRepository.findById(schoolId).orElseThrow().getName());
    }

    private StudentDetail admit(String first, GuardianRequest parent) {
        return as(() -> students.admit(new StudentRequest(
                first, "Rao", LocalDate.of(2015, 1, 1), Gender.FEMALE, today.minusMonths(1), null, null, null, null, null,
                null, null, null, null, List.of(parent), fiveA.id(), null)));
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "PA" + u, "pa" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private void signInAs(Long school, String roleCode) {
        Long userId = in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Alert", "Office");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
