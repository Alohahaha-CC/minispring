package edu.course.library.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

/**
 * 借阅记录（不可变）：归还、挂失都返回新记录，历史记录因此天然留痕。
 * 通过 {@link #returned(LocalDate)}、{@link #lost()} 生成后继版本，避免外部随意改字段。
 */
public record LoanRecord(String id,
                         String readerId,
                         String bookId,
                         LocalDate borrowDate,
                         LocalDate dueDate,
                         LocalDate returnDate,
                         LoanStatus status) {

    public LoanRecord {
        id = Values.text(id, "记录编号");
        readerId = Values.text(readerId, "读者编号");
        bookId = Values.text(bookId, "图书编号");
        Objects.requireNonNull(borrowDate, "借出日期不能为空");
        Objects.requireNonNull(dueDate, "应还日期不能为空");
        Objects.requireNonNull(status, "记录状态不能为空");
        if (dueDate.isBefore(borrowDate)) {
            throw new IllegalArgumentException("应还日期不能早于借出日期");
        }
        if (status == LoanStatus.RETURNED && returnDate == null) {
            throw new IllegalArgumentException("已归还记录必须有归还日期");
        }
        if (status != LoanStatus.RETURNED && returnDate != null) {
            throw new IllegalArgumentException("未归还记录不能带归还日期");
        }
    }

    /** 新建借出中记录，应还日期 = 借出日期 + 策略天数。 */
    public static LoanRecord borrowed(String readerId, String bookId, LocalDate borrowDate, int loanDays) {
        Values.positive(loanDays, "借期天数");
        return new LoanRecord(UUID.randomUUID().toString(), readerId, bookId,
                borrowDate, borrowDate.plusDays(loanDays), null, LoanStatus.BORROWED);
    }

    public boolean active() {
        return status == LoanStatus.BORROWED;
    }

    /** 是否逾期：仅在借出中、且今天晚于应还日期时为真。 */
    public boolean overdue(LocalDate today) {
        Objects.requireNonNull(today, "今天不能为空");
        return active() && today.isAfter(dueDate);
    }

    /** 逾期天数；未逾期为 0。 */
    public long overdueDays(LocalDate today) {
        Objects.requireNonNull(today, "今天不能为空");
        if (!overdue(today)) {
            return 0L;
        }
        return ChronoUnit.DAYS.between(dueDate, today);
    }

    /** 生成已归还版本，只有借出中的记录可以归还。 */
    public LoanRecord returned(LocalDate date) {
        Objects.requireNonNull(date, "归还日期不能为空");
        if (!active()) {
            throw new LibraryException("记录[" + id + "]当前状态为" + status.label() + "，不能归还");
        }
        return new LoanRecord(id, readerId, bookId, borrowDate, dueDate, date, LoanStatus.RETURNED);
    }

    /** 生成遗失版本，只有借出中的记录可以标记遗失。 */
    public LoanRecord lost() {
        if (!active()) {
            throw new LibraryException("记录[" + id + "]当前状态为" + status.label() + "，不能标记遗失");
        }
        return new LoanRecord(id, readerId, bookId, borrowDate, dueDate, null, LoanStatus.LOST);
    }
}
