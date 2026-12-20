package com.devanshelectricals.order;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = {
        "com.devanshelectricals.order",
        "com.devanshelectricals.common"
})
@EnableDiscoveryClient
@EnableScheduling // required by OutboxPublisher's @Scheduled poller
public class OrderServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
        System.out.println("Order Service Started!!!");
    }

}
