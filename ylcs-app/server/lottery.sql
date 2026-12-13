CREATE TABLE lottery (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(100) NOT NULL,
    description TEXT NOT NULL,
    deadline BIGINT NOT NULL COMMENT 'UTC Unix milliseconds',
    min_level INT NOT NULL,
    min_coin INT NOT NULL,
    prizes JSON NOT NULL,
    state VARCHAR(12) NOT NULL DEFAULT 'OPEN',
    created_by INT NOT NULL,
    created_at BIGINT NOT NULL,
    algorithm INT NOT NULL,
    public_seed CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    private_seed CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    rules_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    commitment CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    sealed_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    sealed_count INT NULL,
    closed_by INT NULL,
    closed_at BIGINT NULL,
    winners JSON NULL,
    PRIMARY KEY (id),
    KEY lottery_deadline_id (deadline, id),
    CHECK (state IN ('OPEN', 'DRAWN', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE lottery_entry (
    lottery_id BIGINT NOT NULL,
    uid INT NOT NULL,
    joined_at BIGINT NOT NULL,
    PRIMARY KEY (lottery_id, uid),
    CONSTRAINT lottery_entry_lottery_fk FOREIGN KEY (lottery_id) REFERENCES lottery (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
