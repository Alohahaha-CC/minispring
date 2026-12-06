package edu.course.library.event;

import edu.course.library.domain.Book;
import edu.course.library.domain.LoanRecord;
import edu.course.library.domain.Reader;

import java.time.Instant;
import java.util.Objects;

/** 借出期间挂失事件。 */
public record BookLostEvent(LoanRecord loan, Reader reader, Book book, Instant occurredAt)
        implements LibraryEvent {

    public BookLostEvent {
        Objects.requireNonNull(loan, "借阅记录不能为空");
        Objects.requireNonNull(reader, "读者不能为空");
        Objects.requireNonNull(book, "图书不能为空");
        Objects.requireNonNull(occurredAt, "发生时间不能为空");
    }

    @Override
    public LibraryEventType type() {
        return LibraryEventType.LOST;
    }
}
