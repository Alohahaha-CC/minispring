package edu.course.library.domain;

/**
 * 图书对外可见的状态编码，与状态模式中的状态对象一一对应。
 *
 * <p>{@link #AVAILABLE} / {@link #BORROWED} / {@link #MAINTENANCE} 三项对应任务书 B02；
 * {@link #LOST} 是本组在任务书之外保留的挂失状态，只能从已借出进入，属终态。</p>
 */
public enum BookStatus {
    AVAILABLE("可借"),
    BORROWED("已借出"),
    MAINTENANCE("维修中"),
    LOST("已遗失");

    private final String label;

    BookStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
