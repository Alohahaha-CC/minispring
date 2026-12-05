package edu.course.library.workflow;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookNotFoundException;
import edu.course.library.domain.DateProvider;
import edu.course.library.domain.Reader;
import edu.course.library.domain.ReaderNotFoundException;
import edu.course.library.event.EventPublisher;
import edu.course.library.store.BookRepository;
import edu.course.library.store.LoanRecordRepository;
import edu.course.library.store.ReaderRepository;

import java.time.LocalDate;
import java.util.Objects;

/**
 * 模板方法：把流通业务的固定骨架写死在 {@link #execute(String, String)} 里，
 * 子类只覆盖三个步骤，从而保证所有业务都是"先校验、再改状态记账、最后发事件"的同一顺序。
 *
 * <p>骨架保证的约束：</p>
 * <ol>
 *   <li>校验失败时尚未改状态、尚未写记录、尚未发事件；</li>
 *   <li>状态变更与记录写入在事件发布之前完成，监听器看到的是已提交的结果；</li>
 *   <li>加载读者/图书、取业务日期在所有变体中共用，子类不会漏做。</li>
 * </ol>
 *
 * @param <R> 业务结果类型，借阅/归还/挂失均为 {@code LoanRecord}
 */
public abstract class AbstractCirculationWorkflow<R> {

    protected final ReaderRepository readers;
    protected final BookRepository books;
    protected final LoanRecordRepository records;
    protected final EventPublisher events;
    protected final DateProvider dates;

    protected AbstractCirculationWorkflow(ReaderRepository readers,
                                          BookRepository books,
                                          LoanRecordRepository records,
                                          EventPublisher events,
                                          DateProvider dates) {
        this.readers = Objects.requireNonNull(readers, "读者仓储不能为空");
        this.books = Objects.requireNonNull(books, "图书仓储不能为空");
        this.records = Objects.requireNonNull(records, "记录仓储不能为空");
        this.events = Objects.requireNonNull(events, "事件发布器不能为空");
        this.dates = Objects.requireNonNull(dates, "日期来源不能为空");
    }

    /** 模板方法：不允许子类改写顺序。 */
    public final R execute(String readerId, String bookId) {
        Reader reader = loadReader(readerId);
        Book book = loadBook(bookId);
        LocalDate today = Objects.requireNonNull(dates.today(), "业务日期不能为空");

        validateRules(reader, book, today);
        R result = applyChange(reader, book, today);
        publishEvent(reader, book, result);
        return result;
    }

    /** 规则校验：只读检查，不允许修改状态或写记录。 */
    protected abstract void validateRules(Reader reader, Book book, LocalDate today);

    /** 状态迁移 + 记录落库，返回业务结果。 */
    protected abstract R applyChange(Reader reader, Book book, LocalDate today);

    /** 成功后的通知，默认空实现允许子类不发事件，但已完成的业务不会因此回滚。 */
    protected void publishEvent(Reader reader, Book book, R result) {
    }

    private Reader loadReader(String readerId) {
        String key = text(readerId, "读者编号");
        return readers.findById(key).orElseThrow(() -> new ReaderNotFoundException(key));
    }

    private Book loadBook(String bookId) {
        String key = text(bookId, "图书编号");
        return books.findById(key).orElseThrow(() -> new BookNotFoundException(key));
    }

    private static String text(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + "不能为空");
        }
        return value;
    }
}
