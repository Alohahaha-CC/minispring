package edu.course.venue.service;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.annotation.Qualifier;
import edu.course.venue.notification.NoticeSender;
import edu.course.venue.store.VenueStore;

import java.util.Objects;

/**
 * 场地登记业务实现。
 *
 * <p>登记按任务书规定的顺序执行：保存记录 → 生成回执 → 发送模拟通知 → 返回回执。
 * 任何一步的参数不合法都在写记录之前失败，避免出现"记录已存但没有通知"的半成品状态。</p>
 *
 * <p>容器装配约定：本类只有一个 public 构造器，两个参数都是可直接注册的 Bean；
 * {@code noticeSender} 用 {@code @Qualifier("emailNotice")} 精确选择邮件渠道，
 * 因此同一个容器里即使还有 {@code CampusNoticeSender} 也不会歧义。</p>
 */
public final class VenueService implements VenueOperations {

    /** 回执前缀，格式由任务书固定为"场地已登记:活动编号:场地名称"。 */
    public static final String RECEIPT_PREFIX = "场地已登记:";

    private final VenueStore store;
    private final NoticeSender noticeSender;

    public VenueService(VenueStore store, @Qualifier("emailNotice") NoticeSender noticeSender) {
        this.store = Objects.requireNonNull(store, "场地存储器不能为空");
        this.noticeSender = Objects.requireNonNull(noticeSender, "通知渠道不能为空");
    }

    @Override
    @Monitored  //声明需要增强
    public String reserve(String activityId, String room, String leader) {
        String activity = requireText(activityId, "活动编号");
        String place = requireText(room, "场地名称");
        String recipient = requireText(leader, "负责人");

        // 1. 保存"A-801:教学楼201"；2. 生成回执；3. 把同一内容发给负责人；4. 返回回执。
        String record = activity + ":" + place;
        store.save(record);
        String receipt = RECEIPT_PREFIX + record;
        noticeSender.send(recipient, receipt);
        return receipt;
    }

    @Override
    public int getRegisteredCount() {
        return store.count();
    }

    /** 供装配与测试核对当前通知渠道，不参与登记流程。 */
    public NoticeSender noticeSender() {
        return noticeSender;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + "不能为空");
        }
        return value;
    }
}
