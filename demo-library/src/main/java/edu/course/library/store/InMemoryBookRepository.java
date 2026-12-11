package edu.course.library.store;

import edu.course.library.domain.Book;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** 内存实现：保存同一 Book 实例，状态变更对查询方立即可见。 */
public final class InMemoryBookRepository implements BookRepository {

    private final Map<String, Book> books = new LinkedHashMap<>();

    @Override
    public void save(Book book) {
        Objects.requireNonNull(book, "图书不能为空");
        books.put(book.id(), book);
    }

    @Override
    public Optional<Book> findById(String bookId) {
        return Optional.ofNullable(books.get(Objects.requireNonNull(bookId, "图书编号不能为空")));
    }

    @Override
    public List<Book> findAll() {
        return List.copyOf(books.values());
    }

    @Override
    public List<Book> findAvailable() {
        return books.values().stream().filter(Book::isAvailable).toList();
    }
}
