package edu.course.tests.fixtures;

import edu.course.library.domain.Book;
import edu.course.library.domain.Reader;
import edu.course.library.domain.ReaderType;
import edu.course.library.event.LibraryEventBus;
import edu.course.library.service.LibraryService;
import edu.course.library.store.BookRepository;
import edu.course.library.store.InMemoryBookRepository;
import edu.course.library.store.InMemoryLoanRecordRepository;
import edu.course.library.store.InMemoryReaderRepository;
import edu.course.library.store.LoanRecordRepository;
import edu.course.library.store.ReaderRepository;

import java.time.LocalDate;

/**
 * 业务测试装配：手动 new 出仓储、事件总线与业务外观，不依赖 A 的容器，
 * 因此业务测试在容器完成之前就能独立运行。
 */
public final class LibraryFixture {

    public static final String STUDENT_ID = "S001";
    public static final String SECOND_STUDENT_ID = "S002";
    public static final String TEACHER_ID = "T001";

    public static final String BOOK_A = "B001";
    public static final String BOOK_B = "B002";
    public static final String BOOK_C = "B003";

    /** 固定业务日期，保证借期、逾期断言与运行日期无关。 */
    public static final LocalDate TODAY = LocalDate.of(2026, 3, 2);

    private final ReaderRepository readers = new InMemoryReaderRepository();
    private final BookRepository books = new InMemoryBookRepository();
    private final LoanRecordRepository records = new InMemoryLoanRecordRepository();
    private final LibraryEventBus eventBus = new LibraryEventBus();
    private final RecordingEventListener recorder = new RecordingEventListener();
    private final LibraryService service;
    private LocalDate today = TODAY;

    public LibraryFixture() {
        readers.save(new Reader(STUDENT_ID, "张三", ReaderType.STUDENT));
        readers.save(new Reader(SECOND_STUDENT_ID, "李四", ReaderType.STUDENT));
        readers.save(new Reader(TEACHER_ID, "王老师", ReaderType.TEACHER));
        books.save(new Book(BOOK_A, "数据结构", "严蔚敏"));
        books.save(new Book(BOOK_B, "操作系统", "汤小丹"));
        books.save(new Book(BOOK_C, "编译原理", "陈火旺"));
        eventBus.subscribe(recorder);
        this.service = new LibraryService(readers, books, records, eventBus, () -> today);
    }

    public LibraryService service() {
        return service;
    }

    public ReaderRepository readers() {
        return readers;
    }

    public BookRepository books() {
        return books;
    }

    public LoanRecordRepository records() {
        return records;
    }

    public LibraryEventBus eventBus() {
        return eventBus;
    }

    public RecordingEventListener recorder() {
        return recorder;
    }

    public Book book(String bookId) {
        return books.findById(bookId).orElseThrow();
    }

    public int recordCount() {
        return records.findAll().size();
    }

    /** 把业务日期推进到指定日期，用于逾期场景。 */
    public LibraryFixture moveTo(LocalDate date) {
        this.today = date;
        return this;
    }
}
