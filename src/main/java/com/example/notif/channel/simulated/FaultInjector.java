package com.example.notif.channel.simulated;

import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;

import com.example.notif.channel.SendOutcome;
import com.example.notif.common.Channel;

import org.springframework.stereotype.Component;

/**
 * Decides what a simulated provider call does.
 *
 * <p>Two modes, and the distinction matters:
 * <ul>
 *   <li><b>Scripted</b> — a queue of outcomes per channel, consumed in order. Tests use this so
 *       "fails twice then succeeds" is exactly that, every run. A probabilistic test of retry logic is
 *       a flaky test.</li>
 *   <li><b>Probabilistic</b> — configured failure rates, used when nothing is scripted. This is what
 *       makes the demo run look like a real provider with a bad afternoon.</li>
 * </ul>
 */
@Component
public class FaultInjector {

    private final SimulatedProviderProperties properties;
    private final Map<Channel, Queue<SendOutcome>> scripted = new ConcurrentHashMap<>();

    public FaultInjector(SimulatedProviderProperties properties) {
        this.properties = properties;
    }

    /** Queues outcomes for a channel, consumed in order before falling back to probabilistic mode. */
    public void script(Channel channel, SendOutcome... outcomes) {
        Queue<SendOutcome> queue = scripted.computeIfAbsent(channel, c -> new ConcurrentLinkedQueue<>());
        queue.addAll(java.util.List.of(outcomes));
    }

    /** Clears all scripted outcomes. Tests call this between cases so scripts never leak. */
    public void reset() {
        scripted.clear();
    }

    public SendOutcome nextOutcome(Channel channel) {
        Queue<SendOutcome> queue = scripted.get(channel);
        if (queue != null) {
            SendOutcome scriptedOutcome = queue.poll();
            if (scriptedOutcome != null) {
                return scriptedOutcome;
            }
        }

        SimulatedProviderProperties.ChannelSettings settings = properties.forChannel(channel);
        double roll = ThreadLocalRandom.current().nextDouble();

        if (roll < settings.permanentFailureRate()) {
            return SendOutcome.PERMANENT_FAILURE;
        }
        if (roll < settings.permanentFailureRate() + settings.transientFailureRate()) {
            return SendOutcome.TRANSIENT_FAILURE;
        }
        if (roll < settings.permanentFailureRate() + settings.transientFailureRate()
                + settings.timeoutRate()) {
            return SendOutcome.TIMEOUT;
        }
        return SendOutcome.SUCCESS;
    }

    /** Simulated provider latency, in milliseconds. */
    public long nextLatencyMs(Channel channel) {
        SimulatedProviderProperties.ChannelSettings settings = properties.forChannel(channel);
        if (settings.latencyMsMax() <= settings.latencyMsMin()) {
            return settings.latencyMsMin();
        }
        return ThreadLocalRandom.current()
                .nextLong(settings.latencyMsMin(), settings.latencyMsMax() + 1);
    }
}
