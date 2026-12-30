package com.shopdesk.auth;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.shopdesk.IntegrationTest;
import com.shopdesk.TestAccounts;
import com.shopdesk.TestAccounts.Account;
import com.shopdesk.auth.GoogleLogin.PendingLink;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Trọn luồng đăng nhập Google, chỉ thay máy chủ của Google bằng FakeGoogle. Mỗi Browser giữ phiên riêng. */
@IntegrationTest
@Import(FakeGoogle.class)
@TestPropertySource(properties = {
        "shopdesk.auth.google.client-id=" + FakeGoogle.CLIENT_ID,
        "shopdesk.auth.google.client-secret=" + FakeGoogle.CLIENT_SECRET
})
class GoogleLoginTest {

    static final String LINKED = "/#staff";
    static final String LINK_FAILED = "/?google=failed#staff";
    static final String LOGGED_IN = "/";
    static final String LOGIN_FAILED = "/login.html?google=failed";
    static final String NOT_LINKED = "/login.html?google=not-linked";

    @Autowired
    MockMvc mvc;
    @Autowired
    TestAccounts accounts;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    FakeGoogle google;

    Account owner;
    String sub;
    Browser browser;

    @BeforeEach
    void ownerWithAGoogleAccount() throws Exception {
        google.email = "ai-do@example.com";
        google.forgedNonce = null;
        owner = accounts.registerOwner();
        sub = UUID.randomUUID().toString();
        browser = new Browser();
    }

    @Test
    void ownerLinksOnceThenLogsInWithGoogle() throws Exception {
        assertThat(link(owner, sub)).isEqualTo(LINKED);
        mvc.perform(get("/api/staff").header("Authorization", owner.bearer()))
                .andExpect(jsonPath("$[0].googleLinked").value(true));

        MockHttpServletResponse response = browser.open(google.signIn(browser.clickLogin(), sub));

        assertThat(response.getRedirectedUrl()).isEqualTo(LOGGED_IN);
        assertThat(browser.session.isInvalid()).isTrue();
        Cookie cookie = response.getCookie("refresh_token");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.getAttribute("SameSite")).isEqualTo("Strict");
        assertThat(cookie.getPath()).isEqualTo("/api/auth");
        String body = mvc.perform(post("/api/auth/refresh").cookie(cookie)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/staff").header("Authorization", "Bearer " + JsonPath.read(body, "$.accessToken")))
                .andExpect(jsonPath("$[0].email").value(owner.email()));
    }

