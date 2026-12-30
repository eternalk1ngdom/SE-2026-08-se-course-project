package com.silveragent;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 面向银发群体的复诊事项协同办理智能体 - 后端启动类
 */
@SpringBootApplication
@MapperScan("com.silveragent.**.mapper")
public class SilverFollowupApplication {

    public static void main(String[] args) {
        SpringApplication.run(SilverFollowupApplication.class, args);
    }
}
