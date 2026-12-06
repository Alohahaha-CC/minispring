package edu.course.library.domain;

/** 图书未登记。 */
public class BookNotFoundException extends LibraryException {

    private final String bookId;

    public BookNotFoundException(String bookId) {
        super("未找到图书[" + bookId + "]");
        this.bookId = bookId;
    }

    public String bookId() {
        return bookId;
    }
}
