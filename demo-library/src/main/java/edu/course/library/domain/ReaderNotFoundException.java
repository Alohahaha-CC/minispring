package edu.course.library.domain;

/** 读者未登记。 */
public class ReaderNotFoundException extends LibraryException {

    private final String readerId;

    public ReaderNotFoundException(String readerId) {
        super("未找到读者[" + readerId + "]");
        this.readerId = readerId;
    }

    public String readerId() {
        return readerId;
    }
}
