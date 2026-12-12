package edu.course.library.state;

import edu.course.library.domain.Book;
import edu.course.library.domain.BookStatus;

/**
 * 状态模式的状态接口：每个状态自己判断"能不能做这件事"，
 * 允许时返回迁移后的下一状态对象，不允许时抛 {@code BookStateException}。
 *
 * <p>状态对象本身不保存数据、无实例字段，用单例常量表达；
 * 图书状态的唯一写入点是 {@link Book} 的 borrow / returnBack / reportLost /
 * sendToMaintenance / finishMaintenance。</p>
 */
public interface BookState {

    /** 对外可见的状态编码。 */
    BookStatus code();

    /** 借出，返回下一状态。 */
    BookState borrow(Book book);

    /** 归还，返回下一状态。 */
    BookState returnBack(Book book);

    /** 挂失，返回下一状态。 */
    BookState reportLost(Book book);

    /** 送修，返回下一状态；只有可借图书允许送修。 */
    BookState sendToMaintenance(Book book);

    /** 维修完成回到可借，返回下一状态；只有维修中的图书允许结束维修。 */
    BookState finishMaintenance(Book book);
}
