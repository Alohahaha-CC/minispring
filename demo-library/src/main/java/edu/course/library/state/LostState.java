package edu.course.library.state;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.BookStatus;

/**
 * 已遗失：终态，三个操作全部拒绝。
 * 放在这里是为了让"只能从已借出转入"这条规则显式存在，而不是靠外部判断兜住。
 */
public final class LostState implements BookState {

    public static final LostState INSTANCE = new LostState();

    private LostState() {
    }

    @Override
    public BookStatus code() {
        return BookStatus.LOST;
    }

    @Override
    public BookState borrow(Book book) {
        throw new BookStateException(book.id(), code(), "借阅");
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
        throw new BookStateException(book.id(), code(), "送修");
    }

    @Override
    public BookState finishMaintenance(Book book) {
        throw new BookStateException(book.id(), code(), "结束维修");
    }
}
