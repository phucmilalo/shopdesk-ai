package com.shopdesk.shop;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Mỗi shop có 200 lượt AI trả lời mỗi ngày, đếm trong database. */
@IntegrationTest
class AiReplyLimitTest {

    static final Instant LAST_SECOND_OF_THE_DAY = Instant.parse("2027-01-05T16:59:59Z"); // 23:59:59 ở Việt Nam
    static final Instant MIDNIGHT = Instant.parse("2027-01-05T17:00:00Z");

    @Autowired
    ShopService shops;
    @Autowired
    TestAccounts accounts;
    @Autowired
    JdbcTemplate jdbc;

    Account owner;
    long shopId;

    @BeforeEach
    void newShop() throws Exception {
        owner = accounts.registerOwner();
        shopId = shopIdOf(owner);
    }

    @Test
    void simultaneousRepliesCannotPassTheLimit() throws Exception {
        List<Callable<Boolean>> replies = Collections.nCopies(220,
                () -> shops.tryUseAiReply(shopId, LAST_SECOND_OF_THE_DAY));

        List<Boolean> allowed = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (Future<Boolean> result : pool.invokeAll(replies)) {
                allowed.add(result.get());
            }
        }

        assertThat(Collections.frequency(allowed, true)).isEqualTo(200);
        assertThat(shops.tryUseAiReply(shopIdOf(accounts.registerOwner()), LAST_SECOND_OF_THE_DAY))
                .as("shop khác còn nguyên lượt").isTrue();
        assertThat(shops.tryUseAiReply(shopId, MIDNIGHT)).as("sang ngày mới ở Việt Nam").isTrue();
    }

    @Test
    void shopWithTheBotOffUsesNoReplies() throws Exception {
        accounts.switchBot(owner, false);

        assertThat(shops.tryUseAiReply(shopId, MIDNIGHT)).isFalse();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM ai_replies WHERE shop_id = ?", Integer.class, shopId))
                .isZero();
    }

    private long shopIdOf(Account account) {
        return jdbc.queryForObject("SELECT shop_id FROM users WHERE email = ?", Long.class, account.email());
    }
}
