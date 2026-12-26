package com.devanshelectricals.rental;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@Disabled("Needs PostgreSQL, Kafka and Eureka running; start the stack to run it")
class RentalServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
