package edu.course.library.domain;

/** 读者类型：只描述"是谁"，可借天数由策略对象解释，避免把规则写死在枚举里。 */
public enum ReaderType {
    STUDENT("学生"),
    TEACHER("教师");

    private final String label;

    ReaderType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
