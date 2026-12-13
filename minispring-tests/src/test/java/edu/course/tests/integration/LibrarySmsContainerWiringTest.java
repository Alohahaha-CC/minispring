package edu.course.tests.integration;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStatus;
import edu.course.library.domain.LibraryException;
import edu.course.library.domain.Reader;
import edu.course.library.domain.ReaderType;
import edu.course.library.event.EventPublisher;
import edu.course.library.event.LibraryEventBus;
import edu.course.library.listener.AuditListener;
import edu.course.library.listener.NoticeListener;
import edu.course.library.notification.LegacySmsClient;
import edu.course.library.notification.SmsNoticeAdapter;
import edu.course.library.service.LibraryService;
import edu.course.library.service.LibraryOperations;
import edu.course.library.store.BookRepository;
import edu.course.library.store.InMemoryBookRepository;
import edu.course.library.store.InMemoryLoanRecordRepository;
import edu.course.library.store.InMemoryReaderRepository;
import edu.course.library.store.LoanRecordRepository;
import edu.course.library.store.ReaderRepository;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.tests.fixtures.FixedDateProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T18（D 侧）/ L06、L07：不改 minispring-core，用容器装配图书借阅并换成短信渠道。
 *
 * <p>证明"换通知渠道不需要修改借阅主流程、事件与监听器"：容器只多注册一个
 * {@link SmsNoticeAdapter}，订阅的仍是原来那个 {@code NoticeListener} 类，
 * 借阅流程一行没动，短信网关被调用一次。</p>
 *
 * <p>同时断言短信渠道下借阅成功和失败时，代理与日志/计时增强仍生效。</p>
 */
@DisplayName("T18-D / L06—L07：容器装配图书借阅并切换到短信渠道")
class LibrarySmsContainerWiringTest {
    private final List<String> logs = new ArrayList<>();

    private static final String TEACHER_ID = "T001";
    private static final String BOOK_B = "B002";

    @Test
    @DisplayName("L06 经容器取接口调用被监控方法：借阅成功后网关被调用一次，五条日志完整")
    void smsChannelWorksThroughContainer() {
        try (MiniApplicationContext context = startContext()) {
            LibraryOperations service = context.getBean(LibraryOperations.class);
            seed(context);

            EventPublisher publisher = context.getBean(EventPublisher.class);
            SmsNoticeAdapter sms = context.getBean(SmsNoticeAdapter.class);
            AuditListener audit = new AuditListener();
            publisher.subscribe(new NoticeListener(sms));
            publisher.subscribe(audit);

            assertEquals(2, publisher.listenerCount());

            service.borrow(TEACHER_ID, BOOK_B);

            assertTrue(Proxy.isProxyClass(service.getClass()));
            assertEquals(5, logs.size());
            assertEquals("[LOG] start borrow", logs.get(0));
            assertEquals("[TIME] start borrow", logs.get(1));
            assertTrue(logs.get(2).startsWith("[TIME] borrow elapsedNs="));
            assertEquals("[LOG] success borrow", logs.get(3));
            assertEquals("[LOG] end borrow", logs.get(4));

            LegacySmsClient client = context.getBean(LegacySmsClient.class);
            assertEquals(1, client.pushCount(), "第三方短信网关应只被调用一次");
            assertEquals(TEACHER_ID, client.pushes().get(0).phone());
            assertEquals("借阅成功:B002:操作系统:应还" + FixedDateProvider.TODAY.plusDays(30),
                    client.pushes().get(0).text(),
                    "教师借期 30 天，正文应含教师应还日期");
            assertEquals(1, audit.count(), "审计监听器同样应收到一次事件");
        }
    }

    @Test
    @DisplayName("L06 失败路径：借阅失败时不调用网关，也不写审计")
    void failedBorrowDoesNotTouchSmsChannel() {
        try (MiniApplicationContext context = startContext()) {
            LibraryOperations service = context.getBean(LibraryOperations.class);
            seed(context);

            EventPublisher publisher = context.getBean(EventPublisher.class);
            SmsNoticeAdapter sms = context.getBean(SmsNoticeAdapter.class);
            AuditListener audit = new AuditListener();
            publisher.subscribe(new NoticeListener(sms));
            publisher.subscribe(audit);

            service.borrow(TEACHER_ID, BOOK_B);
            int pushesAfterBorrow = context.getBean(LegacySmsClient.class).pushCount();

            assertThrows(LibraryException.class,
                    () -> service.borrow(TEACHER_ID, BOOK_B),
                    "已借出的图书再次借阅应被拒绝");

            assertEquals(pushesAfterBorrow, context.getBean(LegacySmsClient.class).pushCount());
            assertEquals(10, logs.size());
            assertEquals("[TIME] start borrow", logs.get(6));
            assertTrue(logs.get(7).startsWith("[TIME] borrow elapsedNs="));
            assertTrue(logs.get(8).startsWith("[LOG] failed borrow:"));
            assertEquals("[LOG] end borrow", logs.get(9));
            assertEquals(1, audit.count());
            assertEquals(BookStatus.BORROWED, service.findBook(BOOK_B).orElseThrow().status());
        }
    }

    @Test
    @DisplayName("事件总线与短信适配器在容器中都是单例，订阅不会丢")
    void publishersAndAdaptersAreSingletons() {
        try (MiniApplicationContext context = startContext()) {
            assertSame(context.getBean(EventPublisher.class), context.getBean(EventPublisher.class));
            assertSame(context.getBean(SmsNoticeAdapter.class), context.getBean(SmsNoticeAdapter.class));
            assertSame(context.getBean(LegacySmsClient.class), context.getBean(LegacySmsClient.class));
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

    /** 通过容器取出的仓储写入初始数据，顺带验证仓储确实被注入到业务里。 */
    private void seed(MiniApplicationContext context) {
        ReaderRepository readers = context.getBean(ReaderRepository.class);
        readers.save(new Reader(TEACHER_ID, "王老师", ReaderType.TEACHER));

        BookRepository books = context.getBean(BookRepository.class);
        books.save(new Book(BOOK_B, "操作系统", "汤小丹"));

        LoanRecordRepository records = context.getBean(LoanRecordRepository.class);
        assertEquals(0, records.findAll().size());
    }
}
