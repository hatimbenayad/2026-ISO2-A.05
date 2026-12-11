package es.uclm.esi.iso2.server.appointments.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AdmissionsQueueBoundary of the CU03 analysis: the reschedule requests that patients submit wait here, first come
 * first served, for administrative approval (CU21). Nothing is reassigned until staff take a request.
 */
public class AdmissionsRescheduleQueue {
    private final ConcurrentLinkedQueue<PendingRescheduleRequest> pending = new ConcurrentLinkedQueue<>();
    private final AtomicInteger sequence = new AtomicInteger();

    /** A new request id, {@code RSR-0001}, {@code RSR-0002}, ... */
    public String nextRequestId() {
        return String.format("RSR-%04d", sequence.incrementAndGet());
    }

    /** CU03 step 5: places the request at the end of the queue. */
    public void submitRequest(PendingRescheduleRequest request) {
        pending.add(Objects.requireNonNull(request, "request"));
    }

    /** The requests still waiting, oldest first. */
    public List<PendingRescheduleRequest> pendingRequests() {
        return List.copyOf(pending);
    }

    /** The waiting request for that appointment, if there is one. */
    public Optional<PendingRescheduleRequest> findByAppointment(String appointmentId) {
        return pending.stream().filter(request -> request.appointmentId().equals(appointmentId)).findFirst();
    }

    /**
     * Takes the oldest request out of the queue so Admissions can process it (CU21). Empty when nothing is waiting.
     */
    public Optional<PendingRescheduleRequest> takeNext() {
        return Optional.ofNullable(pending.poll());
    }

    public int size() {
        return pending.size();
    }
}
