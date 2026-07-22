package dev.ilkin.ai.mcp_server.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "support_tickets")
@Getter
@Setter
public class SupportTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private CustomerOrder order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id")
    private Product product;

    @Enumerated(EnumType.STRING)
    private Enums.Channel channel;

    private String subject;

    @Column(columnDefinition = "TEXT")
    private String rawMessage;

    private String detectedLanguage;

    @Enumerated(EnumType.STRING)
    private Enums.Intent intent;

    @Enumerated(EnumType.STRING)
    private Enums.Sentiment sentiment;

    @Enumerated(EnumType.STRING)
    private Enums.TicketStatus status;

    @Column(columnDefinition = "TEXT")
    private String resolution;

    @Column(insertable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime resolvedAt;
}