package com.goodspace.api.notification;

public enum DeliveryStatus {
    /** Waiting for its first attempt or for a retry. */
    PENDING,
    /** Claimed by a sender. Claimed again if that sender stops before recording an outcome. */
    SENDING,
    /** Accepted by the mail server. */
    SENT,
    /** Every allowed attempt failed. */
    FAILED,
    /** Never attempted because it was already too old when sending was available. */
    EXPIRED
}
