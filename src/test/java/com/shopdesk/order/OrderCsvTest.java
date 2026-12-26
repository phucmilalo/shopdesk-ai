package com.shopdesk.order;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderCsvTest {

    private static final String HEADER = "code,customer_phone,status\n";

    @Test
    void wrongRowsAreReportedWithTheirLineNumberAndCorrectRowsAreKept() {
        OrderCsv csv = OrderCsv.parse(HEADER + """
                DH001,0901234567,PENDING
                ,0901234567,PENDING

                DH003,123,PENDING
                DH004,0901234567,LOST
                DH005,0901234567
                DH006,0901234567,shipping
                DH007,abc,PENDING""");

        assertThat(csv.rows()).extracting(OrderCsv.Row::code).containsExactly("DH001", "DH006");
        assertThat(csv.errors()).extracting(OrderCsv.RowError::line).containsExactly(3L, 5L, 6L, 7L, 9L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0901234567", "+84901234567", "84901234567", "090 123 4567", "090.123.4567"})
    void phoneIsStoredInOneFormat(String phone) {
        OrderCsv csv = OrderCsv.parse(HEADER + "DH001," + phone + ",PENDING\n");

        assertThat(csv.rows()).extracting(OrderCsv.Row::customerPhone).containsExactly("0901234567");
    }

    @Test
    void fileSavedByExcelIsAccepted() {
        OrderCsv csv = OrderCsv.parse("\uFEFFCode,Status,Customer_Phone\r\n\"DH,001\",PENDING,0901234567\r\n");

        assertThat(csv.rows()).extracting(OrderCsv.Row::code).containsExactly("DH,001");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "code,status\nDH001,PENDING\n", "code,code,status\n", HEADER + "\"DH001,0901234567,PENDING\n"})
    void unreadableFileIsRejected(String content) {
        assertThatThrownBy(() -> OrderCsv.parse(content)).isInstanceOf(ResponseStatusException.class);
    }
}
