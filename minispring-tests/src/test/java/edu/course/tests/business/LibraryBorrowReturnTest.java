package edu.course.tests.business;

import edu.course.library.domain.BookNotFoundException;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.BookStatus;
import edu.course.library.domain.LibraryException;
import edu.course.library.domain.LoanRecord;
import edu.course.library.domain.LoanStatus;
import edu.course.library.domain.ReaderNotFoundException;
import edu.course.library.event.LibraryEventType;
import edu.course.tests.fixtures.LibraryFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * T15 主体：借阅、归还、挂失的业务规则（L03—L08）。
 * 通过 LibraryService 走完整模板方法链路，手动装配，不依赖容器。
 */
@DisplayName("L03—L08 图书借阅与归还业务规则")
class LibraryBorrowReturnTest {

    private LibraryFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new LibraryFixture();
    }

    @Test
    @DisplayName("L03 学生借阅：图书转为已借出，记录应还日期为借出日 + 14 天")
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
    @DisplayName("L03 教师借阅：应还日期为借出日 + 30 天")
    void teacherBorrowCreatesThirtyDayLoan() {
        LoanRecord record = fixture.service().borrow(LibraryFixture.TEACHER_ID, LibraryFixture.BOOK_A);

        assertEquals(LibraryFixture.TODAY.plusDays(30), record.dueDate());
        assertEquals(BookStatus.BORROWED, fixture.book(LibraryFixture.BOOK_A).status());
    }

    @Test
    @DisplayName("L04 已借出的图书再次借阅失败，且状态、记录、事件都不变")
    void borrowUnavailableBookHasNoSideEffects() {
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
    @DisplayName("L04 未登记的读者或图书给出明确异常")
    void borrowUnknownReaderOrBookFails() {
        assertThrows(ReaderNotFoundException.class,
                () -> fixture.service().borrow("S999", LibraryFixture.BOOK_A));
        assertThrows(BookNotFoundException.class,
                () -> fixture.service().borrow(LibraryFixture.STUDENT_ID, "B999"));

        assertEquals(0, fixture.recordCount());
        assertEquals(0, fixture.recorder().count());
    }

    @Test
    @DisplayName("L05 借阅人归还：记录置为已归还、图书回到可借、发布归还事件")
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
    @DisplayName("L06 非借阅人代为归还被拒绝，图书与记录保持原状")
    void returnByAnotherReaderIsRejected() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        LibraryException error = assertThrows(LibraryException.class,
                () -> fixture.service().returnBook(LibraryFixture.SECOND_STUDENT_ID, LibraryFixture.BOOK_A));

        assertTrue(error.getMessage().contains("不能归还"), error.getMessage());
        assertEquals(BookStatus.BORROWED, fixture.book(LibraryFixture.BOOK_A).status());
        assertEquals(LoanStatus.BORROWED, fixture.service().findActiveLoan(LibraryFixture.BOOK_A).orElseThrow().status());
        assertEquals(0, fixture.recorder().countOf(LibraryEventType.RETURNED));
    }

    @Test
    @DisplayName("L06 未借出的图书归还失败")
    void returnWithoutLoanFails() {
        BookStateException error = assertThrows(BookStateException.class,
                () -> fixture.service().returnBook(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_B));

        assertTrue(error.getMessage().contains("不能归还"));
        assertEquals(BookStatus.AVAILABLE, fixture.book(LibraryFixture.BOOK_B).status());
    }

    @Test
    @DisplayName("L07 借出期间挂失：图书与记录同时进入遗失状态")
    void lostReportMarksBookAndRecordLost() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        LoanRecord lost = fixture.service().reportLost(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(LoanStatus.LOST, lost.status());
        assertEquals(BookStatus.LOST, fixture.book(LibraryFixture.BOOK_A).status());
        assertEquals(1, fixture.recorder().countOf(LibraryEventType.LOST));
        assertTrue(fixture.service().findActiveLoan(LibraryFixture.BOOK_A).isEmpty());
    }

    @Test
    @DisplayName("L07 应还日当天不算逾期，逾期天数按超过天数计算")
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
    @DisplayName("L08 归还后可再次借阅，历史记录完整保留")
    void bookCanBeBorrowedAgainAfterReturn() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        fixture.moveTo(LibraryFixture.TODAY.plusDays(5));
        fixture.service().returnBook(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        fixture.moveTo(LibraryFixture.TODAY.plusDays(6));
        LoanRecord second = fixture.service().borrow(LibraryFixture.SECOND_STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(2, fixture.recordCount());
        List<LoanRecord> records = fixture.records().findAll();
        assertEquals(LoanStatus.RETURNED, records.get(0).status());
        assertEquals(LoanStatus.BORROWED, records.get(1).status());
        assertEquals(second.id(), records.get(1).id());
        assertEquals(BookStatus.BORROWED, fixture.book(LibraryFixture.BOOK_A).status());
    }

    @Test
    @DisplayName("L08 可借列表只包含可借图书")
    void availableBooksExcludeBorrowedOnes() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        List<String> availableIds = fixture.service().availableBooks().stream().map(book -> book.id()).toList();

        assertEquals(List.of(LibraryFixture.BOOK_B, LibraryFixture.BOOK_C), availableIds);
    }
}
