USE studyflow;

ALTER TABLE users ADD COLUMN IF NOT EXISTS academic_year VARCHAR(40) AFTER class_semester;
ALTER TABLE users ADD COLUMN IF NOT EXISTS preferred_theme VARCHAR(40) NOT NULL DEFAULT 'auto' AFTER profile_photo_url;
ALTER TABLE users ADD COLUMN IF NOT EXISTS resume_text TEXT AFTER preferred_theme;
ALTER TABLE users ADD COLUMN IF NOT EXISTS resume_link VARCHAR(500) AFTER resume_text;
ALTER TABLE users ADD COLUMN IF NOT EXISTS verification_code VARCHAR(12) AFTER verification_token;
ALTER TABLE users ADD COLUMN IF NOT EXISTS verification_expires_at DATETIME AFTER verification_code;
ALTER TABLE users ADD COLUMN IF NOT EXISTS reset_token VARCHAR(120) AFTER verification_expires_at;
ALTER TABLE users ADD COLUMN IF NOT EXISTS reset_code VARCHAR(12) AFTER reset_token;
ALTER TABLE users ADD COLUMN IF NOT EXISTS reset_expires_at DATETIME AFTER reset_code;
ALTER TABLE subjects ADD COLUMN IF NOT EXISTS notes TEXT AFTER semester;
