package edu.course.library.notification;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 模拟邮件渠道：与短信适配器平级的另一种 {@link NoticeSender}。
 *
 * <p>它只记录发送内容，不接真实邮件服务器。装配阶段用两份容器配置分别注入它和
 * {@link SmsNoticeAdapter}，即可验证"换渠道不改借阅主流程"。</p>
 */
public final class EmailNoticeSender implements NoticeSender {

    private final List<NoticeDelivery> deliveries = new CopyOnWriteArrayList<>();

    @Override
    public void send(String recipient, String message) {
        deliveries.add(new NoticeDelivery(recipient, message));
    }

    public List<NoticeDelivery> deliveries() {
        return List.copyOf(deliveries);
    }

    public int count() {
        return deliveries.size();
    }

    public NoticeDelivery last() {
        if (deliveries.isEmpty()) {
            throw new IllegalStateException("还没有发送过任何邮件通知");
        }
        return deliveries.get(deliveries.size() - 1);
    }

    @Override
    public String toString() {
        return "EmailNoticeSender[已发送 " + deliveries.size() + " 次]";
    }
}
