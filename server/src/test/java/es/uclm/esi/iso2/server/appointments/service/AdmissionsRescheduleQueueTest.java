package es.uclm.esi.iso2.server.appointments.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AdmissionsRescheduleQueue")
class AdmissionsRescheduleQueueTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

    private static PendingRescheduleRequest request(String id, String appointmentId) {
        return new PendingRescheduleRequest(id, appointmentId, "CLM-1", NOW.plusDays(2), NOW.plusDays(9), "Trip",
                NOW);
    }

    @Test
    @DisplayName("ids are sequential")
    void ids() {
        AdmissionsRescheduleQueue queue = new AdmissionsRescheduleQueue();
        assertEquals("RSR-0001", queue.nextRequestId());
        assertEquals("RSR-0002", queue.nextRequestId());
    }

    @Test
    @DisplayName("requests are served first come, first served")
    void fifo() {
        AdmissionsRescheduleQueue queue = new AdmissionsRescheduleQueue();
        PendingRescheduleRequest first = request("RSR-0001", "APT-0001");
        PendingRescheduleRequest second = request("RSR-0002", "APT-0002");
        queue.submitRequest(first);
        queue.submitRequest(second);

        assertEquals(List.of(first, second), queue.pendingRequests());
        assertEquals(first, queue.findByAppointment("APT-0001").orElseThrow());
        assertTrue(queue.findByAppointment("APT-0009").isEmpty());
        assertEquals(first, queue.takeNext().orElseThrow());
        assertEquals(1, queue.size());
        assertEquals(second, queue.takeNext().orElseThrow());
        assertTrue(queue.takeNext().isEmpty());
        assertEquals(0, queue.size());
    }

    @Test
    @DisplayName("a null request is rejected")
    void nullRequest() {
        assertThrows(NullPointerException.class, () -> new AdmissionsRescheduleQueue().submitRequest(null));
    }

    @Test
    @DisplayName("pending request requires its key fields")
    void recordValidation() {
        assertThrows(NullPointerException.class,
                () -> new PendingRescheduleRequest(null, "A", "C", null, NOW, null, NOW));
        assertThrows(NullPointerException.class,
                () -> new PendingRescheduleRequest("R", null, "C", null, NOW, null, NOW));
        assertThrows(NullPointerException.class,
                () -> new PendingRescheduleRequest("R", "A", null, null, NOW, null, NOW));
        assertThrows(NullPointerException.class,
                () -> new PendingRescheduleRequest("R", "A", "C", null, null, null, NOW));
        assertThrows(NullPointerException.class,
                () -> new PendingRescheduleRequest("R", "A", "C", null, NOW, null, null));
    }
}
