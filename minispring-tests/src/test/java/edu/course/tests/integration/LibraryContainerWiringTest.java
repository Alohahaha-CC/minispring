package edu.course.tests.integration;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStatus;
import edu.course.library.domain.DateProvider;
import edu.course.library.domain.LibraryException;
import edu.course.library.domain.LoanRecord;
import edu.course.library.domain.Reader;
import edu.course.library.domain.ReaderType;
import edu.course.library.domain.SystemDateProvider;
import edu.course.library.event.EventPublisher;
import edu.course.library.event.LibraryEvent;
import edu.course.library.event.LibraryEventBus;
import edu.course.library.event.LibraryEventType;
import edu.course.library.service.LibraryService;
import edu.course.library.service.LibraryOperations;
import edu.course.library.store.BookRepository;
import edu.course.library.store.InMemoryBookRepository;
import edu.course.library.store.InMemoryLoanRecordRepository;
import edu.course.library.store.InMemoryReaderRepository;
import edu.course.library.store.LoanRecordRepository;
import edu.course.library.store.ReaderRepository;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.beans.BeanCreationException;
import edu.course.minispring.context.MiniApplicationContext;
import edu.course.tests.fixtures.RecordingEventListener;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T18 的 C 侧：证明图书业务能由 A 的容器创建并注入，而不是只靠测试里手写 new。
 *
 * <p>覆盖三条实际装配约束，任何一条不满足都会在启动或首次取 Bean 时暴露：</p>
 * <ol>
 *   <li>每个 Bean 恰好一个 public 构造器：{@link LibraryService} 只有 5 参数这一个；</li>
 *   <li>构造器参数按类型注入：三个仓储、{@link EventPublisher}、{@link DateProvider} 各注册一个实现；</li>
 *   <li>同类型注册两个实现时容器报歧义，而不是随机挑一个——这是 D 装配时最容易踩的坑。</li>
 * </ol>
 *
 * <p>注意：容器按"具体类 + 无参构造器"实例化，因此 {@link DateProvider} 这类函数式接口
 * 不能注册 lambda，必须提供一个无参构造的实现类，测试里用 {@link FixedDateProvider}。</p>
 */
@DisplayName("T18-C：图书业务在容器中的装配与执行")
class LibraryContainerWiringTest {

    private static final String STUDENT_ID = "S001";
    private static final String SECOND_STUDENT_ID = "S002";
    private static final String BOOK_A = "B001";

    /** 固定业务日期，让借期断言与运行日期无关。 */
    private static final LocalDate TODAY = LocalDate.of(2026, 3, 2);

    /** 学生借期为 14 天。 */
    private static final int STUDENT_LOAN_DAYS = 14;

    /** 无参构造的具体实现，供容器反射创建。 */
    public static final class FixedDateProvider implements DateProvider {

        @Override
        public LocalDate today() {
            return TODAY;
        }
    }

    @Test
    @DisplayName("容器按构造器注入装配出可用的 LibraryService，且为单例")
    void containerAssemblesLibraryService() {
        try (MiniApplicationContext context = startContext()) {
            LibraryOperations service = context.getBean(LibraryOperations.class);

            assertSame(service, context.getBean(LibraryOperations.class),
                    "同一类型重复取应当拿到同一个单例");
            assertSame(context.getBean(BookRepository.class), context.getBean(BookRepository.class),
                    "仓储同样应为单例，避免借出后另一实例查不到状态");

            seedLibrary(context, service);

            LoanRecord loan = service.borrow(STUDENT_ID, BOOK_A);

            assertEquals(BOOK_A, loan.bookId());
            assertEquals(TODAY, loan.borrowDate(), "借出日期应来自注入的 DateProvider");
            assertEquals(TODAY.plusDays(STUDENT_LOAN_DAYS), loan.dueDate(),
                    "学生借期应为 " + STUDENT_LOAN_DAYS + " 天");
            assertEquals(BookStatus.BORROWED, service.findBook(BOOK_A).orElseThrow().status());
            assertTrue(service.findActiveLoan(BOOK_A).isPresent(), "应能查到借出中的记录");
            assertEquals(1, context.getBean(LoanRecordRepository.class).findAll().size());
        }
    }

