package edu.course.library.store;

import edu.course.library.domain.LoanRecord;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** 内存实现：以记录编号为键，归还/挂失写回新版本，旧版本被覆盖但业务上仍可追溯同一条记录。 */
public final class InMemoryLoanRecordRepository implements LoanRecordRepository {

    private final Map<String, LoanRecord> records = new LinkedHashMap<>();

    @Override
    public void save(LoanRecord record) {
        Objects.requireNonNull(record, "借阅记录不能为空");
        records.put(record.id(), record);
    }

    @Override
    public Optional<LoanRecord> findById(String recordId) {
        return Optional.ofNullable(records.get(Objects.requireNonNull(recordId, "记录编号不能为空")));
    }

    @Override
    public Optional<LoanRecord> findActiveByBook(String bookId) {
        String key = Objects.requireNonNull(bookId, "图书编号不能为空");
        return records.values().stream()
                .filter(LoanRecord::active)
                .filter(record -> record.bookId().equals(key))
                .findFirst();
    }

    @Override
    public List<LoanRecord> findByReader(String readerId) {
        String key = Objects.requireNonNull(readerId, "读者编号不能为空");
        return records.values().stream()
                .filter(record -> record.readerId().equals(key))
                .toList();
    }

    @Override
    public List<LoanRecord> findAll() {
        return List.copyOf(records.values());
    }
}
