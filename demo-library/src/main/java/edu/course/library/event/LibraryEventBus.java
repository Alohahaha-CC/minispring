package edu.course.library.event;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 进程内事件总线：同步发布，按注册顺序逐个回调。
 *
 * <p>设计决策：单个监听器抛异常时只记录日志并继续回调其余监听器，不向调用方传播。
 * 原因是事件发布发生在借阅/归还已经提交之后，此时业务结果无法回滚；
 * 若把监听器异常抛给调用方，会出现"业务已成功却被报告为失败"的不一致。
 * 代价是通知失败不会中断主流程，需要监听器自身记录失败。</p>
 */
public final class LibraryEventBus implements EventPublisher {

    private static final System.Logger LOG = System.getLogger(LibraryEventBus.class.getName());

    private final List<LibraryEventListener> listeners = new CopyOnWriteArrayList<>();

    @Override
    public void subscribe(LibraryEventListener listener) {
        listeners.add(Objects.requireNonNull(listener, "监听器不能为空"));
    }

    @Override
    public boolean unsubscribe(LibraryEventListener listener) {
        return listeners.remove(listener);
    }

    @Override
    public void publish(LibraryEvent event) {
        Objects.requireNonNull(event, "事件不能为空");
        for (LibraryEventListener listener : listeners) {
            try {
                listener.onEvent(event);
            } catch (RuntimeException ex) {
                LOG.log(System.Logger.Level.WARNING,
                        "监听器处理" + event.type().label() + "事件失败，已隔离：" + listener
                                + "，原因：" + ex.getClass().getSimpleName() + ": " + ex.getMessage());
            }
        }
    }

    @Override
    public int listenerCount() {
        return listeners.size();
    }
}
