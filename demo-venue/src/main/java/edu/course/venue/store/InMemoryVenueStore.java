package edu.course.venue.store;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/** 内存实现：只要求单线程演示场景正确，容器本身也不要求多线程语义。 */
public final class InMemoryVenueStore implements VenueStore {

    private final List<String> records = new CopyOnWriteArrayList<>();

    @Override
    public void save(String record) {
        records.add(Objects.requireNonNull(record, "登记记录不能为空"));
    }

    @Override
    public int count() {
        return records.size();
    }

    @Override
    public List<String> records() {
        return List.copyOf(records);
    }
}
