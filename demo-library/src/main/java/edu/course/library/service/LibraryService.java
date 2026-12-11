package edu.course.library.service;

import edu.course.minispring.annotation.Monitored;

import edu.course.library.domain.Book;
import edu.course.library.domain.DateProvider;
import edu.course.library.domain.LoanRecord;
import edu.course.library.event.EventPublisher;
import edu.course.library.policy.PolicyRouter;
import edu.course.library.store.BookRepository;
import edu.course.library.store.LoanRecordRepository;
import edu.course.library.store.ReaderRepository;
import edu.course.library.workflow.BorrowWorkflow;
import edu.course.library.workflow.LostReportWorkflow;
import edu.course.library.workflow.ReturnWorkflow;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 图书业务外观：对外只暴露借阅、归还、挂失与查询，内部按模板方法组织三条流程。
 *
 * <p>容器装配说明（交给 D）：本类只有这一个 public 构造器，参数全是可直接注册的 Bean
 * ——三个仓储、{@link EventPublisher}、{@link DateProvider}。
 * 策略路由与三条流程在此内部装配，避免容器为一个集合参数做特殊处理。</p>
 */
public final class LibraryService implements LibraryOperations {

    private final ReaderRepository readers;
    private final BookRepository books;
    private final LoanRecordRepository records;
    private final PolicyRouter policies;
    private final BorrowWorkflow borrowWorkflow;
    private final ReturnWorkflow returnWorkflow;
    private final LostReportWorkflow lostReportWorkflow;

    public LibraryService(ReaderRepository readers,
                          BookRepository books,
                          LoanRecordRepository records,
                          EventPublisher events,
                          DateProvider dates) {
        this.readers = Objects.requireNonNull(readers, "读者仓储不能为空");
        this.books = Objects.requireNonNull(books, "图书仓储不能为空");
        this.records = Objects.requireNonNull(records, "记录仓储不能为空");
        Objects.requireNonNull(events, "事件发布器不能为空");
        Objects.requireNonNull(dates, "日期来源不能为空");

        this.policies = PolicyRouter.defaults();
        this.borrowWorkflow = new BorrowWorkflow(readers, books, records, events, dates, policies);
        this.returnWorkflow = new ReturnWorkflow(readers, books, records, events, dates);
        this.lostReportWorkflow = new LostReportWorkflow(readers, books, records, events, dates);
    }

    /** 借阅：成功后图书为已借出、生成借出中记录、发布借阅事件。 */
    @Monitored
    public LoanRecord borrow(String readerId, String bookId) {
        return borrowWorkflow.execute(readerId, bookId);
    }

    /** 归还：只允许借阅人本人归还。 */
    @Monitored
    public LoanRecord returnBook(String readerId, String bookId) {
        return returnWorkflow.execute(readerId, bookId);
    }

    /** 借出期间挂失。 */
    @Monitored
    public LoanRecord reportLost(String readerId, String bookId) {
        return lostReportWorkflow.execute(readerId, bookId);
    }

    public Optional<Book> findBook(String bookId) {
        return books.findById(bookId);
    }

    public Optional<LoanRecord> findActiveLoan(String bookId) {
        return records.findActiveByBook(bookId);
    }

    public List<LoanRecord> loansOf(String readerId) {
        return records.findByReader(readerId);
    }

    public List<Book> availableBooks() {
        return books.findAvailable();
    }

    /** 当前生效的策略路由，供测试与报告核对借期规则。 */
    public PolicyRouter policies() {
        return policies;
    }
}
