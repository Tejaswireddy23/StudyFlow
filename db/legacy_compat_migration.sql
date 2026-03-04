USE studyflow;

DROP PROCEDURE IF EXISTS add_col_if_missing;
DELIMITER //
CREATE PROCEDURE add_col_if_missing(
    IN p_table VARCHAR(64),
    IN p_column VARCHAR(64),
    IN p_definition VARCHAR(255)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = DATABASE()
          AND table_name = p_table
          AND column_name = p_column
    ) THEN
        SET @sql = CONCAT('ALTER TABLE ', p_table, ' ADD COLUMN ', p_column, ' ', p_definition);
        PREPARE stmt FROM @sql;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END//
DELIMITER ;

CALL add_col_if_missing('users', 'password_hash', 'VARCHAR(64)');
CALL add_col_if_missing('users', 'class_semester', 'VARCHAR(100)');
CALL add_col_if_missing('users', 'academic_year', 'VARCHAR(40)');
CALL add_col_if_missing('users', 'about_me', 'TEXT');
CALL add_col_if_missing('users', 'profile_photo_url', 'VARCHAR(500)');
CALL add_col_if_missing('users', 'preferred_theme', 'VARCHAR(40) NOT NULL DEFAULT ''auto''');
CALL add_col_if_missing('users', 'resume_text', 'TEXT');
CALL add_col_if_missing('users', 'resume_link', 'VARCHAR(500)');
CALL add_col_if_missing('users', 'is_verified', 'TINYINT(1) NOT NULL DEFAULT 0');
CALL add_col_if_missing('users', 'verification_token', 'VARCHAR(120)');
CALL add_col_if_missing('users', 'verification_code', 'VARCHAR(12)');
CALL add_col_if_missing('users', 'verification_expires_at', 'DATETIME');
CALL add_col_if_missing('users', 'reset_token', 'VARCHAR(120)');
CALL add_col_if_missing('users', 'reset_code', 'VARCHAR(12)');
CALL add_col_if_missing('users', 'reset_expires_at', 'DATETIME');
CALL add_col_if_missing('users', 'streak', 'INT NOT NULL DEFAULT 0');
CALL add_col_if_missing('users', 'last_streak_date', 'DATE');
CALL add_col_if_missing('users', 'created_at', 'TIMESTAMP DEFAULT CURRENT_TIMESTAMP');

CALL add_col_if_missing('tasks', 'title', 'VARCHAR(255)');
CALL add_col_if_missing('tasks', 'reminder_time', 'VARCHAR(5)');
CALL add_col_if_missing('subjects', 'notes', 'TEXT');

UPDATE users
SET password_hash = SHA2(password, 256)
WHERE (password_hash IS NULL OR password_hash = '')
  AND password IS NOT NULL
  AND password <> '';

UPDATE users
SET is_verified = verified
WHERE verified IS NOT NULL;

UPDATE users
SET verification_token = token
WHERE token IS NOT NULL
  AND token <> '';

UPDATE tasks
SET title = task_name
WHERE (title IS NULL OR title = '')
  AND task_name IS NOT NULL;

DROP PROCEDURE IF EXISTS add_col_if_missing;
