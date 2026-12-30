package com.shopdesk.assistant;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumbersTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            0901234567                       | 0901234567
            sđt em là 0901234567.            | 0901234567
            số 090 123 4567 nhé              | 090 123 4567
            +84 90.123.4567                  | +84 90.123.4567
            0901234567 1 áo size M           | 0901234567
            024 1234 5678                    | 024 1234 5678
            đơn DH001, sđt 0901234567        | 0901234567
            nhầm 0900000001, đúng 0900000002 | 0900000002
            đơn DH84 0901234567              | 0901234567
            đơn 84 0901234567                | 0901234567
            DH0 0901234567                   | 0901234567
            sđt0901234567                    | 0901234567
            0901/234/567                     | 0901/234/567
            đơn DH084 0901 234 567           | 0901 234 567
            đơn 084 0901 234 567             | 0901 234 567
            DH084 0084/901/234/567           | 0084/901/234/567
            mã 07 +84 901 234 567            | +84 901 234 567
            09 01 23 45 67 12 áo             | 09 01 23 45 67
            """)
    void findsTheLastPhoneNumberInAMessage(String text, String expected) {
        assertThat(PhoneNumbers.findLast(text)).contains(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            đơn DH001, sđt 0901234567 nhé | đơn DH001, sđt [số điện thoại] nhé
            sđt0901.234.567               | sđt[số điện thoại]
            0900000001 hoặc +84900000002  | [số điện thoại] hoặc [số điện thoại]
            áo 350.000đ size M, mã 12345  | áo 350.000đ size M, mã 12345
            đơn DH84 0901234567           | đơn DH84 [số điện thoại]
            đơn 84 0901234567             | đơn 84 [số điện thoại]
            DH0 0901234567                | DH0 [số điện thoại]
            0900000001,0900000002         | [số điện thoại],[số điện thoại]
            đơn DH084 0901 234 567        | đơn DH084 [số điện thoại]
            đơn 084 0901 234 567          | đơn 084 [số điện thoại]
            DH084 0084/901/234/567        | DH084 [số điện thoại]
            +84 (0) - 901 - 234 - 567     | [số điện thoại]
            mã 12/84 901 234 567          | mã 12/[số điện thoại]
            (090) 123 4567                | ([số điện thoại]
            """)
    void masksEveryPhoneNumberAndNothingElse(String text, String expected) {
        assertThat(PhoneNumbers.mask(text)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0901,234,567", "0901_234_567", "0901/234/567", "0901:234:567", "0901*234*567",
            "0901\u00a0234\u00a0567", "0901\u2013234\u2013567", "0901\u200b234567", "0901 - 234 - 567", "09.01.23.45.67",
            "09-01-23-45-67", "０９０１２３４５６７", "0084901234567", "0084 901 234 567", "+84 (0)901234567",
            "840901234567", "84.901.234.567", "0901 234.567"})
    void masksUnusualWaysToWriteAPhoneNumber(String phone) {
        assertThat(PhoneNumbers.mask("sđt " + phone + " nhé")).isEqualTo("sđt [số điện thoại] nhé");
    }

    @ParameterizedTest
    @ValueSource(strings = {"350.000đ", "giá 1.200.000", "1.050.000 hay 2.000.000", "1.050.000, 2.000.000",
            "84.000đ, 1.200.000đ", "84.500đ hoặc 1.200.000đ", "100 000 000 đồng", "đơn DH0123 1.200.000đ",
            "09/01/2027 10:30", "01/01/2027 - 15/01/2027", "mở 08:00-22:00 ngày 03/01", "09-01-2027 08:30",
            "giao 05/01 hoặc 06/01/2027", "đơn DH001, DH002, DH003", "DH0123", "đơn 0123456", "size 38 39 40 41 42",
            "cao 165cm nặng 50.5kg", "vòng 90-60-90"})
    void pricesDatesOrderCodesAndSizesAreNotMasked(String text) {
        assertThat(PhoneNumbers.mask(text)).isEqualTo(text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Còn hàng không shop?", "đơn DH0901234567", "mã 12345", "chuyển khoản 1000000000000000"})
    void ignoresOtherNumbers(String text) {
        assertThat(PhoneNumbers.findLast(text)).isEmpty();
    }
}
