package com.goodspace.api.push;

import java.util.List;

/**
 * A push notification about a ticket. Publish it as an application event: it is sent once the transaction commits.
 *
 * <p>It shows on lock screens and passes through Google or Apple, so it must not contain personal details or what people wrote.
 */
public record PushMessage(List<Long> userIds, long ticketId, String title, String body) {
}
