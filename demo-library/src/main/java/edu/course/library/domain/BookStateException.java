package edu.course.library.domain;

/** 当前图书状态不允许该操作时抛出，消息中固定带出图书编号与实际状态。 */
public class BookStateException extends LibraryException {

    private final String bookId;
    private final BookStatus currentStatus;

    public BookStateException(String bookId, BookStatus currentStatus, String action) {
        super("图书[" + bookId + "]当前状态为" + currentStatus.label() + "，不能" + action);
        this.bookId = bookId;
        this.currentStatus = currentStatus;
    }

    public String bookId() {
        return bookId;
    }

    public BookStatus currentStatus() {
        return currentStatus;
    }
}
