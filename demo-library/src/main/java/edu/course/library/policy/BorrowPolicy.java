package edu.course.library.policy;

import edu.course.library.domain.ReaderType;

/** 借阅策略：把"不同读者借多久"从业务流程中剥离，新增读者类型只需增加实现。 */
public interface BorrowPolicy {

    /** 本策略负责的读者类型。 */
    ReaderType readerType();

    /** 借期天数。 */
    int loanDays();

    /** 便于日志与报告展示的说明。 */
    String description();
}
