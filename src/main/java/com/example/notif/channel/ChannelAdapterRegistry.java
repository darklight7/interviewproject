package com.example.notif.channel;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.example.notif.common.Channel;

import org.springframework.stereotype.Component;

/**
 * Resolves the adapter for a channel.
 *
 * <p>Fails at startup if a channel has no adapter, rather than at dispatch time on a customer's
 * message.
 */
@Component
public class ChannelAdapterRegistry {

    private final Map<Channel, ChannelAdapter> adapters = new EnumMap<>(Channel.class);

    public ChannelAdapterRegistry(List<ChannelAdapter> discovered) {
        for (ChannelAdapter adapter : discovered) {
            ChannelAdapter previous = adapters.put(adapter.channel(), adapter);
            if (previous != null) {
                throw new IllegalStateException(
                        "Two adapters registered for channel %s: %s and %s".formatted(
                                adapter.channel(), previous.getClass().getSimpleName(),
                                adapter.getClass().getSimpleName()));
            }
        }

        for (Channel channel : Channel.values()) {
            if (!adapters.containsKey(channel)) {
                throw new IllegalStateException("No ChannelAdapter registered for " + channel);
            }
        }
    }

    public ChannelAdapter get(Channel channel) {
        return adapters.get(channel);
    }
}
