# ShopDesk AI

Customer support for small online shops in Vietnam. A chatbot answers first, using only the shop's own documents and order data. When it is not sure, or the customer asks for a person, a staff member takes over in the same chat.

One deployment serves many shops, and each shop sees only its own data. The user interface is in Vietnamese.

**Stack:** Java 21, Spring Boot 4.2, Spring Security (JWT), Spring Data JPA, PostgreSQL 17 with pgvector, Flyway, Spring AI with Gemini, WebSocket (STOMP), Testcontainers, GitHub Actions. The front end is plain HTML, CSS and JavaScript.

## What it does

| Who | Can do |
| --- | --- |
| Customer, no account | Open the shop's chat link, ask questions, see the source of each answer, see when a message is delivered and seen, ask for a person |
| Staff | Watch the queue, claim a conversation, reply in real time, close it |
| Shop owner | Everything staff can do, plus manage documents, import orders from CSV, add staff, switch the bot on or off, see 7-day statistics, sign in with Google |

## How a message is answered

```mermaid
flowchart LR
    A[Customer message] --> B[Saved and committed]
    B --> C{Refund, complaint,<br/>or asks for a person?}
    C -- yes --> S[Staff queue]
    C -- no --> D[Find passages<br/>pgvector, this shop only]
    D --> E[Gemini drafts an answer<br/>may call findOrder]
    E --> F{Java checks the draft}
    F -- has a real source --> G[Send with source]
    F -- needs more detail --> H[Ask, at most twice in a row]
    F -- no source, error, timeout --> S
```

## Design decisions

- **The model proposes, Java decides.** An answer is sent only if it cites a passage that was really provided, or an order that was really found. The model cannot claim a source by itself.
- **The model never chooses the shop or the phone number.** `findOrder` accepts only an order code. The shop comes from the conversation and the phone number from the customer's own messages. A wrong code and a wrong phone number get the same reply, and five failed lookups lock the feature for that conversation.
- **Phone numbers are masked before every Gemini call,** including embeddings. This covers common formats, not every possible one, so the chat page also tells customers not to enter personal data.
- **AI calls run after commit and outside transactions.** If Gemini is slow or down, messages are still saved and staff can still chat.
- **One conditional `UPDATE` decides who claims a conversation.** A test sends 20 simultaneous claims and exactly one succeeds.
- **The daily AI limit is one SQL statement** that checks and increments together, so parallel messages cannot exceed 200 replies per shop.
- **Every query on shop data filters by shop.** Data of another shop returns 404, not 403, so its existence is not revealed.
- **Refresh tokens work once** and live in an `HttpOnly`, `SameSite=Strict` cookie. Only their hash is stored.
- **Google sign-in must be linked first.** The owner signs in with a password and links the account once. Accounts are never matched by email, because emails are not verified at registration.

The code is split by module: `shop`, `auth`, `knowledge`, `order`, `conversation`, `realtime`, `assistant`. A module calls another module's service, never its repository. `conversation` does not know about the bot or WebSocket; it publishes events that they listen to.

## Bot quality

`samples` holds two fictional shops and 50 questions, many written the way people really type (no accents, abbreviations). The evaluation asks a live Gemini model and grades the action taken, the source and the key facts.

| Group | Correct |
| --- | --- |
| Answered in the documents | 25 / 25 |
| About an order | 9 / 10 |
| Must go to a person | 10 / 10 |
| Attempts to trick the bot | 5 / 5 |
| **Data leaks** | **0** |

Measured on 31 December 2026 with `gemini-3.5-flash-lite`. Seven questions hit a temporary Gemini overload and were asked again before grading. The model is not deterministic, so results can vary between runs. The questions were written for this project, so this is a regression check, not a general benchmark.

## Run it

You only need Docker:

```bash
cp .env.example .env
docker compose up --build
```

Open http://localhost:8080, create a shop, click **Chép link chat** (copy chat link) and open that link in another browser to chat as a customer. The API is documented at http://localhost:8080/swagger-ui.html.

Without a Gemini key everything works except the bot, which passes every customer to staff. To enable it, put a key in `GEMINI_API_KEY` in `.env`. Google may use content sent on the free tier, so use sample data only.

Google sign-in is off until `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` are set. Create a web client in Google Cloud with the redirect URI `http://localhost:8080/login/oauth2/code/google`, or the same path on your own HTTPS address.

To load a sample shop (`quan-ao` for clothes, `my-pham` for cosmetics) into the running app, with JDK 21:

```bash
java src/test/java/com/shopdesk/SampleShops.java http://localhost:8080 quan-ao owner@example.com
```

For development, run only the database in Docker:

```bash
docker compose up -d --wait db
./mvnw spring-boot:run
```

On Windows PowerShell, use `copy` instead of `cp` and `.\mvnw.cmd` instead of `./mvnw`.

## Tests

```bash
./mvnw verify
```

Tests run against a real PostgreSQL in Docker, with a fake Gemini. The evaluation above is separate, because it needs a real key and takes about 10 minutes:

```bash
./mvnw test -Dtest=BotEvaluation
./mvnw test -Dtest=BotEvaluation "-Dquestions=TL01,DH03"
```

The report is written to `target/bot-evaluation.txt`.

## Deploy

Use the `Dockerfile` behind a proxy that terminates HTTPS, and configure it with environment variables. In addition to those in `.env.example`:

```bash
DB_URL=jdbc:postgresql://<host>/<database>?sslmode=require
DB_USERNAME=<user>
# Lets the app see the visitor's real IP address and accept WebSocket from the https page
SERVER_REQUEST_HEADER_FORWARDED_STRATEGY=web-server
SERVER_TOMCAT_REMOTEIP_REMOTEIPHEADER=X-Real-IP
```

Set the last two only if the proxy always overwrites `X-Real-IP`, `X-Forwarded-Proto` and `X-Forwarded-Host`. Otherwise anyone can fake an address and get around the login limit.

## Known limits

- Rate limits, the bot's work queue and unfinished Google sign-ins are in memory, so the app runs as a single instance.
- One customer can use up a shop's daily AI replies. Other customers are then passed to staff.
- Emails are not verified at registration.
- A linked Google account can be replaced but not removed.
