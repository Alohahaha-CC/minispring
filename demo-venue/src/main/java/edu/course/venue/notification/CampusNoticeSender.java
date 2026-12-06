package edu.course.venue.notification;

/**
 * 模拟"校内公告"渠道。
 *
 * <p>它与 {@link EmailNoticeSender} 同时注册，用来证明 {@code VenueService} 的
 * {@code @Qualifier("emailNotice")} 确实按名称选中了邮件渠道，而不是"碰巧只有一个实现"。</p>
 */
public final class CampusNoticeSender extends RecordingNoticeSender {

    public CampusNoticeSender() {
        super("校内公告");
    }
}
