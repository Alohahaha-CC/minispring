package edu.course.tests.business;

import edu.course.library.domain.BookStateException;
import edu.course.library.event.BookBorrowedEvent;
import edu.course.library.event.LibraryEventBus;
import edu.course.library.listener.AuditListener;
import edu.course.library.listener.NoticeListener;
import edu.course.library.notification.EmailNoticeSender;
import edu.course.library.notification.LegacySmsClient;
import edu.course.library.notification.SmsNoticeAdapter;
import edu.course.tests.fixtures.LibraryFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T16：借阅成功后通知监听器与审计监听器各收到一次，失败不触发。
 *
 * <p>这里用手动装配的事件总线订阅真实监听器，不需要容器；容器装配版本留给 T18。</p>
 */
@DisplayName("T16 借阅成功事件：通知与审计各一次，失败不触发")
class LibraryNoticeListenerTest {

    private LibraryFixture fixture;
    private EmailNoticeSender email;
    private AuditListener audit;
    private NoticeListener notice;

    @BeforeEach
    void setUp() {
        fixture = new LibraryFixture();
        email = new EmailNoticeSender();
        audit = new AuditListener();
        notice = new NoticeListener(email);
        LibraryEventBus bus = fixture.eventBus();
        bus.subscribe(notice);
        bus.subscribe(audit);
    }

    @Test
    @DisplayName("借阅成功：通知一次、审计一次，收件人与正文取自事件快照")
    void successfulBorrowNotifiesAndAuditsOnce() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(1, email.count());
        assertEquals(LibraryFixture.STUDENT_ID, email.last().recipient());
        assertEquals("借阅成功:B001:数据结构:应还" + LibraryFixture.TODAY.plusDays(14),
                email.last().message());

        assertEquals(1, audit.count());
        assertTrue(audit.last().startsWith("审计:借阅成功:读者S001:图书B001"), audit.last());
    }

    @Test
    @DisplayName("借阅失败：图书状态与记录不变，通知与审计都不触发")
    void failedBorrowTriggersNothing() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        int noticesBefore = email.count();
        int auditsBefore = audit.count();
        int recordsBefore = fixture.recordCount();

        assertThrows(BookStateException.class,
                () -> fixture.service().borrow(LibraryFixture.SECOND_STUDENT_ID, LibraryFixture.BOOK_A));

        assertEquals(noticesBefore, email.count());
        assertEquals(auditsBefore, audit.count());
        assertEquals(recordsBefore, fixture.recordCount());
    }

    @Test
    @DisplayName("归还事件只进审计、不发借阅通知：通知仍是 1 次，审计 2 次")
    void returnEventIsAuditedButNotNotified() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        fixture.service().returnBook(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(1, email.count());
        assertEquals(2, audit.count());
        assertTrue(audit.last().startsWith("审计:归还成功:读者S001:图书B001"), audit.last());
    }

    @Test
    @DisplayName("换成短信渠道不需要改借阅流程与监听器主体：只替换注入的 NoticeSender")
    void switchingToSmsKeepsWorkflowUntouched() {
        LegacySmsClient smsClient = new LegacySmsClient();
        LibraryFixture smsFixture = new LibraryFixture();
        NoticeListener smsNotice = new NoticeListener(new SmsNoticeAdapter(smsClient));
        smsFixture.eventBus().subscribe(smsNotice);

        var loan = smsFixture.service().borrow(LibraryFixture.TEACHER_ID, LibraryFixture.BOOK_B);

        assertEquals(1, smsClient.pushCount());
        assertEquals(LibraryFixture.TEACHER_ID, smsClient.pushes().get(0).phone());
        assertEquals("借阅成功:B002:操作系统:应还" + LibraryFixture.TODAY.plusDays(30),
                smsClient.pushes().get(0).text());
        assertEquals(30, java.time.temporal.ChronoUnit.DAYS.between(loan.borrowDate(), loan.dueDate()));
    }

    @Test
    @DisplayName("事件类型仍是借阅成功，监听器按 type 分流而不是靠 instanceof 猜测")
    void eventTypeDrivesDispatching() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        var event = assertInstanceOf(BookBorrowedEvent.class, fixture.recorder().last());
        assertEquals("BORROWED", event.type().name());
    }
}
