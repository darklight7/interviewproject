package com.example.notif.channel.simulated;

import java.util.Optional;

import com.example.notif.channel.RenderedMessage;
import com.example.notif.channel.SendResult;
import com.example.notif.common.Channel;

import org.springframework.stereotype.Component;

@Component
public class SimulatedPushAdapter extends AbstractSimulatedAdapter {

    public SimulatedPushAdapter(FaultInjector faultInjector) {
        super(faultInjector);
    }

    @Override
    public Channel channel() {
        return Channel.PUSH;
    }

    @Override
    protected Optional<SendResult> validate(RenderedMessage message) {
        if (message.address() == null || message.address().isBlank()) {
            return Optional.of(SendResult.permanentFailure(
                    "NO_DEVICE_TOKEN", "Push requires a device token", 0));
        }
        return Optional.empty();
    }
}
