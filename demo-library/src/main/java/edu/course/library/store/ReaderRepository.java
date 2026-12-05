package edu.course.library.store;

import edu.course.library.domain.Reader;

import java.util.List;
import java.util.Optional;

/** 读者仓储：业务只依赖接口，便于替换成数据库或内存实现。 */
public interface ReaderRepository {

    void save(Reader reader);

    Optional<Reader> findById(String readerId);

    List<Reader> findAll();
}
