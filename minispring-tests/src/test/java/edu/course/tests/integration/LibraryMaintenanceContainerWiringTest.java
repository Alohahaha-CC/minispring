package edu.course.tests.integration;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStateException;
import edu.course.library.domain.BookStatus;
import edu.course.library.domain.LoanRecord;
import edu.course.library.domain.Reader;
import edu.course.library.domain.ReaderType;
import edu.course.library.event.EventPublisher;
import edu.course.library.event.LibraryEventBus;
import edu.course.library.event.LibraryEventType;
import edu.course.library.listener.AuditListener;
import edu.course.library.listener.NoticeListener;
import edu.course.library.notification.LegacySmsClient;
import edu.course.library.notification.SmsNoticeAdapter;
import edu.course.library.service.LibraryOperations;
import edu.course.library.service.LibraryService;
import edu.course.library.store.BookRepository;
import edu.course.library.store.InMemoryBookRepository;
import edu.course.library.store.InMemoryLoanRecordRepository;
import edu.course.library.store.InMemoryReaderRepository;
import edu.course.library.store.LoanRecordRepository;
import edu.course.library.store.ReaderRepository;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.tests.fixtures.FixedDateProvider;
import edu.course.tests.fixtures.RecordingEventListener;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T18（D 侧）/ L04：维修中图书的容器级集成验证。
 *
 * <p>C 的 {@code LibraryBorrowReturnTest} 已在业务层用手动装配证明"借维修中的书被拒绝且无副作用"，
 * 本类不改 {@code minispring-core}，改用 A 的容器装配整条链路（构造器注入、单例、代理、统计），
 * 短信渠道与审计监听器都真实订阅在容器的事件总线上，验证被拒绝的借阅在完整流程里
 * 不新增记录、不发事件、不写审计、不调短信网关，并确认增强（日志/计时）在失败路径上照常工作。</p>
 *
 * <p>第二条用例沿状态迁移的正向路径：维修结束后图书回到可借，容器里同一套装配可以正常借出。</p>
 */
@DisplayName("T18-D / L04：容器装配下维修中图书的完整流程")
class LibraryMaintenanceContainerWiringTest {

    private final List<String> logs = new ArrayList<>();

    private static final String STUDENT_ID = "S001";
    private static final String MAINTENANCE_BOOK = "B003";
    private static final String AVAILABLE_BOOK = "B004";

    @Test
    @DisplayName("借维修中图书：状态、记录、事件、通知与审计全不新增，增强仍生效")
    void borrowMaintenanceBookHasNoSideEffects() {
        try (MiniApplicationContext context = startContext()) {
            LibraryOperations service = context.getBean(LibraryOperations.class);
            seed(context);
            context.getBean(BookRepository.class)
                    .findById(MAINTENANCE_BOOK).orElseThrow()
                    .sendToMaintenance();

            EventPublisher publisher = context.getBean(EventPublisher.class);
            SmsNoticeAdapter sms = context.getBean(SmsNoticeAdapter.class);
            AuditListener audit = new AuditListener();
            RecordingEventListener recorder = new RecordingEventListener();
            publisher.subscribe(recorder);
            publisher.subscribe(new NoticeListener(sms));
            publisher.subscribe(audit);
            assertEquals(3, publisher.listenerCount());

            LoanRecordRepository records = context.getBean(LoanRecordRepository.class);
            int availableBefore = service.availableBooks().size();

            BookStateException error = assertThrows(BookStateException.class,
                    () -> service.borrow(STUDENT_ID, MAINTENANCE_BOOK),
                    "维修中的图书不能借阅");
            assertEquals(BookStatus.MAINTENANCE, error.currentStatus(), "异常应带出图书的实际状态");
            assertTrue(error.getMessage().contains("不能借阅"), error.getMessage());

            assertTrue(Proxy.isProxyClass(service.getClass()), "业务对象应仍是被增强的代理");
            assertEquals(5, logs.size(), "失败调用同样走完整拦截器链");
            assertEquals("[LOG] start borrow", logs.get(0));
            assertEquals("[TIME] start borrow", logs.get(1));
            assertTrue(logs.get(2).startsWith("[TIME] borrow elapsedNs="));
            assertTrue(logs.get(3).startsWith("[LOG] failed borrow:"),
                    "被拒绝的借阅应记为失败调用，而不是成功");
            assertEquals("[LOG] end borrow", logs.get(4));

            assertEquals(BookStatus.MAINTENANCE,
                    service.findBook(MAINTENANCE_BOOK).orElseThrow().status(),
                    "被拒绝的借阅不能改变图书状态");
            assertEquals(0, records.findAll().size(), "不能新增借阅记录");
            assertTrue(service.findActiveLoan(MAINTENANCE_BOOK).isEmpty(), "不能留下借出中的记录");
            assertEquals(0, recorder.count(), "不能发布借阅事件");
            assertEquals(0, context.getBean(LegacySmsClient.class).pushCount(), "不应调用短信网关");
            assertEquals(0, audit.count(), "不应追加审计行");
            assertEquals(availableBefore, service.availableBooks().size(), "可借数量应保持不变");
        }
    }

