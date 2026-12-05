package edu.course.library.domain;

/** 图书对外可见的状态编码，与状态模式中的三个状态对象一一对应。 */
public enum BookStatus {
    AVAILABLE("可借"),
    BORROWED("已借出"),
    LOST("已遗失");

    private final String label;

    BookStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
