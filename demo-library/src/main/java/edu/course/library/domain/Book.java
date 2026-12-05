package edu.course.library.domain;

import edu.course.library.state.AvailableState;
import edu.course.library.state.BookState;

import java.util.Objects;

/**
 * 图书实体。图书自身不写 if/else 判断能否借还，而是把请求转交给当前状态对象，
 * 由状态对象决定"允许并给出下一状态"或"抛错"，见 {@link BookState}。
 */
public final class Book {

    private final String id;
    private final String title;
    private final String author;
    private BookState state;

    public Book(String id, String title, String author) {
        this.id = Values.text(id, "图书编号");
        this.title = Values.text(title, "书名");
        this.author = Values.text(author, "作者");
        this.state = AvailableState.INSTANCE;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String author() {
        return author;
    }

    public BookStatus status() {
        return state.code();
    }

    public boolean isAvailable() {
        return status() == BookStatus.AVAILABLE;
    }

    public boolean isBorrowed() {
        return status() == BookStatus.BORROWED;
    }

    /** 借出；状态不允许时由状态对象抛 {@link BookStateException}，且状态保持不变。 */
    public void borrow() {
        transition(state.borrow(this));
    }

    /** 归还；状态不允许时由状态对象抛 {@link BookStateException}，且状态保持不变。 */
    public void returnBack() {
        transition(state.returnBack(this));
    }

    /** 借出期间挂失；不允许时同上。 */
    public void reportLost() {
        transition(state.reportLost(this));
    }

    private void transition(BookState next) {
        this.state = Objects.requireNonNull(next, "下一状态不能为空");
    }

    @Override
    public String toString() {
        return "Book[" + id + "/" + title + "/" + status().label() + "]";
    }
}
