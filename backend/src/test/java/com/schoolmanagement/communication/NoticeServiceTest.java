package com.schoolmanagement.communication;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.communication.dto.ChannelStatusResponse;
import com.schoolmanagement.communication.dto.NoticeRequest;
import com.schoolmanagement.communication.dto.NoticeResponse;
import com.schoolmanagement.communication.dto.NotificationResponse;
import com.schoolmanagement.communication.dto.PublishNoticeResponse;
import com.schoolmanagement.exams.ExamService;
import com.schoolmanagement.exams.ExamType;
import com.schoolmanagement.exams.MarksService;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Notices, the inbox, and the events that feed it.
 *
 * <p>Not {@code @Transactional}: the tenant is resolved when a Hibernate
 * Session opens, so each scenario runs in its own transaction with the tenant
 * already set -- the same arrangement the other phase suites use.
 *
 * <p>{@code @RecordApplicationEvents} is what lets the producer half of NOT-4
 * be tested honestly. Asserting that a fan-out reached nobody would pass
 * whether or not the event was ever published; asserting the event itself
 * proves attendance, finance and exams really do announce what they did.
 */
@SpringBootTest
@ActiveProfiles("test")
@RecordApplicationEvents
@DisplayName("Notices and notifications")
class NoticeServiceTest {

    @Autowired private NoticeService notices;
    @Autowired private NotificationService inbox;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private NotificationDeliveryRepository deliveryRepository;
    @Autowired private AudienceResolver audiences;
    @Autowired private AcademicStructureService academics;
    @Autowired private StaffService staffService;
    @Autowired private StudentService students;
    @Autowired private EnrollmentService enrollments;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private ApplicationEvents recordedEvents;

    private Long schoolId;
    private Long adminUserId;
    private ClassResponse grade;
    private SectionResponse section;
    private SubjectResponse maths;

