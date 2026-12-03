package com.example.LoyaltyBot.entity.client;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "client_bonus_balances")
public class ClientBonusBalances {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, name = "client_id")
    private Long clientId;
    @Builder.Default
    @Column(precision = 19, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;
    @Builder.Default
    private BigDecimal bonusRate = new BigDecimal("10");

    public ClientBonusBalances(Long clientId) {
        this.clientId = clientId;
        this.amount = BigDecimal.ZERO;
        this.bonusRate = new BigDecimal("10");
    }
}

