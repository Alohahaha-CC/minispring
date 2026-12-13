package edu.course.tests.business;

import edu.course.library.notification.LegacySmsClient;
import edu.course.library.notification.NotificationFailedException;
import edu.course.library.notification.SmsNoticeAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T17 / L08：短信适配器调用第三方接口，正确映射 success / false。
 *
 * <p>另用反射确认第三方组件的类声明与方法签名没被改动，避免"为了适配改第三方"的做法。</p>
 */
@DisplayName("T17 / L08 短信适配：调用一次、内容一致、false 转明确异常")
class SmsNoticeAdapterTest {

    private static final String PHONE = "13800000001";
    private static final String MESSAGE = "借阅成功:B001:数据结构:应还2026-03-16";

    private LegacySmsClient client;
    private SmsNoticeAdapter adapter;

    @BeforeEach
    void setUp() {
        client = new LegacySmsClient();
        adapter = new SmsNoticeAdapter(client);
    }

    @Test
    @DisplayName("网关成功：pushText 恰好调用一次，手机号与短信内容原样传递")
    void successMapsToSinglePush() {
        adapter.send(PHONE, MESSAGE);

        assertEquals(1, client.pushCount());
        assertEquals(PHONE, client.pushes().get(0).phone());
        assertEquals(MESSAGE, client.pushes().get(0).text());
    }

    @Test
    @DisplayName("网关返回 false：适配器抛 NotificationFailedException，不吞掉失败")
    void failureMapsToNotificationException() {
        client.simulateFailure();

        NotificationFailedException ex = assertThrows(NotificationFailedException.class,
                () -> adapter.send(PHONE, MESSAGE));

        assertEquals(1, client.pushCount());
        assertTrue(ex.getMessage().contains(PHONE), ex.getMessage());
        assertTrue(ex.getMessage().contains(MESSAGE), ex.getMessage());
    }

    @Test
    @DisplayName("第三方组件未被改动：仍是 public final class，pushText(String, String) 返回 boolean")
    void legacyClientKeepsItsDeclarationAndSignature() throws NoSuchMethodException {
        assertTrue(Modifier.isFinal(LegacySmsClient.class.getModifiers()), "LegacySmsClient 应保持 final");
        Method pushText = LegacySmsClient.class.getMethod("pushText", String.class, String.class);
        assertEquals(boolean.class, pushText.getReturnType());
        assertTrue(Modifier.isPublic(pushText.getModifiers()));
        assertEquals(2, pushText.getParameterCount());
    }

    @Test
    @DisplayName("接收者为空时适配器在调用网关前就拒绝，避免把脏数据推给第三方")
    void blankRecipientRejectedBeforeGateway() {
        assertThrows(NullPointerException.class, () -> adapter.send(null, MESSAGE));
        assertEquals(0, client.pushCount());
    }
}
