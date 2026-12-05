package edu.course.library.store;

import edu.course.library.domain.LoanRecord;

import java.util.List;
import java.util.Optional;

/** 借阅记录仓储：记录不可变，更新状态时以新记录覆盖同一编号。 */
public interface LoanRecordRepository {

    void save(LoanRecord record);

    Optional<LoanRecord> findById(String recordId);

    /** 某本书当前借出中的记录。 */
    Optional<LoanRecord> findActiveByBook(String bookId);

    List<LoanRecord> findByReader(String readerId);

    List<LoanRecord> findAll();
}
