package edu.course.minispring.api;

/** 作用域标识；实际行为仍需通过 Scope 策略接口及两个实现完成。 */
public enum ScopeType {
    SINGLETON,
    PROTOTYPE
}
