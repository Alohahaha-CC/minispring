package edu.course.library.domain;

/** 业务规则冲突的统一异常基类；调用方可以只捕获本类型，也可以按子类细分处理。 */
public class LibraryException extends RuntimeException {

    public LibraryException(String message) {
        super(message);
    }

    public LibraryException(String message, Throwable cause) {
        super(message, cause);
    }
}
