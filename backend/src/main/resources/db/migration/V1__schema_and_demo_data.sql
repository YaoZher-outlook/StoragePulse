CREATE TABLE sys_user (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(64) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  role VARCHAR(32) NOT NULL DEFAULT 'ADMIN',
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE warehouse_station (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL,
  station_type VARCHAR(32) NOT NULL,
  grid_x INT NOT NULL,
  grid_y INT NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE shelf (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL,
  zone_code VARCHAR(16) NOT NULL,
  grid_x INT NOT NULL,
  grid_y INT NOT NULL,
  capacity INT NOT NULL DEFAULT 100,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE sku (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(120) NOT NULL,
  category VARCHAR(64) NOT NULL,
  unit VARCHAR(16) NOT NULL DEFAULT '件',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE inventory (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  shelf_id BIGINT NOT NULL,
  sku_id BIGINT NOT NULL,
  quantity INT NOT NULL DEFAULT 0,
  reserved_quantity INT NOT NULL DEFAULT 0,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_inventory_shelf_sku (shelf_id, sku_id),
  CONSTRAINT fk_inventory_shelf FOREIGN KEY (shelf_id) REFERENCES shelf(id),
  CONSTRAINT fk_inventory_sku FOREIGN KEY (sku_id) REFERENCES sku(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE agv (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'IDLE',
  grid_x INT NOT NULL,
  grid_y INT NOT NULL,
  battery_level INT NOT NULL DEFAULT 100,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  KEY idx_agv_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE dispatch_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_no VARCHAR(40) NOT NULL UNIQUE,
  shelf_id BIGINT NOT NULL,
  station_id BIGINT NOT NULL,
  sku_id BIGINT NULL,
  quantity INT NOT NULL,
  priority INT NOT NULL DEFAULT 5,
  status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
  assigned_agv_id BIGINT NULL,
  route_json JSON NULL,
  trace_id VARCHAR(64) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  assigned_at DATETIME(3) NULL,
  started_at DATETIME(3) NULL,
  completed_at DATETIME(3) NULL,
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  KEY idx_task_status_created (status, created_at),
  KEY idx_task_agv_status (assigned_agv_id, status),
  CONSTRAINT fk_task_shelf FOREIGN KEY (shelf_id) REFERENCES shelf(id),
  CONSTRAINT fk_task_station FOREIGN KEY (station_id) REFERENCES warehouse_station(id),
  CONSTRAINT fk_task_sku FOREIGN KEY (sku_id) REFERENCES sku(id),
  CONSTRAINT fk_task_agv FOREIGN KEY (assigned_agv_id) REFERENCES agv(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE task_event (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id BIGINT NOT NULL,
  event_type VARCHAR(64) NOT NULL,
  detail_json JSON NULL,
  trace_id VARCHAR(64) NOT NULL,
  occurred_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_task_event_task_time (task_id, occurred_at),
  CONSTRAINT fk_task_event_task FOREIGN KEY (task_id) REFERENCES dispatch_task(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE alert (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  agv_id BIGINT NULL,
  task_id BIGINT NULL,
  alert_type VARCHAR(64) NOT NULL,
  severity VARCHAR(16) NOT NULL,
  message VARCHAR(255) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'OPEN',
  trace_id VARCHAR(64) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  resolved_at DATETIME(3) NULL,
  KEY idx_alert_status_time (status, created_at),
  CONSTRAINT fk_alert_agv FOREIGN KEY (agv_id) REFERENCES agv(id),
  CONSTRAINT fk_alert_task FOREIGN KEY (task_id) REFERENCES dispatch_task(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE outbox_event (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  event_id VARCHAR(36) NOT NULL UNIQUE,
  topic VARCHAR(128) NOT NULL,
  event_key VARCHAR(64) NOT NULL,
  event_type VARCHAR(64) NOT NULL,
  payload_json JSON NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  attempts INT NOT NULL DEFAULT 0,
  next_attempt_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  published_at DATETIME(3) NULL,
  KEY idx_outbox_poll (status, next_attempt_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE processed_event (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  consumer_group VARCHAR(100) NOT NULL,
  event_id VARCHAR(36) NOT NULL,
  processed_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_processed_group_event (consumer_group, event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO sys_user(username, password_hash, role) VALUES
('admin', '{bcrypt}$2a$12$8nmQpvhmyXr3zY/kXgAZ3.5i7irWGGB0fY2EREG2Snl01W1f/nXS2', 'ADMIN');

INSERT INTO warehouse_station(code, name, station_type, grid_x, grid_y) VALUES
('ST-IN-01', '智能入库工作站', 'INBOUND', 1, 18),
('ST-OUT-01', '高速出库工作站', 'OUTBOUND', 30, 18);

INSERT INTO shelf(code, name, zone_code, grid_x, grid_y, capacity) VALUES
('A-01','A区货架01','A',6,3,120),('A-02','A区货架02','A',10,3,120),('A-03','A区货架03','A',14,3,120),('A-04','A区货架04','A',18,3,120),
('A-05','A区货架05','A',6,6,120),('A-06','A区货架06','A',10,6,120),('A-07','A区货架07','A',14,6,120),('A-08','A区货架08','A',18,6,120),
('B-01','B区货架01','B',6,9,100),('B-02','B区货架02','B',10,9,100),('B-03','B区货架03','B',14,9,100),('B-04','B区货架04','B',18,9,100),
('B-05','B区货架05','B',6,12,100),('B-06','B区货架06','B',10,12,100),('B-07','B区货架07','B',14,12,100),('B-08','B区货架08','B',18,12,100),
('C-01','C区货架01','C',6,15,80),('C-02','C区货架02','C',10,15,80),('C-03','C区货架03','C',14,15,80),('C-04','C区货架04','C',18,15,80),
('C-05','C区货架05','C',6,18,80),('C-06','C区货架06','C',10,18,80),('C-07','C区货架07','C',14,18,80),('C-08','C区货架08','C',18,18,80);

INSERT INTO sku(code, name, category) VALUES
('SKU-001','机械键盘','数码'),('SKU-002','无线鼠标','数码'),('SKU-003','显示器支架','数码'),('SKU-004','Type-C扩展坞','数码'),('SKU-005','降噪耳机','数码'),
('SKU-006','工业扫码枪','设备'),('SKU-007','标签打印纸','耗材'),('SKU-008','周转箱','耗材'),('SKU-009','防静电手套','耗材'),('SKU-010','封箱胶带','耗材'),
('SKU-011','控制器模块','工业'),('SKU-012','光电传感器','工业'),('SKU-013','步进电机','工业'),('SKU-014','电源适配器','工业'),('SKU-015','急停按钮','工业'),
('SKU-016','温湿度探头','物联'),('SKU-017','RFID标签','物联'),('SKU-018','LoRa网关','物联'),('SKU-019','烟雾传感器','物联'),('SKU-020','边缘计算盒','物联'),
('SKU-021','安全头盔','安防'),('SKU-022','反光背心','安防'),('SKU-023','灭火器','安防'),('SKU-024','应急照明灯','安防'),('SKU-025','门禁读卡器','安防'),
('SKU-026','滚筒组件','物流'),('SKU-027','同步带','物流'),('SKU-028','万向轮','物流'),('SKU-029','托盘定位器','物流'),('SKU-030','称重模块','物流');

INSERT INTO inventory(shelf_id, sku_id, quantity, reserved_quantity) VALUES
(1,1,72,0),(2,2,81,0),(3,3,45,0),(4,4,68,0),(5,5,57,0),(6,6,38,0),(7,7,90,0),(8,8,42,0),
(9,9,66,0),(10,10,76,0),(11,11,33,0),(12,12,55,0),(13,13,61,0),(14,14,27,0),(15,15,49,0),(16,16,71,0),
(17,17,35,0),(18,18,58,0),(19,19,64,0),(20,20,29,0),(21,21,47,0),(22,22,52,0),(23,23,41,0),(24,24,36,0),
(1,25,24,0),(5,26,31,0),(9,27,43,0),(13,28,26,0),(17,29,39,0),(21,30,22,0);

INSERT INTO agv(code, name, status, grid_x, grid_y, battery_level) VALUES
('AGV-01','脉冲一号','IDLE',1,2,98),('AGV-02','脉冲二号','IDLE',1,4,92),('AGV-03','脉冲三号','IDLE',1,6,87),
('AGV-04','脉冲四号','IDLE',1,8,81),('AGV-05','脉冲五号','IDLE',1,10,76);
