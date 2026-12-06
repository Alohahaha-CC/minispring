package edu.course.library.policy;

import edu.course.library.domain.ReaderType;

/** 学生策略：借期 14 天。 */
public final class StudentPolicy implements BorrowPolicy {

    public static final int LOAN_DAYS = 14;

    @Override
    public ReaderType readerType() {
        return ReaderType.STUDENT;
    }

    @Override
    public int loanDays() {
        return LOAN_DAYS;
    }

    @Override
    public String description() {
        return "学生借期 " + LOAN_DAYS + " 天";
    }
}
