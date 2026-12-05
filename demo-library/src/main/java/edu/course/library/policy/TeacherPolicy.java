package edu.course.library.policy;

import edu.course.library.domain.ReaderType;

/** 教师策略：借期 30 天。 */
public final class TeacherPolicy implements BorrowPolicy {

    public static final int LOAN_DAYS = 30;

    @Override
    public ReaderType readerType() {
        return ReaderType.TEACHER;
    }

    @Override
    public int loanDays() {
        return LOAN_DAYS;
    }

    @Override
    public String description() {
        return "教师借期 " + LOAN_DAYS + " 天";
    }
}
