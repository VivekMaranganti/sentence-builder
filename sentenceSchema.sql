CREATE DATABASE IF NOT EXISTS sentence_builder;

USE sentence_builder;

-- Stores unique words and their statistics
CREATE TABLE IF NOT EXISTS words (
    word_id INT AUTO_INCREMENT PRIMARY KEY,
    word_text VARCHAR(255) NOT NULL UNIQUE,
    frequency INT NOT NULL DEFAULT 0,
    start_count INT NOT NULL DEFAULT 0,
    end_count INT NOT NULL DEFAULT 0
);

-- Stores relationships between consecutive words
CREATE TABLE IF NOT EXISTS word_transitions (
    previous_word_id INT NOT NULL,
    next_word_id INT NOT NULL,
    transition_count INT NOT NULL DEFAULT 0,

    PRIMARY KEY (previous_word_id, next_word_id),

    FOREIGN KEY (previous_word_id)
        REFERENCES words(word_id),

    FOREIGN KEY (next_word_id)
        REFERENCES words(word_id)
);

-- Records imported text files
CREATE TABLE IF NOT EXISTS imported_files (
    file_id INT AUTO_INCREMENT PRIMARY KEY,
    file_name VARCHAR(255) NOT NULL,
    word_count INT NOT NULL DEFAULT 0,
    imported_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Tracks generated sentences
CREATE TABLE IF NOT EXISTS generated_sentences (
    sentence_id INT AUTO_INCREMENT PRIMARY KEY,
    sentence_text TEXT NOT NULL,
    algorithm VARCHAR(50) NOT NULL,
    generated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);
/*
SET FOREIGN_KEY_CHECKS = 0;

TRUNCATE TABLE word_transitions;
TRUNCATE TABLE words;
TRUNCATE TABLE imported_files;
TRUNCATE TABLE generated_sentences;

SET FOREIGN_KEY_CHECKS = 1;
*/
-- View all stored words and their stats
SELECT * FROM words LIMIT 100;

-- View word-to-word transition counts
SELECT * FROM word_transitions LIMIT 100;

-- View imported files history
SELECT * FROM imported_files;

-- View generated sentences log
SELECT * FROM generated_sentences;