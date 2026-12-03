CREATE TABLE app_user (
    id VARCHAR(36) PRIMARY KEY,
    google_subject VARCHAR(255) NOT NULL,
    email TEXT NOT NULL,
    display_name TEXT NOT NULL,
    profile_picture_url TEXT,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    last_login_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT app_user_google_subject_unique UNIQUE (google_subject)
);
