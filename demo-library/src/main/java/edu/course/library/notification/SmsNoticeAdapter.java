package edu.course.library.notification;

import java.util.Objects;

/**
 * 适配器：把不可修改的 {@link LegacySmsClient} 接到业务自己的 {@link NoticeSender} 上。
 *
 * <p>只做三件事：接收业务的 {@code send(recipient, message)}、转成
 * {@code pushText(phone, text)}、把布尔返回值翻译成明确的结果。
 * 变化被限制在这一个类里：换短信厂商只改这里，借阅流程和监听器都不用动。</p>
 */
public final class SmsNoticeAdapter implements NoticeSender {

    private final LegacySmsClient client;

    public SmsNoticeAdapter(LegacySmsClient client) {
        this.client = Objects.requireNonNull(client, "短信客户端不能为空");
    }

    @Override
    public void send(String recipient, String message) {
        String phone = Objects.requireNonNull(recipient, "接收者不能为空");
        String text = Objects.requireNonNull(message, "通知内容不能为空");
        boolean accepted = client.pushText(phone, text);
        if (!accepted) {
            throw new NotificationFailedException(
                    "短信网关拒绝发送：接收者=" + phone + "，内容=" + text);
        }
    }

    /** 供装配与测试核对被适配的第三方组件。 */
    public LegacySmsClient client() {
        return client;
    }
}
