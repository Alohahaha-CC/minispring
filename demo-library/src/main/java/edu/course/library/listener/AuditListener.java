package edu.course.library.listener;

import edu.course.library.event.LibraryEvent;
import edu.course.library.event.LibraryEventListener;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 审计监听器：只追加审计行，不发送消息、不抛业务异常。
 *
 * <p>与通知监听器分开，才能证明"借阅成功后通知与审计各收到一次"是靠两个独立观察者实现的，
 * 而不是在一个监听器里顺序调用两段逻辑。</p>
 */
public final class AuditListener implements LibraryEventListener {

    private final List<String> lines = new CopyOnWriteArrayList<>();

    @Override
    public void onEvent(LibraryEvent event) {
        Objects.requireNonNull(event, "事件不能为空");
        lines.add(lineOf(event));
    }

    /** 审计行：{@code 审计:借阅成功:读者S001:图书B001:记录<id>:时间<instant>}。 */
    public static String lineOf(LibraryEvent event) {
        return "审计:" + event.type().label()
                + ":读者" + event.reader().id()
                + ":图书" + event.book().id()
                + ":记录" + event.loan().id()
                + ":时间" + event.occurredAt();
    }

    public List<String> lines() {
        return List.copyOf(lines);
    }

    public int count() {
        return lines.size();
    }

    public String last() {
        if (lines.isEmpty()) {
            throw new IllegalStateException("还没有收到任何事件");
        }
        return lines.get(lines.size() - 1);
    }
}
