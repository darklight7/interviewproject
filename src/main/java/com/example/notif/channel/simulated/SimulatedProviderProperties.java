package com.example.notif.channel.simulated;

import java.util.EnumMap;
import java.util.Map;

import com.example.notif.common.Channel;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Behaviour of the simulated providers, under {@code notif.providers.*}.
 *
 * <p>Defaults are quiet — no failures, minimal latency — so tests and a first run behave predictably.
 * The demo script raises the failure rates to make retry and dead-lettering visible.
 */
@ConfigurationProperties(prefix = "notif.providers")
public class SimulatedProviderProperties {

    private ChannelSettings defaults = ChannelSettings.quiet();
    private Map<Channel, ChannelSettings> overrides = new EnumMap<>(Channel.class);

    public ChannelSettings getDefaults() {
        return defaults;
    }

    public void setDefaults(ChannelSettings defaults) {
        this.defaults = defaults == null ? ChannelSettings.quiet() : defaults;
    }

    public Map<Channel, ChannelSettings> getOverrides() {
        return overrides;
    }

    public void setOverrides(Map<Channel, ChannelSettings> overrides) {
        this.overrides = overrides == null ? new EnumMap<>(Channel.class) : overrides;
    }

    public ChannelSettings forChannel(Channel channel) {
        return overrides.getOrDefault(channel, defaults);
    }

    /**
     * @param transientFailureRate probability of a retryable failure, 0.0-1.0
     * @param permanentFailureRate probability of a non-retryable failure
     * @param timeoutRate          probability of an ambiguous timeout, which is what exercises dedupe
     */
    public static class ChannelSettings {

        private long latencyMsMin;
        private long latencyMsMax;
        private double transientFailureRate;
        private double permanentFailureRate;
        private double timeoutRate;

        public static ChannelSettings quiet() {
            ChannelSettings settings = new ChannelSettings();
            settings.latencyMsMin = 0;
            settings.latencyMsMax = 0;
            return settings;
        }

        public long latencyMsMin() {
            return latencyMsMin;
        }

        public void setLatencyMsMin(long latencyMsMin) {
            this.latencyMsMin = latencyMsMin;
        }

        public long latencyMsMax() {
            return latencyMsMax;
        }

        public void setLatencyMsMax(long latencyMsMax) {
            this.latencyMsMax = latencyMsMax;
        }

        public double transientFailureRate() {
            return transientFailureRate;
        }

        public void setTransientFailureRate(double transientFailureRate) {
            this.transientFailureRate = transientFailureRate;
        }

        public double permanentFailureRate() {
            return permanentFailureRate;
        }

        public void setPermanentFailureRate(double permanentFailureRate) {
            this.permanentFailureRate = permanentFailureRate;
        }

        public double timeoutRate() {
            return timeoutRate;
        }

        public void setTimeoutRate(double timeoutRate) {
            this.timeoutRate = timeoutRate;
        }
    }
}
