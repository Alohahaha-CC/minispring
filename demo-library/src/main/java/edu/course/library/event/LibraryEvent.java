package edu.course.library.event;

import edu.course.library.domain.Book;
import edu.course.library.domain.LoanRecord;
import edu.course.library.domain.Reader;

import java.time.Instant;

/**
 * 业务事件（观察者模式中的"主题通知"）。
 * 事件只在业务成功提交后发布，携带完成该笔业务所需的全部快照，监听器无需回查仓储。
 */
public sealed interface LibraryEvent permits BookBorrowedEvent, BookReturnedEvent, BookLostEvent {

    LibraryEventType type();

    LoanRecord loan();

    Reader reader();

    Book book();

    Instant occurredAt();
}
