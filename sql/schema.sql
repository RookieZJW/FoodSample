-- 高校餐厅食品留样管理系统 · MySQL 8 建表脚本（可重复执行，表已存在时不会报错）
-- 字符集 utf8mb4，存储引擎 InnoDB；索引随建表语句内联定义，兼容 MySQL 8.0。

CREATE TABLE IF NOT EXISTS sys_user (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(64) NOT NULL UNIQUE,
  password VARCHAR(128) NOT NULL,
  real_name VARCHAR(64) NOT NULL,
  role_code VARCHAR(32) NOT NULL,
  canteen_id BIGINT,
  phone VARCHAR(32),
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS canteen (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(128) NOT NULL,
  address VARCHAR(255),
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS dining_window (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  canteen_id BIGINT NOT NULL,
  code VARCHAR(32) NOT NULL,
  name VARCHAR(128) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  KEY idx_window_canteen (canteen_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS sample_cabinet (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  canteen_id BIGINT NOT NULL,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(128) NOT NULL,
  location VARCHAR(128),
  min_temp DECIMAL(5,2) NOT NULL DEFAULT 0.00,
  max_temp DECIMAL(5,2) NOT NULL DEFAULT 8.00,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  KEY idx_cabinet_canteen (canteen_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS cabinet_slot (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  cabinet_id BIGINT NOT NULL,
  code VARCHAR(32) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'EMPTY',
  current_sample_code VARCHAR(64),
  UNIQUE KEY uk_cabinet_slot (cabinet_id, code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS dish (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(128) NOT NULL,
  category VARCHAR(64) NOT NULL,
  is_high_risk SMALLINT NOT NULL DEFAULT 0,
  must_sample SMALLINT NOT NULL DEFAULT 1,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS supplier (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(128) NOT NULL,
  contact VARCHAR(64),
  phone VARCHAR(32),
  license_no VARCHAR(128),
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS ingredient (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(128) NOT NULL,
  supplier_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS dish_ingredient (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  dish_id BIGINT NOT NULL,
  ingredient_id BIGINT NOT NULL,
  UNIQUE KEY uk_dish_ingredient (dish_id, ingredient_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS window_dish (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  window_id BIGINT NOT NULL,
  meal_type VARCHAR(32) NOT NULL,
  dish_id BIGINT NOT NULL,
  UNIQUE KEY uk_window_meal_dish (window_id, meal_type, dish_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS recipe (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  canteen_id BIGINT NOT NULL,
  window_id BIGINT NOT NULL,
  recipe_date DATE NOT NULL,
  meal_type VARCHAR(32) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED',
  created_at DATETIME NOT NULL,
  KEY idx_recipe_date (recipe_date, meal_type, canteen_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS recipe_item (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  recipe_id BIGINT NOT NULL,
  dish_id BIGINT NOT NULL,
  expected_qty INT NOT NULL DEFAULT 100,
  UNIQUE KEY uk_recipe_dish (recipe_id, dish_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS sample_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  sample_code VARCHAR(64) NOT NULL UNIQUE,
  canteen_id BIGINT NOT NULL,
  window_id BIGINT NOT NULL,
  recipe_id BIGINT,
  dish_id BIGINT NOT NULL,
  dish_name VARCHAR(128) NOT NULL,
  meal_type VARCHAR(32) NOT NULL,
  meal_date DATE NOT NULL,
  weight_g DECIMAL(8,2) NOT NULL,
  cabinet_id BIGINT NOT NULL,
  slot_id BIGINT NOT NULL,
  sample_by BIGINT NOT NULL,
  sample_by_name VARCHAR(64) NOT NULL,
  sample_at DATETIME NOT NULL,
  expire_at DATETIME NOT NULL,
  photo_url VARCHAR(512),
  photo_watermark VARCHAR(255),
  status VARCHAR(32) NOT NULL DEFAULT 'IN_CABINET',
  destroy_by BIGINT,
  destroy_by_name VARCHAR(64),
  destroy_at DATETIME,
  destroy_photo_url VARCHAR(512),
  is_supplement SMALLINT NOT NULL DEFAULT 0,
  supplement_reason VARCHAR(512),
  approved_by BIGINT,
  approved_by_name VARCHAR(64),
  approved_at DATETIME,
  remark VARCHAR(512),
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  KEY idx_sample_date (meal_date, meal_type, canteen_id),
  KEY idx_sample_status (status, expire_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS temperature_reading (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  cabinet_id BIGINT NOT NULL,
  device_code VARCHAR(64) NOT NULL,
  temperature DECIMAL(5,2) NOT NULL,
  humidity DECIMAL(5,2),
  collected_at DATETIME NOT NULL,
  created_at DATETIME NOT NULL,
  KEY idx_temp_cabinet_time (cabinet_id, collected_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS alert_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  alert_type VARCHAR(32) NOT NULL,
  level VARCHAR(16) NOT NULL DEFAULT 'WARN',
  canteen_id BIGINT NOT NULL,
  cabinet_id BIGINT,
  sample_code VARCHAR(64),
  title VARCHAR(255) NOT NULL,
  content VARCHAR(512),
  status VARCHAR(16) NOT NULL DEFAULT 'OPEN',
  handle_by BIGINT,
  handle_by_name VARCHAR(64),
  handle_note VARCHAR(512),
  handled_at DATETIME,
  created_at DATETIME NOT NULL,
  KEY idx_alert_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS compliance_rule (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  rule_code VARCHAR(64) NOT NULL UNIQUE,
  rule_name VARCHAR(128) NOT NULL,
  rule_value VARCHAR(128) NOT NULL,
  enabled SMALLINT NOT NULL DEFAULT 1,
  description VARCHAR(512)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS sample_audit_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  event_type VARCHAR(64) NOT NULL,
  entity_code VARCHAR(64),
  operator VARCHAR(64) NOT NULL,
  payload VARCHAR(1024) NOT NULL,
  prev_hash VARCHAR(64) NOT NULL,
  curr_hash VARCHAR(64) NOT NULL,
  created_at DATETIME NOT NULL,
  KEY idx_audit_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
