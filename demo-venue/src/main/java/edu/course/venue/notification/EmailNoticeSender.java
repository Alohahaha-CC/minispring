package edu.course.venue.notification;

/**
 * 模拟邮件通知，注册名为 {@code emailNotice}，是场地登记的默认通知渠道。
 *
 * <p>不接真实邮件服务器，只把发送记录留在内存里供测试断言。</p>
 */
public final class EmailNoticeSender extends RecordingNoticeSender {

    public EmailNoticeSender() {
        super("邮件通知");
    }
}
