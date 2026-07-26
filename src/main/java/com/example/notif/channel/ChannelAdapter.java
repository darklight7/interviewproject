package com.example.notif.channel;

import com.example.notif.common.Channel;

/**
 * A provider binding for one channel.
 *
 * <p>Implementations must be thread-safe: the dispatch engine calls them concurrently from a bounded
 * pool per channel. They must never throw for an expected failure — return the appropriate
 * {@link SendResult} instead, so the engine can distinguish retryable from terminal.
 *
 * <p>Implementations must honour {@link RenderedMessage#dedupeKey()}: if the same key is presented
 * twice, the message must be sent at most once. Real providers expose this as an idempotency key; the
 * simulated adapters here keep an in-memory record of keys they have seen.
 */
public interface ChannelAdapter {

    Channel channel();

    SendResult send(RenderedMessage message);
}
