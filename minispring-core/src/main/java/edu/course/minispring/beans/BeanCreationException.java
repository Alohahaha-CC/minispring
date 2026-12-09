package edu.course.minispring.beans;

/**
 * Bean 定义、依赖解析或创建过程中出现的明确错误。
 */
public final class BeanCreationException extends RuntimeException {

    public BeanCreationException(String message) {
        super(message);
    }

    public BeanCreationException(String message, Throwable cause) {
        super(message, cause);
    }
}