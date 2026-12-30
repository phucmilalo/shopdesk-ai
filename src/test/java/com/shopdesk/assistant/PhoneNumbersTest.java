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
            """)
    void masksEveryPhoneNumberAndNothingElse(String text, String expected) {
        assertThat(PhoneNumbers.mask(text)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Còn hàng không shop?", "đơn DH0901234567", "mã 12345", "chuyển khoản 1000000000000000"})
    void ignoresOtherNumbers(String text) {
        assertThat(PhoneNumbers.findLast(text)).isEmpty();
    }
}
