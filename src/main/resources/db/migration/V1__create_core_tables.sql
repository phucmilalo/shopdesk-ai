CREATE TABLE shops (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    public_key  VARCHAR(40)  NOT NULL UNIQUE,
    bot_enabled BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id       BIGINT       NOT NULL REFERENCES shops (id),
    email         VARCHAR(254) NOT NULL UNIQUE CHECK (email = lower(email)),
    full_name     VARCHAR(100) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(10)  NOT NULL CHECK (role IN ('OWNER', 'AGENT')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Không thừa: conversations cần cặp này để khóa ngoại (assigned_to, shop_id)
    UNIQUE (id, shop_id)
);
CREATE INDEX idx_users_shop ON users (shop_id);

-- Chỉ lưu bản băm: lộ database cũng không dùng được token
CREATE TABLE refresh_tokens (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash CHAR(64)    NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);

CREATE TABLE documents (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id    BIGINT       NOT NULL REFERENCES shops (id),
    title      VARCHAR(200) NOT NULL,
    content    TEXT         NOT NULL,
    status     VARCHAR(12)  NOT NULL CHECK (status IN ('PROCESSING', 'READY', 'FAILED')),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_documents_shop ON documents (shop_id);

CREATE TABLE orders (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id        BIGINT      NOT NULL REFERENCES shops (id),
    code           VARCHAR(50) NOT NULL,
    customer_phone VARCHAR(20) NOT NULL,
    status         VARCHAR(12) NOT NULL
        CHECK (status IN ('PENDING', 'SHIPPING', 'DELIVERED', 'CANCELLED')),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Hai shop được trùng mã đơn, trong một shop thì không
    UNIQUE (shop_id, code)
);

CREATE TABLE conversations (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id            BIGINT      NOT NULL REFERENCES shops (id),
    visitor_token_hash CHAR(64)    NOT NULL,
    status             VARCHAR(10) NOT NULL
        CHECK (status IN ('BOT', 'WAITING', 'ASSIGNED', 'CLOSED')),
    assigned_to        BIGINT,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Database tự chặn việc giao hội thoại cho nhân viên của shop khác
    FOREIGN KEY (assigned_to, shop_id) REFERENCES users (id, shop_id),
    CHECK (status <> 'ASSIGNED' OR assigned_to IS NOT NULL)
);
CREATE INDEX idx_conversations_shop_status ON conversations (shop_id, status);

CREATE TABLE messages (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    conversation_id BIGINT        NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    sender_type     VARCHAR(10)   NOT NULL CHECK (sender_type IN ('CUSTOMER', 'BOT', 'AGENT')),
    content         VARCHAR(4000) NOT NULL,
    sources         JSONB,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_messages_conversation ON messages (conversation_id, id);
