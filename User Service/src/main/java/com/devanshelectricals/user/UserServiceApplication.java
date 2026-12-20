package com.devanshelectricals.user;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication(scanBasePackages = {
        "com.devanshelectricals.user",
        "com.devanshelectricals.common"
})
@EnableAsync   // ← required for @Async email sending (non-blocking)
public class UserServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
        System.out.println("User Service Started!!!");
    }
}