    @BeforeEach
    void setUpSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();

        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(
                    new School("Notice " + u, "NT" + u, "nt" + u, premium)).getId();
        });

        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));

        adminUserId = signInAs("SCHOOL_ADMIN", "admin");

        grade = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        section = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));

        maths = as(() -> academics.createSubject(
                new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
        as(() -> academics.addSubjectToClass(grade.id(),
                new ClassSubjectRequest(maths.id(), 100, 40, false)));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================
    // Composing and publishing (NOT-1, NOT-2)
    // =====================================================================

    @Nested
    @DisplayName("Composing")
    class Composing {

        @Test
        @DisplayName("a new notice is a draft and sends nothing")
        void createsADraft() {
            NoticeResponse draft = as(() -> notices.create(request("Sports day", NoticeAudience.ALL)));

            assertThat(draft.status()).isEqualTo(NoticeStatus.DRAFT);
            assertThat(draft.current()).isFalse();
            // Composing is not announcing. Nothing reaches an inbox until
            // somebody deliberately publishes.
            assertThat(as(() -> notificationRepository.count())).isZero();
        }

        @Test
        @DisplayName("drafts are not served on the board (NOT-2)")
        void draftsAreNotOnTheBoard() {
            as(() -> notices.create(request("Unfinished", NoticeAudience.ALL)));

            assertThat(as(() -> notices.board())).isEmpty();
        }

        @Test
        @DisplayName("a class notice must name its class, and only its class")
        void targetingIsConsistent() {
            assertThatThrownBy(() -> as(() -> notices.create(new NoticeRequest(
                    "Trip", "Details", NoticeAudience.CLASS, null, null, null, null, false))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("must name the class");

            assertThatThrownBy(() -> as(() -> notices.create(new NoticeRequest(
                    "Trip", "Details", NoticeAudience.CLASS,
                    grade.id(), section.id(), null, null, false))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("every section");

            // And an untargeted audience may not smuggle a target in.
            assertThatThrownBy(() -> as(() -> notices.create(new NoticeRequest(
                    "All staff", "Details", NoticeAudience.STAFF,
                    grade.id(), null, null, null, false))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("cannot also name a class or section");
        }

        @Test
        @DisplayName("a window that ends before it starts is refused")
        void windowMustBeOrdered() {
            Instant now = Instant.now();

            assertThatThrownBy(() -> as(() -> notices.create(new NoticeRequest(
                    "Backwards", "Details", NoticeAudience.ALL, null, null,
                    now.plus(2, ChronoUnit.DAYS), now.plus(1, ChronoUnit.DAYS), false))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("expire before it appeared");
        }

        @Test
        @DisplayName("a section notice resolves the section's full name")
        void sectionNoticeCarriesItsTarget() {
            NoticeResponse draft = as(() -> notices.create(new NoticeRequest(
                    "Section meeting", "Details", NoticeAudience.SECTION,
                    null, section.id(), null, null, false)));

            assertThat(draft.targetSectionId()).isEqualTo(section.id());
            assertThat(draft.targetSectionName()).isEqualTo("Grade 5 - A");
            assertThat(draft.audienceLabel()).isEqualTo("Grade 5 - A");
        }
    }

    @Nested
    @DisplayName("Publishing")
    class Publishing {

        @Test
        @DisplayName("publishing puts a copy in every matching inbox")
        void fansOutToRealAccounts() {
            Long teacherUser = teacherWithLogin("Ada");
            Long otherTeacher = teacherWithLogin("Brij");

            NoticeResponse draft =
                    as(() -> notices.create(request("Staff meeting", NoticeAudience.TEACHERS)));
            PublishNoticeResponse published = as(() -> notices.publish(draft.id()));

            assertThat(published.notice().status()).isEqualTo(NoticeStatus.PUBLISHED);
            assertThat(published.recipients()).isEqualTo(2);
            assertThat(published.deliveryNote()).contains("2 in-app inboxes");

            // One row per person: read state is personal, and there is no such
            // thing as "the staff room has read this".
            assertThat(as(() -> notificationRepository.countByUserId(teacherUser))).isEqualTo(1);
            assertThat(as(() -> notificationRepository.countByUserId(otherTeacher))).isEqualTo(1);
            assertThat(as(() -> notificationRepository.countByUserId(adminUserId))).isZero();
        }

        @Test
        @DisplayName("a notice to parents with no portal-enabled guardian reaches nobody, and says why")
        void parentAudienceResolvesToNobody() {
            teacherWithLogin("Ada");

            NoticeResponse draft =
                    as(() -> notices.create(request("Fee reminder", NoticeAudience.PARENTS)));
            PublishNoticeResponse published = as(() -> notices.publish(draft.id()));

            // The notice really is published -- the school did write it.
            assertThat(published.notice().status()).isEqualTo(NoticeStatus.PUBLISHED);
            // But it reached nobody -- no guardian here has portal access,
            // and the teacher is not a parent -- and the API says why rather
            // than reporting a successful send to an empty list.
            assertThat(published.recipients()).isZero();
            assertThat(published.deliveryNote()).contains("portal access");
            // Every audience can reach accounts since the portal; whether this
            // one did is the recipient count above.
            assertThat(published.notice().reachesAccounts()).isTrue();
            assertThat(as(() -> notificationRepository.count())).isZero();
        }

        @Test
        @DisplayName("the inbox copy is a snapshot, not a live view of the notice")
        void notificationsAreSnapshots() {
            Long teacher = teacherWithLogin("Ada");

            NoticeResponse draft =
                    as(() -> notices.create(request("Original title", NoticeAudience.TEACHERS)));
            as(() -> notices.publish(draft.id()));

            List<Notification> delivered =
                    as(() -> notificationRepository.findInbox(teacher, PageRequest.of(0, 10))
                            .getContent());

            assertThat(delivered).hasSize(1);
            assertThat(delivered.getFirst().getTitle()).isEqualTo("Original title");
            assertThat(delivered.getFirst().getType()).isEqualTo(NotificationType.NOTICE);
            // The link is relative; the database CHECK refuses anything else,
            // because an absolute URL in a notification is an open redirect.
            //
            // It points at the board rather than at the notice, because the
            // recipient holds notice:read and the per-notice endpoint is
            // behind notice:manage. A deep link would be refused for exactly
            // the people it is sent to; which notice it was is in entityId.
            assertThat(delivered.getFirst().getLink()).isEqualTo("/notices");
            assertThat(delivered.getFirst().getEntityType()).isEqualTo("Notice");
            assertThat(delivered.getFirst().getEntityId()).isNotNull();
        }

        @Test
        @DisplayName("in-app is recorded SENT; unconfigured channels are SKIPPED, never SENT")
        void deliveryRecordsAreHonest() {
            Long teacher = teacherWithLogin("Ada");

            NoticeResponse draft =
                    as(() -> notices.create(request("Staff meeting", NoticeAudience.TEACHERS)));
            as(() -> notices.publish(draft.id()));

            Notification delivered = as(() ->
                    notificationRepository.findInbox(teacher, PageRequest.of(0, 10))
                            .getContent().getFirst());

            List<NotificationDelivery> rows =
                    as(() -> deliveryRepository.findByNotificationId(delivered.getId()));

            // One attempt per channel, so a school can see exactly which
            // pipes reached them.
            assertThat(rows).hasSize(DeliveryChannel.values().length);

            assertThat(rows).filteredOn(r -> r.getChannel() == DeliveryChannel.IN_APP)
                    .singleElement()
                    .satisfies(row -> {
                        assertThat(row.getStatus()).isEqualTo(DeliveryStatus.SENT);
                        assertThat(row.getSentAt()).isNotNull();
                    });

            // The point of the whole arrangement: nothing claims to have been
            // sent when no provider was ever contacted.
            assertThat(rows).filteredOn(r -> r.getChannel() != DeliveryChannel.IN_APP)
                    .hasSize(3)
                    .allSatisfy(row -> {
                        assertThat(row.getStatus()).isEqualTo(DeliveryStatus.SKIPPED);
                        assertThat(row.getSentAt()).isNull();
                        assertThat(row.getError()).contains("no provider configured");
                    });
        }

        @Test
        @DisplayName("publishing twice is refused")
        void publicationIsOneWay() {
            NoticeResponse draft = as(() -> notices.create(request("Once", NoticeAudience.STAFF)));
            as(() -> notices.publish(draft.id()));

            assertThatThrownBy(() -> as(() -> notices.publish(draft.id())))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already published");
        }

        @Test
        @DisplayName("a published notice can no longer be edited or deleted")
        void publishedNoticesAreFrozen() {
            NoticeResponse draft = as(() -> notices.create(request("Final", NoticeAudience.STAFF)));
            as(() -> notices.publish(draft.id()));

            // Editing would leave the board and the inbox disagreeing about
            // what the school said.
            assertThatThrownBy(() -> as(() -> notices.update(draft.id(),
                    request("Rewritten", NoticeAudience.STAFF))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("no longer be edited");

            assertThatThrownBy(() -> as(() -> {
                notices.delete(draft.id());
                return null;
            }))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Archive it instead");
        }

        @Test
        @DisplayName("archiving takes it off the board but leaves delivered copies alone")
        void archivingDoesNotRewriteHistory() {
            Long teacher = teacherWithLogin("Ada");

            NoticeResponse draft =
                    as(() -> notices.create(request("Withdrawn", NoticeAudience.TEACHERS)));
            as(() -> notices.publish(draft.id()));
            as(() -> notices.archive(draft.id()));

            assertThat(as(() -> notices.board())).isEmpty();
            // Deleting somebody's copy of what they were told is not
            // withdrawal, it is rewriting the record.
            assertThat(as(() -> notificationRepository.countByUserId(teacher))).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("The board (NOT-2)")
    class Board {

        @Test
        @DisplayName("a notice scheduled for later is published but not yet current")
        void windowGovernsVisibility() {
            Instant now = Instant.now();

            NoticeResponse scheduled = as(() -> notices.create(new NoticeRequest(
                    "Next term", "Future news", NoticeAudience.ALL, null, null,
                    now.plus(5, ChronoUnit.DAYS), null, false)));
            as(() -> notices.publish(scheduled.id()));

            assertThat(as(() -> notices.board())).isEmpty();

            // It IS published -- not being current yet is a different fact
            // from not having been released, which is why the status stands.
            assertThat(as(() -> notices.get(scheduled.id())).status())
                    .isEqualTo(NoticeStatus.PUBLISHED);
            assertThat(as(() -> notices.get(scheduled.id())).current()).isFalse();
        }

        @Test
        @DisplayName("an already-expired notice cannot be published")
        void expiredNoticesCannotBePublished() {
            Instant now = Instant.now();

            NoticeResponse expired = as(() -> notices.create(new NoticeRequest(
                    "Last term", "Old news", NoticeAudience.TEACHERS, null, null,
                    now.minus(10, ChronoUnit.DAYS), now.minus(1, ChronoUnit.DAYS), false)));

            // Publishing would put it in every inbox while the board never
            // shows it. That is a mistyped date, not an intention.
            assertThatThrownBy(() -> as(() -> notices.publish(expired.id())))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("stopped being current");

            assertThat(as(() -> notificationRepository.count())).isZero();
        }

        @Test
        @DisplayName("pinned notices come first, then the newest")
        void pinnedFirst() {
            NoticeResponse ordinary =
                    as(() -> notices.create(request("Ordinary", NoticeAudience.ALL)));
            as(() -> notices.publish(ordinary.id()));

            NoticeResponse pinned = as(() -> notices.create(new NoticeRequest(
                    "Pinned", "Important", NoticeAudience.ALL, null, null, null, null, true)));
            as(() -> notices.publish(pinned.id()));

            assertThat(as(() -> notices.board()))
                    .extracting(NoticeResponse::title)
                    .containsExactly("Pinned", "Ordinary");
        }
    }

    // =====================================================================
    // The inbox (NOT-3)
    // =====================================================================

    @Nested
    @DisplayName("The inbox")
    class Inbox {

        @Test
        @DisplayName("the unread count is the badge, and marking read moves it")
        void unreadCountTracksReads() {
            Long teacher = teacherWithLogin("Ada");

            NoticeResponse first = as(() -> notices.create(request("One", NoticeAudience.TEACHERS)));
            as(() -> notices.publish(first.id()));
            NoticeResponse second = as(() -> notices.create(request("Two", NoticeAudience.TEACHERS)));
            as(() -> notices.publish(second.id()));

            signInAsExisting(teacher);
            assertThat(as(() -> inbox.unreadCount()).unread()).isEqualTo(2);

            NotificationResponse oldest = as(() ->
                    inbox.inbox(true, PageRequest.of(0, 10))).content().getLast();
            as(() -> inbox.markRead(oldest.id()));

            assertThat(as(() -> inbox.unreadCount()).unread()).isEqualTo(1);
        }

        @Test
        @DisplayName("marking read twice does not move the timestamp")
        void markingReadIsIdempotent() {
            Long teacher = teacherWithLogin("Ada");
            NoticeResponse notice = as(() -> notices.create(request("One", NoticeAudience.TEACHERS)));
            as(() -> notices.publish(notice.id()));

            signInAsExisting(teacher);
            NotificationResponse item =
                    as(() -> inbox.inbox(false, PageRequest.of(0, 10))).content().getFirst();

            Instant firstRead = as(() -> inbox.markRead(item.id())).readAt();
            Instant secondRead = as(() -> inbox.markRead(item.id())).readAt();

            // The first read is the one that counts.
            //
            // Compared at millisecond precision deliberately. The first call
            // returns the Instant still in memory, which Java holds to
            // nanoseconds; the second returns it after a round trip through a
            // PostgreSQL TIMESTAMPTZ, which stores microseconds. Asserting
            // exact equality would be testing the database's precision rather
            // than the idempotence this case is about.
            assertThat(secondRead.truncatedTo(ChronoUnit.MILLIS))
                    .isEqualTo(firstRead.truncatedTo(ChronoUnit.MILLIS));
        }

        @Test
        @DisplayName("read-all clears the badge in one statement")
        void readAllClearsEverything() {
            Long teacher = teacherWithLogin("Ada");
            for (String title : List.of("One", "Two", "Three")) {
                NoticeResponse notice =
                        as(() -> notices.create(request(title, NoticeAudience.TEACHERS)));
                as(() -> notices.publish(notice.id()));
            }

            signInAsExisting(teacher);
            assertThat(as(() -> inbox.unreadCount()).unread()).isEqualTo(3);

            assertThat(as(() -> inbox.markAllRead()).unread()).isZero();
            assertThat(as(() -> inbox.unreadCount()).unread()).isZero();
        }

        @Test
        @DisplayName("another user's notification is 404, not 403")
        void oneInboxPerPerson() {
            Long ada = teacherWithLogin("Ada");
            Long brij = teacherWithLogin("Brij");

            NoticeResponse notice =
                    as(() -> notices.create(request("Staff meeting", NoticeAudience.TEACHERS)));
            as(() -> notices.publish(notice.id()));

            signInAsExisting(ada);
            NotificationResponse adasCopy =
                    as(() -> inbox.inbox(false, PageRequest.of(0, 10))).content().getFirst();

            signInAsExisting(brij);
            // 403 would confirm that a notification with that id exists.
            assertThatThrownBy(() -> as(() -> inbox.markRead(adasCopy.id())))
                    .isInstanceOf(ResourceNotFoundException.class);

            // Brij sees only his own copy, never Ada's.
            assertThat(as(() -> inbox.inbox(false, PageRequest.of(0, 10))).content())
                    .hasSize(1)
                    .noneMatch(item -> item.id().equals(adasCopy.id()));
        }

        @Test
        @DisplayName("the channel report says in-app only, from the registered adapters")
        void channelStatusIsDerivedNotHardCoded() {
            ChannelStatusResponse status = as(() -> inbox.channelStatus());

            assertThat(status.inAppOnly()).isTrue();
            assertThat(status.channels()).hasSize(DeliveryChannel.values().length);
            assertThat(status.channels())
                    .filteredOn(ChannelStatusResponse.Channel::available)
                    .extracting(ChannelStatusResponse.Channel::channel)
                    .containsExactly(DeliveryChannel.IN_APP);
        }
    }

    // =====================================================================
    // Audience resolution -- portal eligibility is covered by AudienceResolverTest
    // =====================================================================

    @Nested
    @DisplayName("Audience resolution")
    class Audiences {

        @Test
        @DisplayName("STAFF means people with a staff record, not every login")
        void staffIsNarrowerThanEveryone() {
            Long teacher = teacherWithLogin("Ada");

            AudienceResolver.Audience staff =
                    as(() -> audiences.resolve(NoticeAudience.STAFF, null, null));
            AudienceResolver.Audience everyone =
                    as(() -> audiences.resolve(NoticeAudience.ALL, null, null));

            // The administrator account created with the school has no staff
            // row, so "all staff" is genuinely a smaller group than "everyone".
            assertThat(staff.userIds()).containsExactly(teacher);
            assertThat(everyone.userIds()).contains(teacher, adminUserId);
        }

        @Test
        @DisplayName("with no portal accounts, family audiences reach nobody and say why")
        void familyAudiencesCarryTheirReason() {
            // Staff exist; nobody has portal access. None of the family
            // audiences may fall back to reaching them.
            teacherWithLogin("Ada");

            for (NoticeAudience audience : List.of(NoticeAudience.PARENTS,
                    NoticeAudience.STUDENTS, NoticeAudience.CLASS, NoticeAudience.SECTION)) {

                AudienceResolver.Audience resolved =
                        as(() -> audiences.resolve(audience, null, null));

                assertThat(resolved.isEmpty())
                        .as("%s reaches nobody without portal accounts", audience).isTrue();
                assertThat(resolved.emptinessReason())
                        .as("%s says why", audience).isNotBlank();
            }
        }
    }

    // =====================================================================
    // System events (NOT-4)
    // =====================================================================

    @Nested
    @DisplayName("System events")
    class SystemEventsRaised {

        @Test
        @DisplayName("publishing results announces it once")
        void resultPublicationRaisesAnEvent() {
            StudentDetail pupil = enrolledStudent("Ravi");
            ExamResponse exam = as(() -> exams.create(new ExamRequest(
                    "Mid-Term", ExamType.MIDTERM, new BigDecimal("100.00"),
                    LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 10))));

            ExamScheduleResponse paper = as(() -> exams.addSchedule(exam.id(),
                    new ExamScheduleRequest(grade.id(), subject(), LocalDate.of(2026, 9, 1),
                            null, null, new BigDecimal("100.00"), new BigDecimal("40.00"), null)));

            as(() -> marks.save(new SaveMarksRequest(paper.id(),
                    List.of(new MarkEntry(pupil.id(), new BigDecimal("75.00"), false, null))),
                    section.id()));

            as(() -> exams.publish(exam.id()));

            assertThat(recordedEvents.stream(SystemEvents.ResultsPublished.class))
                    .singleElement()
                    .satisfies(event -> {
                        assertThat(event.examName()).isEqualTo("Mid-Term");
                        assertThat(event.schoolId()).isEqualTo(schoolId);
                    });
        }

        @Test
        @DisplayName("entering marks announces nothing; only publication does")
        void marksEntryIsSilent() {
            StudentDetail pupil = enrolledStudent("Ravi");
            ExamResponse exam = as(() -> exams.create(new ExamRequest(
                    "Mid-Term", ExamType.MIDTERM, new BigDecimal("100.00"),
                    LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 10))));

            ExamScheduleResponse paper = as(() -> exams.addSchedule(exam.id(),
                    new ExamScheduleRequest(grade.id(), subject(), LocalDate.of(2026, 9, 1),
                            null, null, new BigDecimal("100.00"), new BigDecimal("40.00"), null)));

            as(() -> marks.save(new SaveMarksRequest(paper.id(),
                    List.of(new MarkEntry(pupil.id(), new BigDecimal("75.00"), false, null))),
                    section.id()));

            // Announcing a draft is how a school ends up correcting a number a
            // parent has already seen.
            assertThat(recordedEvents.stream(SystemEvents.ResultsPublished.class)).isEmpty();
        }

        @Test
        @DisplayName("the listener survives an audience that reaches nobody")
        void listenerToleratesAnEmptyAudience() {
            StudentDetail pupil = enrolledStudent("Ravi");
            ExamResponse exam = as(() -> exams.create(new ExamRequest(
                    "Mid-Term", ExamType.MIDTERM, new BigDecimal("100.00"),
                    LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 10))));

            ExamScheduleResponse paper = as(() -> exams.addSchedule(exam.id(),
                    new ExamScheduleRequest(grade.id(), subject(), LocalDate.of(2026, 9, 1),
                            null, null, new BigDecimal("100.00"), new BigDecimal("40.00"), null)));

            as(() -> marks.save(new SaveMarksRequest(paper.id(),
                    List.of(new MarkEntry(pupil.id(), new BigDecimal("75.00"), false, null))),
                    section.id()));

            // The publication itself must succeed whatever the fan-out does.
            assertThat(as(() -> exams.publish(exam.id())).status().name()).isEqualTo("PUBLISHED");
            // And no notification was invented for a staff member who was
            // never the audience.
            assertThat(as(() -> notificationRepository.count())).isZero();
        }
    }

    // =====================================================================
    // Fixtures
    // =====================================================================

    private NoticeRequest request(String title, NoticeAudience audience) {
        return new NoticeRequest(title, "Body of " + title, audience,
                null, null, null, null, false);
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    /** Signs in as a real persisted user, so permissions come from the V3 seed. */
    private Long signInAs(String roleCode, String local) {
        Long userId = as(() -> {
            Role role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId,
                    local + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Test", roleCode);
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        signInAsExisting(userId);
        return userId;
    }

    private void signInAsExisting(Long userId) {
        User loaded = as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow());
        UserPrincipal principal = UserPrincipal.from(loaded);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
    }

    /**
     * Hires a teaching staff member with a real TEACHER login.
     *
     * <p>Returns their user id, which is what an audience resolves to. The
     * caller stays signed in as the administrator: a test that only wanted a
     * recipient must not be left authenticated as one.
     */
    private Long teacherWithLogin(String firstName) {
        String email = firstName.toLowerCase()
                + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test";

        as(() -> staffService.hire(new StaffRequest(
                firstName, "Teacher", Gender.FEMALE, "+923001234567", "Teacher",
                StaffType.TEACHING, LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20),
                null, null, null, null, null, "Mathematics", "MSc", 8,
                new BigDecimal("75000.00"),
                new CreateLoginRequest(email, "TeacherPass12345", "TEACHER"))));

        return as(() -> userRepository.findAllByEmail(email)).getFirst().getId();
    }

    private StudentDetail enrolledStudent(String first) {
        StudentDetail admitted = as(() -> students.admit(new StudentRequest(
                first, "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER,
                LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));

        as(() -> enrollments.enrol(new EnrollmentRequest(admitted.id(), section.id(), null, null)));
        return admitted;
    }

    /** The one subject in the curriculum, created with the class in setUp. */
    private UUID subject() {
        return maths.id();
    }
}
