package com.campus.sample;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@MapperScan("com.campus.sample.mapper")
@EnableScheduling
public class SampleManagementApplication {
    public static void main(String[] args) {
        SpringApplication.run(SampleManagementApplication.class, args);
    }
}
