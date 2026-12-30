CREATE TABLE `collection_bucket` (
    `id` bigint NOT NULL AUTO_INCREMENT,
    `code` varchar(64) NOT NULL,
    `display_name` varchar(128) NOT NULL,
    `export_filename` varchar(128) NOT NULL,
    `is_wantlist` bit(1) NOT NULL DEFAULT b'0',
    `sort_order` int NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `UK_collection_bucket_code` (`code`),
    UNIQUE KEY `UK_collection_bucket_export_filename` (`export_filename`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO `collection_bucket` (`id`, `code`, `display_name`, `export_filename`, `is_wantlist`, `sort_order`)
VALUES (1, 'JUWAN_HOWARD', 'Juwan Howard Collection', 'cards.json', b'0', 10),
       (2, 'WANTLIST', 'Wantlist', 'wantlist.json', b'1', 20),
       (3, 'BASEBALL', 'Baseball Collection', 'baseball.json', b'0', 30),
       (4, 'FLAWLESS', 'Exquisite Flawless', 'flawless.json', b'0', 40),
       (5, 'PANINI', 'Panini Flawless', 'panini.json', b'0', 50);

ALTER TABLE `card`
    ADD COLUMN `collection_id` bigint NOT NULL DEFAULT 1;

CREATE INDEX `idx_card_collection_season` ON `card` (`collection_id`, `season_id`);

ALTER TABLE `card`
    ADD CONSTRAINT `fk_card_collection` FOREIGN KEY (`collection_id`) REFERENCES `collection_bucket` (`id`);
