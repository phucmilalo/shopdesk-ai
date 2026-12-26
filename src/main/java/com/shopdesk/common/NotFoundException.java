package com.shopdesk.common;

/** Không tìm thấy, hoặc dữ liệu thuộc shop khác. Hai trường hợp trả lời giống nhau để không lộ thông tin. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
