package com.devanshelectricals.rental.entity;

import com.devanshelectricals.rental.enums.ReminderType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Remembers which scheduled reminders went out, so a re-run of the job never sends one twice. */
@Entity
@Table(name = "rental_reminder_log")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReminderLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** e.g. OVERDUE:invoice:42:2026-12-13 */
    @Column(nullable = false, unique = true, length = 120)
    private String reminderKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReminderType type;

    private Long leaseId;
    private Long invoiceId;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime sentAt;
}
