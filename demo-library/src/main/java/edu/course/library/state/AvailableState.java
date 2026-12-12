package edu.course.library.state;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.BookStatus;

/** 可借：允许借出、送修，不允许归还、挂失或结束维修（本来就没在维修）。 */
public final class AvailableState implements BookState {

    public static final AvailableState INSTANCE = new AvailableState();

    private AvailableState() {
    }

    @Override
    public BookStatus code() {
        return BookStatus.AVAILABLE;
    }

    @Override
    public BookState borrow(Book book) {
        return BorrowedState.INSTANCE;
    }

    @Override
    public BookState returnBack(Book book) {
        throw new BookStateException(book.id(), code(), "归还");
    }

    @Override
    public BookState reportLost(Book book) {
        throw new BookStateException(book.id(), code(), "挂失");
    }

    @Override
    public BookState sendToMaintenance(Book book) {
        return MaintenanceState.INSTANCE;
    }

    @Override
    public BookState finishMaintenance(Book book) {
        throw new BookStateException(book.id(), code(), "结束维修");
    }
}
