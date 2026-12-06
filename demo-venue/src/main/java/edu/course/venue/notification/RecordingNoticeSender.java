package edu.course.venue.notification;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 可记录调用情况的模拟通知渠道基类。
 *
 * <p>两个具体渠道只在"渠道名"上不同，发送行为完全一致，所以把记录逻辑收在这里，
 * 子类不需要重复实现计数与快照。真实项目里这里会换成 JavaMail 或短信 SDK 的实现。</p>
 */
public abstract class RecordingNoticeSender implements NoticeSender {

    private final String channel;
    private final List<NoticeDelivery> deliveries = new CopyOnWriteArrayList<>();

    protected RecordingNoticeSender(String channel) {
        this.channel = Objects.requireNonNull(channel, "渠道名不能为空");
    }

    @Override
    public final void send(String recipient, String message) {
        deliveries.add(new NoticeDelivery(channel,
                Objects.requireNonNull(recipient, "接收者不能为空"),
                Objects.requireNonNull(message, "通知内容不能为空")));
    }

    public String channel() {
        return channel;
    }

    /** 只读快照，按发送顺序返回。 */
    public List<NoticeDelivery> deliveries() {
        return List.copyOf(deliveries);
    }

    public int count() {
        return deliveries.size();
    }

    public NoticeDelivery last() {
        if (deliveries.isEmpty()) {
            throw new IllegalStateException(channel + "还没有发送过任何通知");
        }
        return deliveries.get(deliveries.size() - 1);
    }

    @Override
    public String toString() {
        return channel + "[已发送 " + deliveries.size() + " 次]";
    }
}
