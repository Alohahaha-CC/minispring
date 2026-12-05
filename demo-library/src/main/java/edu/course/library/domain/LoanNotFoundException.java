package edu.course.library.domain;

/** 图书没有对应的借出中记录（归还或挂失时出现）。 */
public class LoanNotFoundException extends LibraryException {

    public LoanNotFoundException(String message) {
        super(message);
    }
}
