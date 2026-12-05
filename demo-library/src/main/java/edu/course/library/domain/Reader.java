package edu.course.library.domain;

import java.util.Objects;

/** 读者（不可变值对象）。 */
public final class Reader {

    private final String id;
    private final String name;
    private final ReaderType type;

    public Reader(String id, String name, ReaderType type) {
        this.id = Values.text(id, "读者编号");
        this.name = Values.text(name, "读者姓名");
        this.type = Objects.requireNonNull(type, "读者类型不能为空");
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public ReaderType type() {
        return type;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Reader reader && id.equals(reader.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "Reader[" + id + "/" + name + "/" + type.label() + "]";
    }
}
