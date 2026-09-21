package com.schoolmanagement.communication.dto;

import com.schoolmanagement.communication.DeliveryChannel;

import java.util.List;

/**
 * Which delivery channels are actually working (NOT-5).
 *
 * <p>Exists so the UI can say "in-app only" from what the server reports
 * rather than from a hard-coded string in a React component. When an email
 * adapter is registered, the banner changes by itself -- and, just as
 * important, cannot fail to change.
 *
 * @param channels   every channel the system models, with its current state
 * @param inAppOnly  true while nothing but the inbox can deliver
 */
public record ChannelStatusResponse(List<Channel> channels, boolean inAppOnly) {

    /**
     * @param channel   which one
     * @param available whether it can deliver right now
     * @param detail    what a school should understand from that
     */
    public record Channel(DeliveryChannel channel, boolean available, String detail) {
    }
}
