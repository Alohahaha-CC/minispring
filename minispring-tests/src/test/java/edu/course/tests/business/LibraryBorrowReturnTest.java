package edu.course.tests.business;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookNotFoundException;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.BookStatus;
import edu.course.library.domain.LibraryException;
import edu.course.library.domain.LoanRecord;
import edu.course.library.domain.LoanStatus;
import edu.course.library.domain.ReaderNotFoundException;
import edu.course.library.event.LibraryEventType;
import edu.course.library.listener.AuditListener;
import edu.course.library.listener.NoticeListener;
import edu.course.library.notification.EmailNoticeSender;
import edu.course.tests.fixtures.LibraryFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 借阅、归还、维修拒绝与挂失的业务规则，全部走 LibraryService 的模板方法链路。
 *
 * <p>编号严格对应任务书 6.3：L01 学生借、L02 教师借、L03 再借已借出、L04 借维修中、L05 归还。
 * L06（容器 + 监控）、L07 / L08（短信）分别属于框架集成与适配器测试，不在本类。
 * 本组额外保留的挂失与逾期等规则标为"补充"，不占用验收编号。</p>
 */
@DisplayName("B01—B05 / L01—L05 借阅、归还与维修拒绝")
class LibraryBorrowReturnTest {

    private LibraryFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new LibraryFixture();
    }

    @Test
    @DisplayName("L01 学生借阅：14 天、转为已借出、记录 +1、监听器各收到一次")
    void studentBorrowCreatesFourteenDayLoan() {
        LoanRecord record = fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(LoanStatus.BORROWED, record.status());
        assertEquals(LibraryFixture.TODAY, record.borrowDate());
        assertEquals(LibraryFixture.TODAY.plusDays(14), record.dueDate());
        assertEquals(BookStatus.BORROWED, fixture.book(LibraryFixture.BOOK_A).status());
        assertTrue(fixture.service().findActiveLoan(LibraryFixture.BOOK_A).isPresent());
        assertEquals(1, fixture.recordCount());
        assertEquals(1, fixture.recorder().countOf(LibraryEventType.BORROWED));
    }

    @Test
    @DisplayName("L02 教师借阅：30 天、转为已借出、记录 +1")
    void teacherBorrowCreatesThirtyDayLoan() {
        LoanRecord record = fixture.service().borrow(LibraryFixture.TEACHER_ID, LibraryFixture.BOOK_A);

        assertEquals(LibraryFixture.TODAY.plusDays(30), record.dueDate());
        assertEquals(BookStatus.BORROWED, fixture.book(LibraryFixture.BOOK_A).status());
        assertEquals(1, fixture.recordCount());
        assertEquals(1, fixture.recorder().countOf(LibraryEventType.BORROWED));
    }

    @Test
    @DisplayName("L03 再借已借出图书：拒绝，状态、记录与事件都不变")
    void borrowBorrowedBookHasNoSideEffects() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        int recordsBefore = fixture.recordCount();
        int eventsBefore = fixture.recorder().count();

        BookStateException error = assertThrows(BookStateException.class,
                () -> fixture.service().borrow(LibraryFixture.SECOND_STUDENT_ID, LibraryFixture.BOOK_A));

        assertTrue(error.getMessage().contains("不能借阅"), error.getMessage());
        assertEquals(BookStatus.BORROWED, fixture.book(LibraryFixture.BOOK_A).status());
        assertEquals(recordsBefore, fixture.recordCount(), "失败的借阅不能新增记录");
        assertEquals(eventsBefore, fixture.recorder().count(), "失败的借阅不能发布事件");
    }

    @Test
    @DisplayName("L04 借维修中的图书：拒绝，状态、记录、事件、通知与审计都不新增")
    void borrowMaintenanceBookHasNoSideEffects() {
        fixture.book(LibraryFixture.BOOK_A).sendToMaintenance();
        EmailNoticeSender email = new EmailNoticeSender();
        AuditListener audit = new AuditListener();
        fixture.eventBus().subscribe(new NoticeListener(email));
        fixture.eventBus().subscribe(audit);

        ArrayList<Integer> before = snapshotCounters();
        int recordsBefore = fixture.recordCount();
        int eventsBefore = fixture.recorder().count();

        BookStateException error = assertThrows(BookStateException.class,
                () -> fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A));

        assertTrue(error.getMessage().contains("不能借阅"), error.getMessage());
        assertEquals(BookStatus.MAINTENANCE, fixture.book(LibraryFixture.BOOK_A).status(),
                "被拒绝的借阅不能改变图书状态");
        assertEquals(recordsBefore, fixture.recordCount(), "不能新增借阅记录");
        assertEquals(eventsBefore, fixture.recorder().count(), "不能发布借阅成功事件");
        assertEquals(0, email.count(), "通知监听器不应被调用");
        assertEquals(0, audit.count(), "审计监听器不应被调用");
        assertTrue(fixture.service().findActiveLoan(LibraryFixture.BOOK_A).isEmpty());
        assertEquals(before, snapshotCounters(), "记录数、事件数、可借数量都应保持不变");
    }

    @Test
    @DisplayName("L05 归还已借出图书：记录置为已归还、图书回到可借")
    void returnByBorrowerClosesLoan() {
        LoanRecord borrowed = fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        fixture.moveTo(LibraryFixture.TODAY.plusDays(3));

        LoanRecord closed = fixture.service().returnBook(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(borrowed.id(), closed.id(), "归还应更新同一笔记录，而不是新建");
        assertEquals(LoanStatus.RETURNED, closed.status());
        assertEquals(LibraryFixture.TODAY.plusDays(3), closed.returnDate());
        assertEquals(BookStatus.AVAILABLE, fixture.book(LibraryFixture.BOOK_A).status());
        assertTrue(fixture.service().findActiveLoan(LibraryFixture.BOOK_A).isEmpty());
        assertEquals(1, fixture.recordCount());
        assertEquals(1, fixture.recorder().countOf(LibraryEventType.RETURNED));
    }

    @Test
    @DisplayName("L05 归还后可以再次借阅，每笔借阅保留一条记录")
    void bookCanBeBorrowedAgainAfterReturn() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        fixture.moveTo(LibraryFixture.TODAY.plusDays(5));
        fixture.service().returnBook(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        fixture.moveTo(LibraryFixture.TODAY.plusDays(6));
        LoanRecord second = fixture.service().borrow(LibraryFixture.SECOND_STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(2, fixture.recordCount(), "每笔借阅一条记录，不是每次状态变化一条");
        List<LoanRecord> records = fixture.records().findAll();
        assertEquals(LoanStatus.RETURNED, records.get(0).status());
        assertEquals(LoanStatus.BORROWED, records.get(1).status());
        assertEquals(second.id(), records.get(1).id());
        assertEquals(BookStatus.BORROWED, fixture.book(LibraryFixture.BOOK_A).status());
    }

    @Test
    @DisplayName("补充：未登记的读者或图书给出明确异常，且不产生记录与事件")
    void borrowUnknownReaderOrBookFails() {
        assertThrows(ReaderNotFoundException.class,
                () -> fixture.service().borrow("S999", LibraryFixture.BOOK_A));
        assertThrows(BookNotFoundException.class,
                () -> fixture.service().borrow(LibraryFixture.STUDENT_ID, "B999"));

        assertEquals(0, fixture.recordCount());
        assertEquals(0, fixture.recorder().count());
    }

    @Test
    @DisplayName("补充：非借阅人代为归还被拒绝，图书与记录保持原状")
    void returnByAnotherReaderIsRejected() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        LibraryException error = assertThrows(LibraryException.class,
                () -> fixture.service().returnBook(LibraryFixture.SECOND_STUDENT_ID, LibraryFixture.BOOK_A));

        assertTrue(error.getMessage().contains("不能归还"), error.getMessage());
        assertEquals(BookStatus.BORROWED, fixture.book(LibraryFixture.BOOK_A).status());
        assertEquals(LoanStatus.BORROWED,
                fixture.service().findActiveLoan(LibraryFixture.BOOK_A).orElseThrow().status());
        assertEquals(0, fixture.recorder().countOf(LibraryEventType.RETURNED));
    }

    @Test
    @DisplayName("补充：未借出的图书归还失败")
    void returnWithoutLoanFails() {
        BookStateException error = assertThrows(BookStateException.class,
                () -> fixture.service().returnBook(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_B));

        assertTrue(error.getMessage().contains("不能归还"));
        assertEquals(BookStatus.AVAILABLE, fixture.book(LibraryFixture.BOOK_B).status());
    }

    @Test
    @DisplayName("补充：维修中的图书归还同样被拒绝")
    void returnMaintenanceBookFails() {
        fixture.book(LibraryFixture.BOOK_B).sendToMaintenance();

        BookStateException error = assertThrows(BookStateException.class,
                () -> fixture.service().returnBook(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_B));

        assertTrue(error.getMessage().contains("不能归还"));
        assertEquals(BookStatus.MAINTENANCE, fixture.book(LibraryFixture.BOOK_B).status());
    }

    @Test
    @DisplayName("补充：借出期间挂失，图书与记录同时进入遗失状态")
    void lostReportMarksBookAndRecordLost() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        LoanRecord lost = fixture.service().reportLost(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(LoanStatus.LOST, lost.status());
        assertEquals(BookStatus.LOST, fixture.book(LibraryFixture.BOOK_A).status());
        assertEquals(1, fixture.recorder().countOf(LibraryEventType.LOST));
        assertTrue(fixture.service().findActiveLoan(LibraryFixture.BOOK_A).isEmpty());
    }

    @Test
    @DisplayName("补充：应还日当天不算逾期，逾期天数按超过天数计算")
    void overdueIsComputedFromDueDate() {
        LoanRecord record = fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        LocalDate dueDate = record.dueDate();

        fixture.moveTo(dueDate);
        assertFalse(record.overdue(dueDate));
        assertEquals(0, record.overdueDays(dueDate));

        fixture.moveTo(dueDate.plusDays(6));
        assertTrue(record.overdue(dueDate.plusDays(6)));
        assertEquals(6, record.overdueDays(dueDate.plusDays(6)));
    }

    @Test
    @DisplayName("补充：可借列表只包含可借图书，排除已借出与维修中")
    void availableBooksExcludeBorrowedAndMaintenanceOnes() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        fixture.book(LibraryFixture.BOOK_B).sendToMaintenance();

        List<String> availableIds = fixture.service().availableBooks()
                .stream().map(Book::id).toList();

        assertEquals(List.of(LibraryFixture.BOOK_C), availableIds);
    }

    /** 记录关键计数器，用于断言失败操作完全没有副作用。 */
    private ArrayList<Integer> snapshotCounters() {
        ArrayList<Integer> counters = new ArrayList<>();
        counters.add(fixture.recordCount());
        counters.add(fixture.recorder().count());
        counters.add(fixture.service().availableBooks().size());
        return counters;
    }
}
