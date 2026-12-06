package edu.course.venue.notification;

import java.util.Objects;

/**
 * 一次模拟通知的发送记录：接收者、内容、渠道。
 *
 * <p>用它替代真实网络调用，测试可以直接断言接收者、内容完全一致与调用次数，
 * 不依赖 {@code System.out.println}。</p>
 */
public record NoticeDelivery(String channel, String recipient, String message) {

    public NoticeDelivery {
        Objects.requireNonNull(channel, "渠道不能为空");
        Objects.requireNonNull(recipient, "接收者不能为空");
        Objects.requireNonNull(message, "通知内容不能为空");
    }
}
