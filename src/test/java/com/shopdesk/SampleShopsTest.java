package com.shopdesk;

import com.shopdesk.TestAccounts.Account;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Dữ liệu mẫu phải nạp được qua API thật, đúng đường mà bản online sẽ nhận. */
@IntegrationTest
class SampleShopsTest {

    @LocalServerPort
    int port;
    @Autowired
    JdbcTemplate jdbc;

    @ParameterizedTest
    @CsvSource({"quan-ao, Tủ Áo Cá Voi Nhỏ", "my-pham, Mỹ phẩm Rêu Quýt"})
    void loadsEveryDocumentAndOrder(String folder, String shopName) throws Exception {
        Account owner = load(folder, TestAccounts.uniqueEmail());

        assertThat(jdbc.queryForObject("SELECT name FROM shops WHERE id = " + shopId(owner), String.class))
                .isEqualTo(shopName);
        assertThat(count("documents", owner)).isEqualTo(7);
        assertThat(count("orders", owner)).isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT status) FROM orders WHERE shop_id = " + shopId(owner),
                Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT content FROM documents WHERE title = 'Giao hàng và phí ship'"
                + " AND shop_id = " + shopId(owner), String.class)).contains("1-2 ngày, phí ").contains("\n- ");
    }

    @Test
    void stopsWithTheServersReasonWhenTheEmailIsTaken() throws Exception {
        String email = TestAccounts.uniqueEmail();
        load("quan-ao", email);

        assertThatThrownBy(() -> load("my-pham", email)).hasMessageContaining("409");
    }

    private Account load(String folder, String email) throws Exception {
        return new Account(email,
                SampleShops.load("http://localhost:" + port, folder, email, TestAccounts.PASSWORD), null);
    }

    private int count(String table, Account owner) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE shop_id = " + shopId(owner),
                Integer.class);
    }

    private long shopId(Account owner) {
        return jdbc.queryForObject("SELECT shop_id FROM users WHERE email = ?", Long.class, owner.email());
    }
}
