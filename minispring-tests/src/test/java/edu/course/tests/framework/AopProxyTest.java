package edu.course.tests.framework;

import edu.course.minispring.annotation.Monitored;
import edu.course.minispring.aop.ProxyFactory;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

public class AopProxyTest {
    public interface BorrowService {
        String borrow(String title);
        String plain();
        void fail() throws IOException;
    }

    public static class BorrowServiceImpl implements BorrowService {
        int calls;
        final IOException failure = new IOException("demo failure");

        @Monitored
        public String borrow(String title) {
            calls++;
            return "borrowed: " + title;
        }

        public String plain() {
            calls++;
            return "plain";
        }

        @Monitored
        public void fail() throws IOException {
            calls++;
            throw failure;
        }
    }

    @Test
    void monitoredMethodReturnsResultAndRunsLoggingOutsideTiming() {
        var target = new BorrowServiceImpl();
        var logs = new ArrayList<String>();
        var proxy = ProxyFactory.create(BorrowService.class, target, logs::add);
        assertEquals("borrowed: Java", proxy.borrow("Java"));
        assertEquals(1, target.calls);
        assertEquals(4, logs.size());
        assertEquals("[LOG] start borrow", logs.get(0));
        assertTrue(logs.get(1).matches("\\[TIME] borrow elapsedNs=\\d+"));
        assertEquals(List.of("[LOG] success borrow", "[LOG] end borrow"), logs.subList(2, 4));
    }

    @Test
    void unannotatedMethodHasNoEnhancement() {
        var target = new BorrowServiceImpl();
        var logs = new ArrayList<String>();
        var proxy = ProxyFactory.create(BorrowService.class, target, logs::add);
        assertEquals("plain", proxy.plain());
        assertEquals(1, target.calls);
        assertTrue(logs.isEmpty());
    }

    @Test
    void failureKeepsOriginalExceptionAndStillRecordsTimeAndEnd() {
        var target = new BorrowServiceImpl();
        var logs = new ArrayList<String>();
        var proxy = ProxyFactory.create(BorrowService.class, target, logs::add);
        assertSame(target.failure, assertThrows(IOException.class, proxy::fail));
        assertEquals(1, target.calls);
        assertEquals(4, logs.size());
        assertTrue(logs.get(1).startsWith("[TIME] fail elapsedNs="));
        assertEquals("[LOG] failed fail: IOException", logs.get(2));
        assertEquals("[LOG] end fail", logs.get(3));
    }

    @Test
    void repeatedCallsUseIndependentChains() {
        var target = new BorrowServiceImpl();
        var logs = new ArrayList<String>();
        var proxy = ProxyFactory.create(BorrowService.class, target, logs::add);
        proxy.borrow("A");
        proxy.borrow("B");
        assertEquals(2, target.calls);
        assertEquals(8, logs.size());
        assertEquals("[LOG] start borrow", logs.get(4));
    }

    @Test
    void objectMethodsHaveConsistentProxyIdentity() {
        var logs = new ArrayList<String>();
        var target = new BorrowServiceImpl();
        var proxy = ProxyFactory.create(BorrowService.class, target, logs::add);
        assertEquals(proxy, proxy);
        assertNotEquals(proxy, target);
        assertEquals(System.identityHashCode(proxy), proxy.hashCode());
        assertTrue(proxy.toString().contains("MiniSpringProxy"));
        assertTrue(logs.isEmpty());
    }

    /** 汇报演示入口，使用与测试相同的独立示例，不依赖业务或容器。 */
    public static void main(String[] args) {
        var proxy = ProxyFactory.create(BorrowService.class, new BorrowServiceImpl(), System.out::println);
        System.out.println(proxy.borrow("Java"));
        try {
            proxy.fail();
        } catch (IOException expected) {
            System.out.println("Caller received original exception: " + expected.getMessage());
        }
    }
}
