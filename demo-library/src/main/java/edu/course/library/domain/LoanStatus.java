package edu.course.library.domain;

/** 借阅记录状态：借出中、已归还、借出期间遗失。 */
public enum LoanStatus {
    BORROWED("借出中"),
    RETURNED("已归还"),
    LOST("已遗失");

    private final String label;

    LoanStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
