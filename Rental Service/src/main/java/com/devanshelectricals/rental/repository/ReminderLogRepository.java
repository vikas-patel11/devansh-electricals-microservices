package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.ReminderLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReminderLogRepository extends JpaRepository<ReminderLog, Long> {

    boolean existsByReminderKey(String reminderKey);
}
