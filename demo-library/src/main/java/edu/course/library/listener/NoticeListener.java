package edu.course.library.listener;

import edu.course.library.event.LibraryEvent;
import edu.course.library.event.LibraryEventListener;
import edu.course.library.event.LibraryEventType;
import edu.course.library.notification.NoticeSender;

import java.util.Objects;

/**
 * 通知监听器（观察者模式中的具体观察者）。
 *
 * <p>它不认识借阅流程，只认事件和 {@link NoticeSender}：借阅成功就发一条通知，
 * 其他事件（归还、挂失）不在这里处理。换邮件或短信渠道时，本类一行都不用改。</p>
 */
public final class NoticeListener implements LibraryEventListener {

    private final NoticeSender sender;

    public NoticeListener(NoticeSender sender) {
        this.sender = Objects.requireNonNull(sender, "通知渠道不能为空");
    }

    @Override
    public void onEvent(LibraryEvent event) {
        Objects.requireNonNull(event, "事件不能为空");
        if (event.type() != LibraryEventType.BORROWED) {
            return;
        }
        sender.send(event.reader().id(), messageOf(event));
    }

    /**
     * 通知正文：{@code 借阅成功:图书编号:书名:应还日期}。
     * 内容只由事件快照决定，监听器不需要回查仓储。
     */
    public static String messageOf(LibraryEvent event) {
        return "借阅成功:" + event.book().id() + ":" + event.book().title()
                + ":应还" + event.loan().dueDate();
    }

    public NoticeSender sender() {
        return sender;
    }
}
