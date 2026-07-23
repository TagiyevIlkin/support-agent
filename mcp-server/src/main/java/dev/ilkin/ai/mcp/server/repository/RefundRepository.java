package dev.ilkin.ai.mcp.server.repository;

import dev.ilkin.ai.mcp.server.domain.Refund;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundRepository extends JpaRepository<Refund, Long> {
}