package edu.course.library.store;

import edu.course.library.domain.Book;

import java.util.List;
import java.util.Optional;

/** 图书仓储。 */
public interface BookRepository {

    void save(Book book);

    Optional<Book> findById(String bookId);

    List<Book> findAll();

    List<Book> findAvailable();
}
