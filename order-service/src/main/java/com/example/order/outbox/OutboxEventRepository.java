package com.example.order.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * FOR UPDATE SKIP LOCKED: servisin birden fazla kopyası (K8s'te 2 replica) aynı anda
     * çalışırken, birinin kilitlediği satırları diğeri atlar. Böylece aynı olay iki
     * pod tarafından eşzamanlı yayınlanmaz. Bu sorgu mutlaka bir transaction içinde
     * çağrılmalıdır; kilit transaction bitene kadar tutulur.
     */
    @Query(value = """
            SELECT * FROM outbox_events
            WHERE published_at IS NULL
            ORDER BY created_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEvent> lockNextBatch(@Param("limit") int limit);
}
