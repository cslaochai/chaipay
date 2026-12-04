package com.corridor.risk;

import com.corridor.common.Enums;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "risk_event")
@Getter
@Setter
@NoArgsConstructor
public class RiskEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String merchantNo;

    @Column(length = 40)
    private String intentNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Enums.RiskDecision decision;

    @Column(nullable = false, length = 200)
    private String reason;

    @Column(nullable = false)
    private int score;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