    @Test
    @DisplayName("监听器经容器取出的事件总线订阅后，能收到借阅与归还事件")
    void listenerSubscribedThroughContainerReceivesEvents() {
        try (MiniApplicationContext context = startContext()) {
            LibraryOperations service = context.getBean(LibraryOperations.class);
            seedLibrary(context, service);

            EventPublisher publisher = context.getBean(EventPublisher.class);
            RecordingEventListener recorder = new RecordingEventListener();
            publisher.subscribe(recorder);

            assertEquals(1, publisher.listenerCount());

            service.borrow(STUDENT_ID, BOOK_A);
            service.returnBook(STUDENT_ID, BOOK_A);

            assertEquals(2, recorder.count());
            LibraryEvent borrowed = recorder.events().get(0);
            LibraryEvent returned = recorder.events().get(1);

            assertEquals(LibraryEventType.BORROWED, borrowed.type());
            assertEquals(STUDENT_ID, borrowed.reader().id(), "事件应携带读者快照");
            assertEquals(BOOK_A, borrowed.book().id(), "事件应携带图书快照");

            assertEquals(LibraryEventType.RETURNED, returned.type());
            assertEquals(BookStatus.AVAILABLE, returned.book().status(),
                    "归还事件里的图书快照应已是可借状态");
            assertEquals(LocalDate.of(2026, 3, 2), returned.loan().returnDate());
        }
    }

    @Test
    @DisplayName("容器装配下业务失败仍然不改状态、不写记录、不发事件")
    void failedOperationLeavesStateUnchanged() {
        try (MiniApplicationContext context = startContext()) {
            LibraryOperations service = context.getBean(LibraryOperations.class);
            seedLibrary(context, service);

            RecordingEventListener recorder = new RecordingEventListener();
            context.getBean(EventPublisher.class).subscribe(recorder);

            service.borrow(STUDENT_ID, BOOK_A);
            int recordsAfterBorrow = context.getBean(LoanRecordRepository.class).findAll().size();
            int eventsAfterBorrow = recorder.count();

            assertThrows(LibraryException.class,
                    () -> service.returnBook(SECOND_STUDENT_ID, BOOK_A),
                    "非借阅人归还应被拒绝");

            assertEquals(BookStatus.BORROWED, service.findBook(BOOK_A).orElseThrow().status(),
                    "被拒绝的归还不能改变图书状态");
            assertEquals(recordsAfterBorrow,
                    context.getBean(LoanRecordRepository.class).findAll().size(),
                    "被拒绝的归还不能新增记录");
            assertEquals(eventsAfterBorrow, recorder.count(),
                    "被拒绝的归还不能发布事件");
        }
    }

    @Test
    @DisplayName("同类型注册两个实现时容器报歧义，不会静默挑一个")
    void duplicateImplementationIsRejected() {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("readerRepository", InMemoryReaderRepository.class, ScopeType.SINGLETON);
            context.register("bookRepository", InMemoryBookRepository.class, ScopeType.SINGLETON);
            context.register("recordRepository", InMemoryLoanRecordRepository.class, ScopeType.SINGLETON);
            context.register("eventBus", LibraryEventBus.class, ScopeType.SINGLETON);
            context.register("fixedDates", FixedDateProvider.class, ScopeType.SINGLETON);
            context.register("systemDates", SystemDateProvider.class, ScopeType.SINGLETON);
            context.register("libraryService", LibraryService.class, ScopeType.SINGLETON);
            context.start();

            BeanCreationException failure = assertThrows(BeanCreationException.class,
                    () -> context.getBean(LibraryOperations.class));

            assertTrue(failure.getMessage().contains("Ambiguous"),
                    "应明确报歧义并列出候选 Bean，实际消息：" + failure.getMessage());
            assertTrue(failure.getMessage().contains("fixedDates")
                            && failure.getMessage().contains("systemDates"),
                    "错误信息应列出全部候选，方便定位装配问题");
        }
    }

    /** 启动容器：五个依赖 Bean 加业务外观，全部单例。 */
    private MiniApplicationContext startContext() {
        MiniApplicationContext context = new MiniApplicationContext();
        context.register("readerRepository", InMemoryReaderRepository.class, ScopeType.SINGLETON);
        context.register("bookRepository", InMemoryBookRepository.class, ScopeType.SINGLETON);
        context.register("recordRepository", InMemoryLoanRecordRepository.class, ScopeType.SINGLETON);
        context.register("eventBus", LibraryEventBus.class, ScopeType.SINGLETON);
        context.register("dateProvider", FixedDateProvider.class, ScopeType.SINGLETON);
        context.register("libraryService", LibraryService.class, ScopeType.SINGLETON);
        context.start();
        return context;
    }

    /** 通过容器取出的仓储写入初始数据，顺带验证仓储真的被注入到了业务里。 */
    private void seedLibrary(MiniApplicationContext context, LibraryOperations service) {
        ReaderRepository readers = context.getBean(ReaderRepository.class);
        readers.save(new Reader(STUDENT_ID, "张三", ReaderType.STUDENT));
        readers.save(new Reader(SECOND_STUDENT_ID, "李四", ReaderType.STUDENT));

        BookRepository books = context.getBean(BookRepository.class);
        books.save(new Book(BOOK_A, "数据结构", "严蔚敏"));

        assertTrue(service.findBook(BOOK_A).isPresent(), "业务应与容器中的仓储是同一实例");
        assertFalse(books.findAvailable().isEmpty());
    }
}
