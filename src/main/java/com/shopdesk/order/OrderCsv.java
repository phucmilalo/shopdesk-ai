package com.shopdesk.order;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Đọc file CSV thành các dòng đúng và danh sách lỗi. Không đụng tới database. */
record OrderCsv(List<Row> rows, List<RowError> errors) {

    record Row(String code, String customerPhone, OrderStatus status) {
    }

    public record RowError(long line, String message) {
    }

    private static final List<String> COLUMNS = List.of("code", "customer_phone", "status");

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader().setSkipHeaderRecord(true).setIgnoreHeaderCase(true).setTrim(true).get();

    static OrderCsv parse(String content) {
        OrderCsv result = new OrderCsv(new ArrayList<>(), new ArrayList<>());
        // Excel chèn ký tự BOM vô hình ở đầu file, để nguyên thì tên cột đầu tiên bị sai
        String text = content.startsWith("\uFEFF") ? content.substring(1) : content;
        try (CSVParser parser = CSVParser.parse(text, FORMAT)) {
            if (!parser.getHeaderMap().keySet().containsAll(COLUMNS)) {
                throw new IllegalArgumentException("Thiếu cột");
            }
            for (CSVRecord record : parser) {
                try {
                    result.rows.add(toRow(record));
                } catch (InvalidRowException ex) {
                    result.errors.add(new RowError(parser.getCurrentLineNumber(), ex.getMessage()));
                }
            }
            return result;
        } catch (IOException | UncheckedIOException | IllegalStateException | IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Không đọc được file. Dòng đầu cần có các cột code, customer_phone, status, cách nhau bằng dấu phẩy", ex);
        }
    }

    private static Row toRow(CSVRecord record) throws InvalidRowException {
        if (!record.isConsistent()) {
            throw new InvalidRowException("Số cột không khớp với dòng tiêu đề");
        }
        String code = record.get("code");
        if (code.isEmpty() || code.length() > 50) {
            throw new InvalidRowException("Mã đơn cần từ 1 đến 50 ký tự");
        }
        String phone = normalizePhone(record.get("customer_phone"));
        if (!phone.matches("0\\d{9,10}")) {
            throw new InvalidRowException("Số điện thoại không hợp lệ");
        }
        try {
            return new Row(code, phone, OrderStatus.valueOf(record.get("status").toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            throw new InvalidRowException("Trạng thái phải là PENDING, SHIPPING, DELIVERED hoặc CANCELLED");
        }
    }

    /** Đưa +84 90 123 4567, 0084 90 123 4567 và 090.123.4567 về cùng dạng 0901234567, để tra đơn không phụ thuộc cách gõ. */
    static String normalizePhone(String phone) {
        return phone.replaceAll("[\\s.()-]", "").replaceFirst("^(\\+|00)?840?(?=\\d{9,10}$)", "0");
    }

    private static class InvalidRowException extends Exception {

        InvalidRowException(String message) {
            super(message);
        }
    }
}
