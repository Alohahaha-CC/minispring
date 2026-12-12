package edu.course.library.workflow;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.DateProvider;
import edu.course.library.domain.LibraryException;
import edu.course.library.domain.LoanNotFoundException;
import edu.course.library.domain.LoanRecord;
import edu.course.library.domain.Reader;
import edu.course.library.event.BookLostEvent;
import edu.course.library.event.EventPublisher;
import edu.course.library.store.BookRepository;
import edu.course.library.store.LoanRecordRepository;
import edu.course.library.store.ReaderRepository;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 挂失流程：状态模式的第三个状态入口。
 * 只有借出中的图书能挂失（书在读者手上才会丢），挂失后图书与记录同时进入遗失终态。
 */
public final class LostReportWorkflow extends AbstractCirculationWorkflow<LoanRecord> {

    public LostReportWorkflow(ReaderRepository readers,
                              BookRepository books,
                              LoanRecordRepository records,
                              EventPublisher events,
                              DateProvider dates) {
        super(readers, books, records, events, dates);
    }

    @Override
    protected void validateRules(Reader reader, Book book, LocalDate today) {
        if (!book.isBorrowed()) {
            throw new BookStateException(book.id(), book.status(), "挂失");
        }
    }

    @Override
    protected LoanRecord applyChange(Reader reader, Book book, LocalDate today) {
        LoanRecord active = records.findActiveByBook(book.id())
                .orElseThrow(() -> new LoanNotFoundException("图书[" + book.id() + "]没有借出中的记录"));
        if (!active.readerId().equals(reader.id())) {
            throw new LibraryException("图书[" + book.id() + "]由读者[" + active.readerId()
                    + "]借出，读者[" + reader.id() + "]不能挂失");
        }
        book.reportLost();
        LoanRecord lost = active.lost();
        records.save(lost);
        return lost;
    }

    @Override
    protected void publishEvent(Reader reader, Book book, LoanRecord result) {
        events.publish(new BookLostEvent(result, reader, book.snapshot(), Instant.now()));
    }
}
