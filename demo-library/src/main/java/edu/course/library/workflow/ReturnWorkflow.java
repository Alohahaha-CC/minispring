package edu.course.library.workflow;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.DateProvider;
import edu.course.library.domain.LibraryException;
import edu.course.library.domain.LoanNotFoundException;
import edu.course.library.domain.LoanRecord;
import edu.course.library.domain.Reader;
import edu.course.library.event.BookReturnedEvent;
import edu.course.library.event.EventPublisher;
import edu.course.library.store.BookRepository;
import edu.course.library.store.LoanRecordRepository;
import edu.course.library.store.ReaderRepository;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 归还流程：校验"仅已借出状态"→ 校验借阅人本人 → 状态转可借、记录置已归还 → 发布归还事件。
 * 任何一步校验失败都在改状态之前抛出，因此失败不会留下半成品。
 */
public final class ReturnWorkflow extends AbstractCirculationWorkflow<LoanRecord> {

    public ReturnWorkflow(ReaderRepository readers,
                          BookRepository books,
                          LoanRecordRepository records,
                          EventPublisher events,
                          DateProvider dates) {
        super(readers, books, records, events, dates);
    }

    @Override
    protected void validateRules(Reader reader, Book book, LocalDate today) {
        if (!book.isBorrowed()) {
            throw new BookStateException(book.id(), book.status(), "归还");
        }
    }

    @Override
    protected LoanRecord applyChange(Reader reader, Book book, LocalDate today) {
        LoanRecord active = records.findActiveByBook(book.id())
                .orElseThrow(() -> new LoanNotFoundException("图书[" + book.id() + "]没有借出中的记录"));
        if (!active.readerId().equals(reader.id())) {
            throw new LibraryException("图书[" + book.id() + "]由读者[" + active.readerId()
                    + "]借出，读者[" + reader.id() + "]不能归还");
        }
        book.returnBack();
        LoanRecord closed = active.returned(today);
        records.save(closed);
        return closed;
    }

    @Override
    protected void publishEvent(Reader reader, Book book, LoanRecord result) {
        events.publish(new BookReturnedEvent(result, reader, book.snapshot(), Instant.now()));
    }
}
