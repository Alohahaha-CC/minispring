package edu.course.library.state;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.BookStatus;

/**
 * 维修中（任务书 B02 / L04）：不允许借阅、不允许归还、不允许挂失，
 * 只能通过 {@link Book#finishMaintenance()} 回到可借。
 *
 * <p>这个状态存在的意义是把"维修中的书不能借"写成图书自己的规则，
 * 而不是散落在借阅流程或调用方判断里；借阅流程因此不需要认识维修这个词。</p>
 */
public final class MaintenanceState implements BookState {

    public static final MaintenanceState INSTANCE = new MaintenanceState();

    private MaintenanceState() {
    }

    @Override
    public BookStatus code() {
        return BookStatus.MAINTENANCE;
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
        return AvailableState.INSTANCE;
    }
}
