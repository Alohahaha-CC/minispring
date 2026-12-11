package edu.course.library.state;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.BookStatus;

/** 已借出：允许归还或挂失，不允许再次借出。 */
public final class BorrowedState implements BookState {

    public static final BorrowedState INSTANCE = new BorrowedState();

    private BorrowedState() {
    }

    @Override
    public BookStatus code() {
        return BookStatus.BORROWED;
    }

    @Override
    public BookState borrow(Book book) {
        throw new BookStateException(book.id(), code(), "借阅");
    }

    @Override
    public BookState returnBack(Book book) {
        return AvailableState.INSTANCE;
    }

    @Override
    public BookState reportLost(Book book) {
        return LostState.INSTANCE;
    }
}
