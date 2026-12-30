package com.shopdesk.assistant;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.TestVisitors;
import com.shopdesk.TestVisitors.Visitor;
import com.shopdesk.assistant.OrderLookup.Outcome;
import com.shopdesk.assistant.OrderLookup.Result;
import com.shopdesk.order.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Mỗi test có một shop riêng với đơn DH001 của số 0901234567. */
@IntegrationTest
class OrderLookupTest {

    @Autowired
    OrderLookup lookup;
    @Autowired
    TestAccounts accounts;
    @Autowired
    TestVisitors visitors;
    @Autowired
    JdbcTemplate jdbc;

    Account owner;
    long shopId;
    Visitor visitor;

    @BeforeEach
    void shopWithOneOrder() throws Exception {
        owner = accounts.registerOwnerWithoutBot();
        shopId = shopIdOf(owner);
        insertOrder(shopId, "DH001", "SHIPPING");
        visitor = visitors.start(owner);
    }

    @Test
    void findsTheOrderWhenCodeAndPhoneMatch() throws Exception {
        visitors.send(visitor, "Số mình là +84 90 123 4567");
        visitors.send(visitor, "Đơn dh001 tới đâu rồi?");

        Result result = find("dh001 ");

        assertThat(result.outcome()).isEqualTo(Outcome.FOUND);
        assertThat(result.status()).isEqualTo(OrderStatus.SHIPPING);
        assertThat(result.updatedAt()).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0084 901 234 567", "+84 (0)901234567", "840901234567", "0901_234_567", "sđt0901/234/567"})
    void findsTheOrderHoweverThePhoneIsWritten(String phone) throws Exception {
        visitors.send(visitor, "Đơn DH001 " + phone);

        assertThat(find("DH001").outcome()).isEqualTo(Outcome.FOUND);
    }

    @Test
    void orderCodeEndingLikeAPhonePrefixDoesNotSpoilThePhone() throws Exception {
        insertOrder(shopId, "84", "SHIPPING");
        visitors.send(visitor, "đơn 84 0901234567");

        assertThat(find("84").outcome()).isEqualTo(Outcome.FOUND);
    }

    @Test
    void wrongPhoneAndWrongCodeGetTheSameAnswer() throws Exception {
        visitors.send(visitor, "0907654321");
        Result wrongPhone = find("DH001");
        visitors.send(visitor, "0901234567");
        Result wrongCode = find("DH999");

        assertThat(wrongPhone.outcome()).isEqualTo(Outcome.NOT_FOUND);
        assertThat(wrongPhone).isEqualTo(wrongCode);
    }

    @Test
    void orderOfAnotherShopIsNotFound() throws Exception {
        insertOrder(shopIdOf(accounts.registerOwner()), "DH002", "PENDING");
        visitors.send(visitor, "0901234567");

        assertThat(find("DH002").outcome()).isEqualTo(Outcome.NOT_FOUND);
    }

    @Test
    void onlyTheLatestPhoneIsTriedSoAListOfPhonesIsStillOneGuess() throws Exception {
        visitors.send(visitor, "0900000001, 0901234567, 0900000002");

        assertThat(find("DH001").outcome()).isEqualTo(Outcome.NOT_FOUND);
    }

    @Test
    void fiveWrongGuessesLockOnlyThatConversation() throws Exception {
        visitors.send(visitor, "0901234567");
        for (int i = 0; i < 5; i++) {
            assertThat(find("DH999").outcome()).isEqualTo(Outcome.NOT_FOUND);
        }

        assertThat(find("DH001")).isEqualTo(new Result(Outcome.LOCKED, null, null));

        visitor = visitors.start(owner);
        visitors.send(visitor, "0901234567");
        assertThat(find("DH001").outcome()).isEqualTo(Outcome.FOUND);
    }

    @Test
    void simultaneousGuessesCannotPassTheLimit() throws Exception {
        visitors.send(visitor, "0901234567");
        List<Callable<Outcome>> guesses = Collections.nCopies(20, () -> find("DH999").outcome());

        List<Outcome> outcomes = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (Future<Outcome> result : pool.invokeAll(guesses)) {
                outcomes.add(result.get());
            }
        }

        assertThat(outcomes).containsOnly(Outcome.NOT_FOUND, Outcome.LOCKED);
        assertThat(Collections.frequency(outcomes, Outcome.NOT_FOUND)).isEqualTo(5);
    }

    @Test
    void missingInfoAndCorrectLookupsAreNotCountedAsWrong() throws Exception {
        for (int i = 0; i < 6; i++) {
            assertThat(find("DH001").outcome()).isEqualTo(Outcome.MISSING_INFO);
        }
        visitors.send(visitor, "0901234567");
        assertThat(find(" ").outcome()).isEqualTo(Outcome.MISSING_INFO);
        assertThat(find(null).outcome()).isEqualTo(Outcome.MISSING_INFO);

        for (int i = 0; i < 6; i++) {
            assertThat(find("DH001").outcome()).isEqualTo(Outcome.FOUND);
        }
    }

    private Result find(String code) {
        return lookup.find(shopId, visitor.conversationId(), code);
    }

    private long shopIdOf(Account account) {
        return jdbc.queryForObject("SELECT shop_id FROM users WHERE email = ?", Long.class, account.email());
    }

    private void insertOrder(long shop, String code, String status) {
        jdbc.update("INSERT INTO orders (shop_id, code, customer_phone, status) VALUES (?, ?, '0901234567', ?)",
                shop, code, status);
    }
}
