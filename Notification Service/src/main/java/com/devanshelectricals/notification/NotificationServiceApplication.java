package com.devanshelectricals.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = {
        "com.devanshelectricals.notification",
        "com.devanshelectricals.common"
})
@EnableDiscoveryClient
@EnableScheduling // failed-notification retry scheduler
public class NotificationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationServiceApplication.class, args);
        System.out.println("Notification Service Started !!!");
    }

}
