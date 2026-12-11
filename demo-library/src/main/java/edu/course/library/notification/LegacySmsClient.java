package edu.course.library.notification;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 第三方模拟短信网关：不可修改的既有组件。
 *
 * <p>类声明 {@code public final class} 与公开方法
 * {@code public boolean pushText(String phone, String text)} 保持任务书给出的原样，
 * 不 implements 我们的 {@link NoticeSender}，也不引入任何业务概念——这正是需要适配器的原因。</p>
 *
 * <p>为了能验证"调用了几次、发给谁、内容是什么"以及"网关返回 false 时怎么办"，
 * 这里额外提供模拟网关自身需要的记录与结果开关：它们只是模拟设施，不改变
 * {@code pushText} 的签名与返回类型，也不影响调用方的使用方式。</p>
 */
public final class LegacySmsClient {

    private final List<SmsPush> pushes = new CopyOnWriteArrayList<>();
    private volatile boolean accepted = true;

    /** 模拟短信网关并记录调用；不接入真实网络。 */
    public boolean pushText(String phone, String text) {
        pushes.add(new SmsPush(Objects.requireNonNull(phone, "手机号不能为空"),
                Objects.requireNonNull(text, "短信内容不能为空")));
        return accepted;
    }

    /** 让网关后续返回失败，用于验证适配器的失败映射。 */
    public void simulateFailure() {
        this.accepted = false;
    }

    /** 恢复网关成功返回。 */
    public void simulateSuccess() {
        this.accepted = true;
    }

    public int pushCount() {
        return pushes.size();
    }

    /** 只读快照，按调用顺序返回。 */
    public List<SmsPush> pushes() {
        return List.copyOf(pushes);
    }

    @Override
    public String toString() {
        return "LegacySmsClient[调用 " + pushes.size() + " 次]";
    }
}
