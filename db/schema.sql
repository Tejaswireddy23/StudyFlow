CREATE DATABASE IF NOT EXISTS studyflow;
USE studyflow;

CREATE TABLE IF NOT EXISTS users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(64) NOT NULL,
    class_semester VARCHAR(100),
    academic_year VARCHAR(40),
    goal VARCHAR(255),
    about_me TEXT,
    profile_photo_url VARCHAR(500),
    preferred_theme VARCHAR(40) NOT NULL DEFAULT 'auto',
    resume_text TEXT,
    resume_link VARCHAR(500),
    is_verified TINYINT(1) NOT NULL DEFAULT 0,
    verification_token VARCHAR(120),
    verification_code VARCHAR(12),
    verification_expires_at DATETIME,
    reset_token VARCHAR(120),
    reset_code VARCHAR(12),
    reset_expires_at DATETIME,
    streak INT NOT NULL DEFAULT 0,
    last_streak_date DATE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS tasks (
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    title VARCHAR(255) NOT NULL,
    task_date DATE NOT NULL,
    status ENUM('pending','done','missed') NOT NULL DEFAULT 'pending',
    reminder_time VARCHAR(5),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_tasks_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_tasks_user_date (user_id, task_date)
);

CREATE TABLE IF NOT EXISTS subjects (
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    name VARCHAR(150) NOT NULL,
    type ENUM('semester','skill') NOT NULL,
    semester VARCHAR(50),
    notes TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_subjects_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS subject_pdfs (
    id INT AUTO_INCREMENT PRIMARY KEY,
    subject_id INT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    file_path VARCHAR(700) NOT NULL,
    uploaded_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pdfs_subject FOREIGN KEY (subject_id) REFERENCES subjects(id) ON DELETE CASCADE
);
