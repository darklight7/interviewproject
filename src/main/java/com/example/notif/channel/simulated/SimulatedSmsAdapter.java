package com.example.notif.channel.simulated;

import java.util.Optional;

import com.example.notif.channel.RenderedMessage;
import com.example.notif.channel.SendResult;
import com.example.notif.common.Channel;

import org.springframework.stereotype.Component;

@Component
public class SimulatedSmsAdapter extends AbstractSimulatedAdapter {

    /**
     * Carriers segment beyond 160 characters. Rather than silently splitting into several billable
     * messages, oversized bodies are rejected permanently so the tenant finds out at authoring time.
     */
    static final int MAX_BODY_LENGTH = 160;

    public SimulatedSmsAdapter(FaultInjector faultInjector) {
        super(faultInjector);
    }

    @Override
    public Channel channel() {
        return Channel.SMS;
    }

    @Override
    protected Optional<SendResult> validate(RenderedMessage message) {
        if (message.address() == null || !message.address().startsWith("+")) {
            return Optional.of(SendResult.permanentFailure(
                    "INVALID_NUMBER", "Not an E.164 phone number", 0));
        }
        if (message.body() != null && message.body().length() > MAX_BODY_LENGTH) {
            return Optional.of(SendResult.permanentFailure("BODY_TOO_LONG",
                    "SMS body is %d characters, maximum is %d"
                            .formatted(message.body().length(), MAX_BODY_LENGTH), 0));
        }
        return Optional.empty();
    }
}
