-- MySQL 8 / InnoDB. Apply once before deploying the Native server.
-- All BIGINT times are UTC epoch milliseconds. Existing user.createTime keeps its original semantics.
-- No legacy tables or user assets are modified.
CREATE TABLE lottery (
    id INT NOT NULL AUTO_INCREMENT,
    createdBy INT NOT NULL,
    publishRequestId VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    rules JSON NOT NULL,
    state VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    algorithmVersion INT NOT NULL,
    rulesHash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    commitment VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    encryptedSeed CHAR(112) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    createdAt BIGINT NOT NULL,
    sealedAt BIGINT NULL,
    sealedBy INT NULL,
    drawnAt BIGINT NULL,
    drawnBy INT NULL,
    cancelledAt BIGINT NULL,
    cancelledBy INT NULL,
    cancelReason VARCHAR(1000) NULL,
    participantCount INT NULL,
    participantsHash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    revealedSeed CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    winners JSON NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY lottery_publish_request (createdBy, publishRequestId),
    KEY lottery_state_page (state, id),
    CONSTRAINT lottery_state CHECK (state IN ('PUBLISHED', 'SEALED', 'DRAWN', 'CANCELLED')),
    CONSTRAINT lottery_reveal CHECK ((state = 'DRAWN' AND revealedSeed IS NOT NULL) OR (state <> 'DRAWN' AND revealedSeed IS NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE lottery_entry (
    lotteryId INT NOT NULL,
    uid INT NOT NULL,
    joinedAt BIGINT NOT NULL,
    PRIMARY KEY (lotteryId, uid),
    CONSTRAINT lottery_entry_activity FOREIGN KEY (lotteryId) REFERENCES lottery(id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
