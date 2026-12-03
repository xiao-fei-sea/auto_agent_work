package com.office.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 平台启动类。
 *
 * <p>模块化单体架构，扫描 {@code com.office} 下全部模块的组件，
 * 见《02-架构设计》第 7 节。</p>
 */
@SpringBootApplication(scanBasePackages = "com.office")
public class OfficeApplication {

    public static void main(String[] args) {
        SpringApplication.run(OfficeApplication.class, args);
    }
}
