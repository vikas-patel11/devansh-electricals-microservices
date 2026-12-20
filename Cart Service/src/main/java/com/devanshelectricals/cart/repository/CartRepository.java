package com.devanshelectricals.cart.repository;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.cart.model.Cart;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

/**
 * Thin wrapper over Redis — Cart Service has no other persistence layer.
 * Every write refreshes the TTL, so an active cart never expires mid-session
 * but an abandoned one is cleaned up automatically after 30 days.
 */
@Repository
@RequiredArgsConstructor
public class CartRepository {

    private static final Duration TTL = Duration.ofDays(30);

    private final RedisTemplate<String, Cart> redisTemplate;

    public Optional<Cart> find(Long customerId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key(customerId)));
    }

    public void save(Cart cart) {
        redisTemplate.opsForValue().set(key(cart.getCustomerId()), cart, TTL);
    }

    public void delete(Long customerId) {
        redisTemplate.delete(key(customerId));
    }

    private String key(Long customerId) {
        return AppConstants.REDIS_CART_PREFIX + customerId;
    }
}
