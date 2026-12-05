package edu.course.library.domain;

/** 领域对象的取值校验工具，避免各实体重复写判空逻辑。 */
public final class Values {

    private Values() {
    }

    public static String text(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + "不能为空");
        }
        return value;
    }

    public static int positive(int value, String field) {
        if (value <= 0) {
            throw new IllegalArgumentException(field + "必须为正数，实际为 " + value);
        }
        return value;
    }
}
