package edu.course.library.event;

/** 事件类型，供监听器按类型分流（例如只对借阅发通知、只对归还写审计）。 */
public enum LibraryEventType {
    BORROWED("借阅成功"),
    RETURNED("归还成功"),
    LOST("挂失成功");

    private final String label;

    LibraryEventType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
