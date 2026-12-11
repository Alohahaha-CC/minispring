package edu.course.tests.business;

import edu.course.library.domain.LibraryException;
import edu.course.library.domain.Reader;
import edu.course.library.domain.ReaderType;
import edu.course.library.policy.PolicyRouter;
import edu.course.library.policy.StudentPolicy;
import edu.course.library.policy.TeacherPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** T15 组成之一：借阅策略（策略模式）的单元测试。 */
@DisplayName("L01 借阅策略：学生 14 天、教师 30 天")
class BorrowPolicyTest {

    private final PolicyRouter router = PolicyRouter.defaults();

    @Test
    @DisplayName("学生策略借期为 14 天")
    void studentPolicyIsFourteenDays() {
        Reader student = new Reader("S001", "张三", ReaderType.STUDENT);

        assertEquals(14, router.loanDaysFor(student));
        assertEquals(ReaderType.STUDENT, router.policyFor(student).readerType());
        assertTrue(new StudentPolicy().description().contains("14"));
    }

    @Test
    @DisplayName("教师策略借期为 30 天")
    void teacherPolicyIsThirtyDays() {
        Reader teacher = new Reader("T001", "王老师", ReaderType.TEACHER);

        assertEquals(30, router.loanDaysFor(teacher));
        assertEquals(ReaderType.TEACHER, router.policyFor(teacher).readerType());
        assertTrue(new TeacherPolicy().description().contains("30"));
    }

    @Test
    @DisplayName("同一读者类型可以按类型直接取策略")
    void routerSelectsByReaderType() {
        assertEquals(14, router.policyFor(ReaderType.STUDENT).loanDays());
        assertEquals(30, router.policyFor(ReaderType.TEACHER).loanDays());
    }

    @Test
    @DisplayName("缺少读者类型策略时给出明确业务异常，而不是返回 null")
    void missingPolicyFailsExplicitly() {
        PolicyRouter onlyStudent = new PolicyRouter(List.of(new StudentPolicy()));

        LibraryException error = assertThrows(LibraryException.class,
                () -> onlyStudent.policyFor(ReaderType.TEACHER));

        assertTrue(error.getMessage().contains("教师"), "异常消息应指出缺少哪种类型的策略");
    }

    @Test
    @DisplayName("同一读者类型注册两个策略时注册失败")
    void duplicatePolicyRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new PolicyRouter(List.of(new StudentPolicy(), new StudentPolicy())));
    }

    @Test
    @DisplayName("策略集合为空时注册失败")
    void emptyPolicyRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PolicyRouter(List.of()));
    }
}
