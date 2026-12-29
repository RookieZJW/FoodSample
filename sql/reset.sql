-- 重置本地演示库：删除并重建 food_sample 数据库
-- 执行方式（任选其一）：
--   1) mysql -u root -p < sql/reset.sql
--   2) Navicat / DataGrip 中打开本文件执行（使用 root 或 food_sample 账号）
-- 执行后重启后端：应用会自动重新建表（sql/schema.sql）并在空库时导入种子数据（sql/data.sql）
DROP DATABASE IF EXISTS food_sample;
CREATE DATABASE food_sample DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
