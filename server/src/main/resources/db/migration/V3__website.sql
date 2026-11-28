-- Public website content managed by the school: news, events, gallery, downloads, contact messages, settings
CREATE TABLE web_items (
    id         VARCHAR(64)  PRIMARY KEY,
    kind       VARCHAR(16)  NOT NULL,
    slug       VARCHAR(80),
    sort_key   VARCHAR(40)  NOT NULL,
    file_path  VARCHAR(300),
    payload    TEXT         NOT NULL,
    created_at VARCHAR(40)  NOT NULL
);
CREATE INDEX idx_web_kind_sort ON web_items (kind, sort_key);
CREATE INDEX idx_web_slug ON web_items (slug);
