package com.example.notif.channel.simulated;

import java.util.Optional;

import com.example.notif.channel.RenderedMessage;
import com.example.notif.channel.SendResult;
import com.example.notif.common.Channel;

import org.springframework.stereotype.Component;

@Component
public class SimulatedEmailAdapter extends AbstractSimulatedAdapter {

    public SimulatedEmailAdapter(FaultInjector faultInjector) {
        super(faultInjector);
    }

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    @Override
    protected Optional<SendResult> validate(RenderedMessage message) {
        if (message.address() == null || !message.address().contains("@")) {
            return Optional.of(SendResult.permanentFailure(
                    "INVALID_ADDRESS", "Not a valid email address", 0));
        }
        if (message.subject() == null || message.subject().isBlank()) {
            return Optional.of(SendResult.permanentFailure(
                    "MISSING_SUBJECT", "Email requires a subject", 0));
        }
        return Optional.empty();
    }
}
