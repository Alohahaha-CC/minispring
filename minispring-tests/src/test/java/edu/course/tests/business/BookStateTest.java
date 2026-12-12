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

/**
 * 图书状态机（状态模式）的单元测试，直接驱动 Book，不经过服务层。
 *
 * <p>对应任务书 B02（AVAILABLE / BORROWED / MAINTENANCE，只有 AVAILABLE 可借）、
 * B04（维修中借阅拒绝且状态不变）、B05（只有 BORROWED 可归还）。
 * LOST 是本组额外保留的挂失终态。</p>
 */
@DisplayName("B02 / B04 / B05 图书状态机：可借、已借出、维修中、已遗失")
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
    @DisplayName("可借图书送修后为维修中，维修中的图书拒绝借阅")
    void maintenanceBookRejectsBorrow() {
        book.sendToMaintenance();
        assertEquals(BookStatus.MAINTENANCE, book.status());

        BookStateException error = assertThrows(BookStateException.class, book::borrow);

        assertTrue(error.getMessage().contains("不能借阅"), error.getMessage());
        assertEquals(BookStatus.MAINTENANCE, error.currentStatus());
        assertEquals(BookStatus.MAINTENANCE, book.status(), "被拒绝的借阅不能改变状态");
    }

    @Test
    @DisplayName("维修中的图书拒绝归还")
    void maintenanceBookRejectsReturn() {
        book.sendToMaintenance();

        BookStateException error = assertThrows(BookStateException.class, book::returnBack);

        assertTrue(error.getMessage().contains("不能归还"), error.getMessage());
        assertEquals(BookStatus.MAINTENANCE, book.status());
    }

    @Test
    @DisplayName("维修中的图书不能挂失，也不能重复送修")
    void maintenanceBookRejectsLostAndSecondMaintenance() {
        book.sendToMaintenance();

        assertThrows(BookStateException.class, book::reportLost);
        assertThrows(BookStateException.class, book::sendToMaintenance);
        assertEquals(BookStatus.MAINTENANCE, book.status());
    }

    @Test
    @DisplayName("维修结束回到可借，之后可以正常借阅")
    void finishMaintenanceReturnsToAvailable() {
        book.sendToMaintenance();

        book.finishMaintenance();

        assertEquals(BookStatus.AVAILABLE, book.status());
        book.borrow();
        assertEquals(BookStatus.BORROWED, book.status());
    }

    @Test
    @DisplayName("已借出的图书不能送修，必须先归还")
    void borrowedBookCannotBeSentToMaintenance() {
        book.borrow();

        assertThrows(BookStateException.class, book::sendToMaintenance);
        assertEquals(BookStatus.BORROWED, book.status());
    }

    @Test
    @DisplayName("可借状态不能结束维修")
    void finishMaintenanceWhenAvailableRejected() {
        assertThrows(BookStateException.class, book::finishMaintenance);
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
    @DisplayName("遗失为终态：借阅、归还、挂失、送修、结束维修全部拒绝")
    void lostIsTerminal() {
        book.borrow();
        book.reportLost();

        assertThrows(BookStateException.class, book::borrow);
        assertThrows(BookStateException.class, book::returnBack);
        assertThrows(BookStateException.class, book::reportLost);
        assertThrows(BookStateException.class, book::sendToMaintenance);
        assertThrows(BookStateException.class, book::finishMaintenance);
        assertEquals(BookStatus.LOST, book.status());
    }

    @Test
    @DisplayName("snapshot 拷贝当前状态，原书后续变化不影响快照")
    void snapshotDoesNotFollowLaterTransitions() {
        book.borrow();
        Book snapshot = book.snapshot();

        book.returnBack();

        assertEquals(BookStatus.BORROWED, snapshot.status(), "快照应停留在生成时的状态");
        assertEquals(BookStatus.AVAILABLE, book.status());
    }
}
