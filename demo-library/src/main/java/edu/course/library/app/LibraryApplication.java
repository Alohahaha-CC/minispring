package edu.course.library.app;

import edu.course.library.domain.Book;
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

/**
 * 图书借阅的可运行演示（L01、L07）：学生借书 → 重复借被拒 → 归还 → 教师借另一本。
 *
 * <p>它只做装配与数据初始化：协作组件全部由容器创建并注入，
 * 通知走短信适配器，借阅主流程与监听器都不认识短信厂商。
 * {@code Book}、{@code Reader} 属于领域数据对象，按要求由业务代码直接 new。</p>
 *
 * <p>日期来源需要一个可用构造器的具体类，因此这里内联一个固定日期实现，
 * 让应还日期可预测（学生 14 天、教师 30 天）。</p>
 */
public final class LibraryApplication {

    /** 演示用固定日期。 */
    private static final java.time.LocalDate TODAY = java.time.LocalDate.of(2026, 12, 9);

    /** 供容器反射创建：唯一 public 构造器、无参。 */
    public static final class FixedDate implements edu.course.library.domain.DateProvider {
        @Override
        public java.time.LocalDate today() {
            return TODAY;
        }
    }

    private LibraryApplication() {
    }

    public static void main(String[] args) {
        try (MiniApplicationContext context = new MiniApplicationContext()) {
            context.register("readerRepository", InMemoryReaderRepository.class, ScopeType.SINGLETON);
            context.register("bookRepository", InMemoryBookRepository.class, ScopeType.SINGLETON);
            context.register("recordRepository", InMemoryLoanRecordRepository.class, ScopeType.SINGLETON);
            context.register("eventBus", LibraryEventBus.class, ScopeType.SINGLETON);
            context.register("dateProvider", FixedDate.class, ScopeType.SINGLETON);
            context.register("smsClient", LegacySmsClient.class, ScopeType.SINGLETON);
            context.register("smsNotice", SmsNoticeAdapter.class, ScopeType.SINGLETON);
            context.register("libraryService", LibraryService.class, ScopeType.SINGLETON);

            context.start();

            // 领域数据对象直接创建，再交给容器里的仓储保存
            ReaderRepository readers = context.getBean(ReaderRepository.class);
            readers.save(new Reader("S001", "张三", ReaderType.STUDENT));
            readers.save(new Reader("T001", "王老师", ReaderType.TEACHER));
            BookRepository books = context.getBean(BookRepository.class);
            books.save(new Book("B001", "数据结构", "严蔚敏"));
            books.save(new Book("B002", "操作系统", "汤小丹"));

            // 订阅放在装配阶段：通知走短信适配器，审计只记录
            EventPublisher publisher = context.getBean(EventPublisher.class);
            SmsNoticeAdapter sms = context.getBean(SmsNoticeAdapter.class);
            AuditListener audit = new AuditListener();
            publisher.subscribe(new NoticeListener(sms));
            publisher.subscribe(audit);

            LibraryOperations service = context.getBean(LibraryOperations.class);
            LegacySmsClient smsClient = context.getBean(LegacySmsClient.class);

            System.out.println("== L01 学生借阅 ==");
            var studentLoan = service.borrow("S001", "B001");
            System.out.println("借出日期：" + studentLoan.borrowDate()
                    + "，应还：" + studentLoan.dueDate()
                    + "，状态：" + service.findBook("B001").orElseThrow().status());

            System.out.println("== L03 再借已借出的书 ==");
            try {
                service.borrow("T001", "B001");
                System.out.println("异常：重复借阅竟然成功了");
            } catch (RuntimeException ex) {
                System.out.println("被拒绝：" + ex.getClass().getSimpleName() + " - " + ex.getMessage());
            }

            System.out.println("== L05 归还 ==");
            var returned = service.returnBook("S001", "B001");
            System.out.println("归还日期：" + returned.returnDate()
                    + "，状态：" + service.findBook("B001").orElseThrow().status());

            System.out.println("== L07 教师借另一本，走短信渠道 ==");
            var teacherLoan = service.borrow("T001", "B002");
            System.out.println("应还：" + teacherLoan.dueDate());
            System.out.println("短信网关调用次数：" + smsClient.pushCount());
            System.out.println("短信内容：" + smsClient.pushes().get(smsClient.pushCount() - 1).text());
            System.out.println("审计行数：" + audit.count());
        }
    }
}
