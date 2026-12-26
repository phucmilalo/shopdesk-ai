package com.shopdesk.common;

/** Yêu cầu hợp lệ nhưng xung đột với dữ liệu đang có, ví dụ email đã được dùng. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