    @Test
    void googleIsAskedForNothingButTheIdentity() throws Exception {
        for (String url : new String[] {browser.clickLogin(), browser.clickLink(owner)}) {
            Map<String, String> request = FakeGoogle.parameters(url.substring(url.indexOf('?') + 1));

            assertThat(request).containsEntry("scope", "openid").containsEntry("code_challenge_method", "S256")
                    .containsEntry("prompt", "select_account").containsKeys("state", "nonce", "code_challenge")
                    .containsEntry("redirect_uri", "http://localhost/login/oauth2/code/google");
        }
        mvc.perform(get("/api/auth/google")).andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void sameEmailIsNotEnoughToLogIn() throws Exception {
        google.email = owner.email();
        long shopsBefore = count("shops");

        MockHttpServletResponse response = browser.open(google.signIn(browser.clickLogin(), sub));

        assertThat(response.getRedirectedUrl()).isEqualTo(NOT_LINKED);
        assertThat(response.getCookie("refresh_token")).isNull();
        assertThat(count("shops")).isEqualTo(shopsBefore);
        assertThat(subOf(owner)).isNull();
    }

    @Test
    void agentsCanNeitherLinkNorLogIn() throws Exception {
        Account agent = accounts.addAgent(owner);
        browser.requestLink(agent).andExpect(status().isForbidden());

        jdbc.update("UPDATE users SET google_sub = ? WHERE email = ?", sub, agent.email());
        assertThat(login(sub)).isEqualTo(NOT_LINKED);
    }

    @Test
    void roleIsCheckedAgainWhenGoogleReturns() throws Exception {
        String url = browser.clickLink(owner);
        jdbc.update("UPDATE users SET role = 'AGENT' WHERE email = ?", owner.email());

        assertThat(browser.open(google.signIn(url, sub)).getRedirectedUrl()).isEqualTo(LINK_FAILED);

        assertThat(subOf(owner)).isNull();
    }

    @Test
    void googleAccountOfAnotherOwnerIsNotTakenOver() throws Exception {
        link(owner, sub);
        Account other = accounts.registerOwner();

        assertThat(link(other, sub)).isEqualTo("/?google=taken#staff");

        assertThat(subOf(owner)).isEqualTo(sub);
        assertThat(subOf(other)).isNull();
    }

    @Test
    void linkingAgainReplacesTheOldGoogleAccount() throws Exception {
        link(owner, sub);
        String newSub = UUID.randomUUID().toString();

        assertThat(link(owner, newSub)).isEqualTo(LINKED);

        assertThat(login(sub)).isEqualTo(NOT_LINKED);
        assertThat(login(newSub)).isEqualTo(LOGGED_IN);
    }

    /** Chủ shop bấm nối rồi bỏ đi, người khác dùng tiếp đúng trình duyệt đó. */
    @Test
    void abandonedLinkIsNotFinishedBySomeoneElseLoggingIn() throws Exception {
        String abandoned = browser.clickLink(owner);

        String loginUrl = browser.clickLogin();
        assertThat(browser.open(google.signIn(loginUrl, sub)).getRedirectedUrl()).isEqualTo(NOT_LINKED);
        assertThat(subOf(owner)).isNull();

        // Quay lại trang Google còn mở từ lần bấm nối cũng không được
        browser.open(google.signIn(abandoned, sub));
        assertThat(subOf(owner)).isNull();
    }

    @Test
    void loggingOutCancelsAnUnfinishedLink() throws Exception {
        String url = browser.clickLink(owner);
        mvc.perform(post("/api/auth/logout").session(browser.session)).andExpect(status().isNoContent());

        assertThat(browser.open(google.signIn(url, sub)).getRedirectedUrl()).isEqualTo(LOGIN_FAILED);

        assertThat(subOf(owner)).isNull();
    }

    @Test
    void unfinishedLinkExpires() throws Exception {
        String url = browser.clickLink(owner);
        PendingLink link = (PendingLink) browser.session.getAttribute(GoogleLogin.PENDING_LINK);
        assertThat(link.expiresAt()).isBefore(Instant.now().plus(Duration.ofMinutes(6)));
        browser.session.setAttribute(GoogleLogin.PENDING_LINK,
                new PendingLink(link.state(), link.userId(), Instant.now()));

        assertThat(browser.open(google.signIn(url, sub)).getRedirectedUrl()).isEqualTo(LINK_FAILED);

        assertThat(subOf(owner)).isNull();
    }

    @Test
    void replyThatThisBrowserDidNotAskForIsRejected() throws Exception {
        link(owner, sub);
        String url = browser.clickLogin();
        String reply = google.signIn(url, sub);

        assertThat(new Browser().open(reply).getRedirectedUrl()).isEqualTo(LOGIN_FAILED);
        MockHttpServletResponse wrongState = browser.open(reply.replaceAll("state=[^&]+", "state=sai"));
        assertThat(wrongState.getRedirectedUrl()).isEqualTo(LOGIN_FAILED);
        assertThat(wrongState.getCookie("refresh_token")).isNull();
    }

    @Test
    void replyWorksOnlyOnce() throws Exception {
        link(owner, sub);
        String reply = google.signIn(browser.clickLogin(), sub);

        assertThat(browser.open(reply).getRedirectedUrl()).isEqualTo(LOGGED_IN);
        assertThat(browser.open(reply).getRedirectedUrl()).isEqualTo(LOGIN_FAILED);
    }

    @Test
    void idTokenIssuedForAnotherLoginIsRejected() throws Exception {
        link(owner, sub);
        google.forgedNonce = "nonce-cua-lan-khac";

        assertThat(login(sub)).isEqualTo(LOGIN_FAILED);
    }

    @Test
    void cancellingAtGoogleReturnsToWhereTheUserWas() throws Exception {
        assertThat(browser.open(google.cancel(browser.clickLink(owner))).getRedirectedUrl()).isEqualTo(LINK_FAILED);
        assertThat(browser.open(google.cancel(browser.clickLogin())).getRedirectedUrl()).isEqualTo(LOGIN_FAILED);
    }

    private String link(Account account, String googleSub) throws Exception {
        return browser.open(google.signIn(browser.clickLink(account), googleSub)).getRedirectedUrl();
    }

    private String login(String googleSub) throws Exception {
        return browser.open(google.signIn(browser.clickLogin(), googleSub)).getRedirectedUrl();
    }

    private String subOf(Account account) {
        return jdbc.queryForObject("SELECT google_sub FROM users WHERE email = ?", String.class, account.email());
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    class Browser {

        MockHttpSession session = new MockHttpSession();

        String clickLogin() throws Exception {
            return keepSession(mvc.perform(get("/oauth2/authorization/google").session(liveSession()))
                    .andExpect(status().isFound()).andReturn()).getRedirectedUrl();
        }

        String clickLink(Account account) throws Exception {
            return JsonPath.read(keepSession(requestLink(account).andExpect(status().isOk()).andReturn())
                    .getContentAsString(), "$.url");
        }

        ResultActions requestLink(Account account) throws Exception {
            return mvc.perform(post("/api/auth/google/link").session(liveSession())
                    .header("Authorization", account.bearer()));
        }

        MockHttpServletResponse open(String url) throws Exception {
            return mvc.perform(get(URI.create(url)).session(liveSession())).andReturn().getResponse();
        }

        /** Phiên đã hủy thì trình duyệt bắt đầu phiên mới. */
        private MockHttpSession liveSession() {
            if (session.isInvalid()) {
                session = new MockHttpSession();
            }
            return session;
        }

        private MockHttpServletResponse keepSession(MvcResult result) {
            session = (MockHttpSession) result.getRequest().getSession();
            return result.getResponse();
        }
    }
}
