CREATE TABLE t_admin_user (
  id TINYINT NOT NULL PRIMARY KEY,
  username VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  password_hash VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  UNIQUE KEY uk_admin_username (username),
  CONSTRAINT ck_single_admin CHECK (id = 1)
) ENGINE=InnoDB;
