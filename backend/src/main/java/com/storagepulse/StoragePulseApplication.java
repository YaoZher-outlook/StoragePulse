package com.storagepulse;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@MapperScan(basePackages = {
        "com.storagepulse.warehouse.mapper",
        "com.storagepulse.dispatch.mapper",
        "com.storagepulse.event.mapper",
        "com.storagepulse.alert.mapper"
})
@SpringBootApplication
public class StoragePulseApplication {
    public static void main(String[] args) {
        SpringApplication.run(StoragePulseApplication.class, args);
    }
}
