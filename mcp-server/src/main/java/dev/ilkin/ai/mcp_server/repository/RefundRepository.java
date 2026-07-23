package dev.ilkin.ai.mcp_server.repository;

import dev.ilkin.ai.mcp_server.domain.Refund;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundRepository extends JpaRepository<Refund, Long> {
}