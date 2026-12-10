-- 库：chaipay    与 HIS 同实例、独立 schema
-- 说明：空库先执行本文件，再按 01→14、20→34 顺序执行各领域建表脚本，最后按 01→04 顺序跑 02-铺底基础数据。

CREATE DATABASE IF NOT EXISTS `chaipay`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `chaipay`;
