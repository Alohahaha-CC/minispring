package edu.course.library.service;

import edu.course.library.domain.Book;
import edu.course.library.domain.LoanRecord;
import edu.course.library.policy.PolicyRouter;
import java.util.List;
import java.util.Optional;

/** 图书业务的对外接口，供 JDK 代理获取和注入。 */
public interface LibraryOperations {
    LoanRecord borrow(String readerId, String bookId);
    LoanRecord returnBook(String readerId, String bookId);
    LoanRecord reportLost(String readerId, String bookId);
    Optional<Book> findBook(String bookId);
    Optional<LoanRecord> findActiveLoan(String bookId);
    List<LoanRecord> loansOf(String readerId);
    List<Book> availableBooks();
    PolicyRouter policies();
}
