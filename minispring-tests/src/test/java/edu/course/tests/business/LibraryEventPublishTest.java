package edu.course.tests.business;

import edu.course.library.domain.BookStateException;
import edu.course.library.domain.BookStatus;
import edu.course.library.event.BookBorrowedEvent;
import edu.course.library.event.LibraryEvent;
import edu.course.library.event.LibraryEventListener;
import edu.course.library.event.LibraryEventType;
import edu.course.tests.fixtures.LibraryFixture;
import edu.course.tests.fixtures.RecordingEventListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 观察者模式（事件发布）的行为测试，为 T16 的通知/审计监听器提供契约依据。
 *
 * <p>对应任务书 B06：借阅成功后同步发布一次事件，通知与审计各收到一次；失败不发布。</p>
 */
@DisplayName("B06 事件发布：成功各发一次、失败不发、异常隔离、事件为快照")
class LibraryEventPublishTest {

    private LibraryFixture fixture;

    @BeforeEach
    void setUp() {
        fixture = new LibraryFixture();
    }

    @Test
    @DisplayName("借阅成功后每个监听器各收到一次借阅事件，事件内容与业务结果一致")
    void successfulBorrowNotifiesEveryListenerOnce() {
        RecordingEventListener second = new RecordingEventListener();
        fixture.eventBus().subscribe(second);

        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(1, fixture.recorder().count());
        assertEquals(1, second.count());
        BookBorrowedEvent event = assertInstanceOf(BookBorrowedEvent.class, fixture.recorder().last());
        assertEquals(LibraryEventType.BORROWED, event.type());
        assertEquals(LibraryFixture.STUDENT_ID, event.reader().id());
        assertEquals(LibraryFixture.BOOK_A, event.book().id());
        assertEquals(LibraryFixture.TODAY.plusDays(14), event.loan().dueDate());
    }

    @Test
    @DisplayName("借阅失败时不发布任何事件")
    void failedBorrowPublishesNothing() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        int eventsBefore = fixture.recorder().count();

        assertThrows(BookStateException.class,
                () -> fixture.service().borrow(LibraryFixture.SECOND_STUDENT_ID, LibraryFixture.BOOK_A));

        assertEquals(eventsBefore, fixture.recorder().count());
    }

    @Test
    @DisplayName("监听器抛异常时不影响借阅结果，其他监听器照常收到事件")
    void listenerFailureIsIsolated() {
        fixture.eventBus().subscribe(event -> {
            throw new IllegalStateException("模拟通知发送失败");
        });

        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(BookStatus.BORROWED, fixture.book(LibraryFixture.BOOK_A).status());
        assertEquals(1, fixture.recordCount());
        assertEquals(1, fixture.recorder().count());
    }

    @Test
    @DisplayName("取消订阅后不再收到事件")
    void unsubscribeStopsDelivery() {
        assertTrue(fixture.eventBus().unsubscribe(fixture.recorder()));

        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(0, fixture.recorder().count());
    }

    @Test
    @DisplayName("事件在状态与记录提交之后才送达，监听器看到的是已生效的结果")
    void eventIsDeliveredAfterCommit() {
        List<BookStatus> observedStatus = new ArrayList<>();
        List<Boolean> observedActiveLoan = new ArrayList<>();
        LibraryEventListener probe = event -> {
            observedStatus.add(event.book().status());
            observedActiveLoan.add(fixture.service().findActiveLoan(event.book().id()).isPresent());
        };
        fixture.eventBus().subscribe(probe);

        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(List.of(BookStatus.BORROWED), observedStatus);
        assertEquals(List.of(true), observedActiveLoan);
    }

    @Test
    @DisplayName("事件持有图书快照：后续归还不会改变已发出事件里的状态")
    void eventCarriesBookSnapshotNotLiveReference() {
        fixture.service().borrow(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);
        LibraryEvent borrowed = fixture.recorder().last();
        assertEquals(BookStatus.BORROWED, borrowed.book().status());

        fixture.service().returnBook(LibraryFixture.STUDENT_ID, LibraryFixture.BOOK_A);

        assertEquals(BookStatus.BORROWED, borrowed.book().status(),
                "借阅事件里的状态应停在借出当时，不随归还变成可借");
        assertEquals(BookStatus.AVAILABLE,
                fixture.service().findBook(LibraryFixture.BOOK_A).orElseThrow().status());
    }
}
