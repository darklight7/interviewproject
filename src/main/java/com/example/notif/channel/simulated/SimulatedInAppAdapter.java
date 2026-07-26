package com.example.notif.channel.simulated;

import java.time.Clock;
import java.util.UUID;

import com.example.notif.channel.RenderedMessage;
import com.example.notif.common.Channel;
import com.example.notif.inapp.InAppMessage;
import com.example.notif.inapp.InAppMessageRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The in-app channel.
 *
 * <p>Only partly simulated: there is no external provider to stand in for, so a successful "send" really
 * does write the message to the recipient's inbox. Fault injection still applies, so in-app exercises
 * the same retry paths as the others.
 */
@Component
public class SimulatedInAppAdapter extends AbstractSimulatedAdapter {

    private final InAppMessageRepository repository;
    private final Clock clock;

    public SimulatedInAppAdapter(FaultInjector faultInjector, InAppMessageRepository repository,
                                 Clock clock) {
        super(faultInjector);
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public Channel channel() {
        return Channel.IN_APP;
    }

    /**
     * Writes in its own transaction: the dispatch worker records the attempt separately, and the inbox
     * message must not vanish if that bookkeeping is later rolled back.
     */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void onDelivered(RenderedMessage message) {
        try {
            repository.save(new InAppMessage(UUID.randomUUID(), message.tenantId(),
                    message.recipientId(), message.deliveryId(), message.subject(), message.body(),
                    clock.instant()));
        } catch (DataIntegrityViolationException ex) {
            // The unique constraint on delivery_id is a second line of defence behind the dedupe set:
            // if a redelivery ever slips past it, the inbox still shows the message once.
            if (repository.findByDeliveryId(message.deliveryId()).isEmpty()) {
                throw ex;
            }
        }
    }
}
