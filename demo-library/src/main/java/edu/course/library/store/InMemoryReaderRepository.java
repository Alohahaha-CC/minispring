package edu.course.library.store;

import edu.course.library.domain.Reader;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** 内存实现：保留插入顺序，读取返回快照，避免外部改动内部集合。 */
public final class InMemoryReaderRepository implements ReaderRepository {

    private final Map<String, Reader> readers = new LinkedHashMap<>();

    @Override
    public void save(Reader reader) {
        Objects.requireNonNull(reader, "读者不能为空");
        readers.put(reader.id(), reader);
    }

    @Override
    public Optional<Reader> findById(String readerId) {
        return Optional.ofNullable(readers.get(Objects.requireNonNull(readerId, "读者编号不能为空")));
    }

    @Override
    public List<Reader> findAll() {
        return List.copyOf(readers.values());
    }
}
