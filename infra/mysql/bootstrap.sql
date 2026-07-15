CREATE DATABASE IF NOT EXISTS `storage_pulse`
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'storage_pulse'@'localhost'
  IDENTIFIED BY '__APP_PASSWORD__';
ALTER USER 'storage_pulse'@'localhost'
  IDENTIFIED BY '__APP_PASSWORD__';

CREATE USER IF NOT EXISTS 'storage_pulse'@'127.0.0.1'
  IDENTIFIED BY '__APP_PASSWORD__';
ALTER USER 'storage_pulse'@'127.0.0.1'
  IDENTIFIED BY '__APP_PASSWORD__';

GRANT ALL PRIVILEGES ON `storage_pulse`.* TO 'storage_pulse'@'localhost';
GRANT ALL PRIVILEGES ON `storage_pulse`.* TO 'storage_pulse'@'127.0.0.1';
FLUSH PRIVILEGES;

