package edu.course.tests.business;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.BookStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** T15 组成之一：图书状态机（状态模式）的单元测试，直接驱动 Book，不经过服务层。 */
@DisplayName("L02 图书状态：仅可借可借阅、仅已借出可归还")
class BookStateTest {

    private Book book;

    @BeforeEach
    void setUp() {
        book = new Book("B001", "数据结构", "严蔚敏");
    }

    @Test
    @DisplayName("新登记图书默认可借")
    void newBookIsAvailable() {
        assertEquals(BookStatus.AVAILABLE, book.status());
        assertTrue(book.isAvailable());
    }

    @Test
    @DisplayName("可借图书借出后转为已借出")
    void borrowMovesToBorrowed() {
        book.borrow();

        assertEquals(BookStatus.BORROWED, book.status());
        assertTrue(book.isBorrowed());
    }

    @Test
    @DisplayName("已借出图书再次借阅被拒绝，状态保持不变")
    void borrowTwiceRejected() {
        book.borrow();

        BookStateException error = assertThrows(BookStateException.class, book::borrow);

        assertTrue(error.getMessage().contains("不能借阅"));
        assertEquals(BookStatus.BORROWED, book.status());
        assertEquals(BookStatus.BORROWED, error.currentStatus());
    }

    @Test
    @DisplayName("可借图书不能归还")
    void returnWhenAvailableRejected() {
        BookStateException error = assertThrows(BookStateException.class, book::returnBack);

        assertTrue(error.getMessage().contains("不能归还"));
        assertEquals(BookStatus.AVAILABLE, book.status());
    }

    @Test
    @DisplayName("已借出图书归还后回到可借")
    void returnMovesBackToAvailable() {
        book.borrow();

        book.returnBack();

        assertEquals(BookStatus.AVAILABLE, book.status());
    }

    @Test
    @DisplayName("借出期间可挂失，挂失后为遗失状态")
    void lostDuringLoan() {
        book.borrow();

        book.reportLost();

        assertEquals(BookStatus.LOST, book.status());
    }

    @Test
    @DisplayName("可借图书不能挂失")
    void lostWhenAvailableRejected() {
        assertThrows(BookStateException.class, book::reportLost);

        assertEquals(BookStatus.AVAILABLE, book.status());
    }

    @Test
    @DisplayName("遗失为终态：借阅、归还、挂失全部拒绝")
    void lostIsTerminal() {
        book.borrow();
        book.reportLost();

        assertThrows(BookStateException.class, book::borrow);
        assertThrows(BookStateException.class, book::returnBack);
        assertThrows(BookStateException.class, book::reportLost);
        assertEquals(BookStatus.LOST, book.status());
    }
}
