package edu.course.library.workflow;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.DateProvider;
import edu.course.library.domain.LoanRecord;
import edu.course.library.domain.Reader;
import edu.course.library.event.BookBorrowedEvent;
import edu.course.library.event.EventPublisher;
import edu.course.library.policy.BorrowPolicy;
import edu.course.library.policy.PolicyRouter;
import edu.course.library.store.BookRepository;
import edu.course.library.store.LoanRecordRepository;
import edu.course.library.store.ReaderRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * 借阅流程：校验"仅可借状态 + 有对应策略"→ 状态转已借出并生成记录 → 发布借阅事件。
 * 借期天数来自 {@link PolicyRouter} 选出的策略（学生 14 天、教师 30 天）。
 */
public final class BorrowWorkflow extends AbstractCirculationWorkflow<LoanRecord> {

    private final PolicyRouter policies;

    public BorrowWorkflow(ReaderRepository readers,
                          BookRepository books,
                          LoanRecordRepository records,
                          EventPublisher events,
                          DateProvider dates,
                          PolicyRouter policies) {
        super(readers, books, records, events, dates);
        this.policies = Objects.requireNonNull(policies, "策略路由不能为空");
    }

    @Override
    protected void validateRules(Reader reader, Book book, LocalDate today) {
        if (!book.isAvailable()) {
            throw new BookStateException(book.id(), book.status(), "借阅");
        }
        // 提前解析策略：缺策略应当在校验阶段失败，而不是改完状态才发现。
        policies.policyFor(reader);
    }

    @Override
    protected LoanRecord applyChange(Reader reader, Book book, LocalDate today) {
        BorrowPolicy policy = policies.policyFor(reader);
        book.borrow();
        LoanRecord record = LoanRecord.borrowed(reader.id(), book.id(), today, policy.loanDays());
        records.save(record);
        return record;
    }

    @Override
    protected void publishEvent(Reader reader, Book book, LoanRecord result) {
        events.publish(new BookBorrowedEvent(result, reader, book.snapshot(), Instant.now()));
    }
}