    @Test
    @DisplayName("结束维修后可正常借阅：状态迁移、记录 +1、事件/通知/审计各一次")
    void finishedMaintenanceBookBorrowsAgain() {
        try (MiniApplicationContext context = startContext()) {
            LibraryOperations service = context.getBean(LibraryOperations.class);
            seed(context);
            BookRepository books = context.getBean(BookRepository.class);
            Book book = books.findById(MAINTENANCE_BOOK).orElseThrow();
            book.sendToMaintenance();

            EventPublisher publisher = context.getBean(EventPublisher.class);
            SmsNoticeAdapter sms = context.getBean(SmsNoticeAdapter.class);
            AuditListener audit = new AuditListener();
            RecordingEventListener recorder = new RecordingEventListener();
            publisher.subscribe(recorder);
            publisher.subscribe(new NoticeListener(sms));
            publisher.subscribe(audit);

            assertThrows(BookStateException.class,
                    () -> service.borrow(STUDENT_ID, MAINTENANCE_BOOK),
                    "修好之前借用应被拒绝");

            books.findById(MAINTENANCE_BOOK).orElseThrow().finishMaintenance();
            assertEquals(BookStatus.AVAILABLE,
                    books.findById(MAINTENANCE_BOOK).orElseThrow().status(),
                    "结束维修应回到可借");

            LoanRecord record = service.borrow(STUDENT_ID, MAINTENANCE_BOOK);

            assertEquals(BookStatus.BORROWED,
                    service.findBook(MAINTENANCE_BOOK).orElseThrow().status());
            assertEquals(FixedDateProvider.TODAY.plusDays(14), record.dueDate(), "学生借期仍为 14 天");
            assertEquals(1, context.getBean(LoanRecordRepository.class).findAll().size());
            assertEquals(1, recorder.countOf(LibraryEventType.BORROWED));
            assertEquals(1, audit.count());
            assertEquals(1, context.getBean(LegacySmsClient.class).pushCount());
            assertEquals("借阅成功:B003:编译原理:应还"
                            + FixedDateProvider.TODAY.plusDays(14),
                    context.getBean(LegacySmsClient.class).pushes().get(0).text(),
                    "通知内容应含新借出的图书与应还日期");
            assertEquals(1, service.availableBooks().size(), "维修结束后借出的这本不再可借");
            assertEquals(AVAILABLE_BOOK, service.availableBooks().get(0).id(),
                    "另一本可借图书不受影响");

            assertEquals(10, logs.size(), "一次失败 + 一次成功，各 5 条日志");
            assertEquals("[LOG] success borrow", logs.get(8));
        }
    }

    /** 启动容器：仓储、事件总线、日期来源、短信组件与业务外观，全部单例。 */
    private MiniApplicationContext startContext() {
        MiniApplicationContext context = new MiniApplicationContext(logs::add);
        context.register("readerRepository", InMemoryReaderRepository.class, ScopeType.SINGLETON);
        context.register("bookRepository", InMemoryBookRepository.class, ScopeType.SINGLETON);
        context.register("recordRepository", InMemoryLoanRecordRepository.class, ScopeType.SINGLETON);
        context.register("eventBus", LibraryEventBus.class, ScopeType.SINGLETON);
        context.register("dateProvider", FixedDateProvider.class, ScopeType.SINGLETON);
        context.register("smsClient", LegacySmsClient.class, ScopeType.SINGLETON);
        context.register("smsNotice", SmsNoticeAdapter.class, ScopeType.SINGLETON);
        context.register("libraryService", LibraryService.class, ScopeType.SINGLETON);
        context.start();
        return context;
    }

    /** 通过容器取出的仓储写入初始数据：一本在修，一本可借。 */
    private void seed(MiniApplicationContext context) {
        ReaderRepository readers = context.getBean(ReaderRepository.class);
        readers.save(new Reader(STUDENT_ID, "张三", ReaderType.STUDENT));

        BookRepository books = context.getBean(BookRepository.class);
        books.save(new Book(MAINTENANCE_BOOK, "编译原理", "陈火旺"));
        books.save(new Book(AVAILABLE_BOOK, "计算机网络", "谢希仁"));

        LoanRecordRepository records = context.getBean(LoanRecordRepository.class);
        assertEquals(0, records.findAll().size());
    }
}
