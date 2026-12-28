package com.goodspace.api.push;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** The phones that receive each person's push notifications. */
@Repository
public class PushDevices {
    private static final int MAX_PER_USER = 10;

    private final JdbcTemplate jdbc;

    PushDevices(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * A phone belongs to whoever signed in on it last. Only each person's most recent phones are kept. A phone
     * already known to use Apple's sandbox stays there, because the app can't tell which Apple server it needs.
     */
    @Transactional
    public void register(long userId, String token, PushService service) {
        jdbc.update("""
                INSERT INTO push_devices (token, user_id, service, registered_at) VALUES (?, ?, ?, clock_timestamp())
                ON CONFLICT (token) DO UPDATE SET user_id = excluded.user_id, registered_at = excluded.registered_at,
                    service = CASE WHEN push_devices.service = 'APNS_SANDBOX' AND excluded.service = 'APNS'
                        THEN push_devices.service ELSE excluded.service END
                """, token, userId, service.name());
        jdbc.update("""
                DELETE FROM push_devices WHERE user_id = ? AND token NOT IN (
                    SELECT token FROM push_devices WHERE user_id = ? ORDER BY registered_at DESC LIMIT ?)
                """, userId, userId, MAX_PER_USER);
    }

    public void remove(long userId, String token) {
        jdbc.update("DELETE FROM push_devices WHERE token = ? AND user_id = ?", token, userId);
    }

    public void removeAll(long userId) {
        jdbc.update("DELETE FROM push_devices WHERE user_id = ?", userId);
    }

    void removeUnreachable(String token) {
        jdbc.update("DELETE FROM push_devices WHERE token = ?", token);
    }

    /** Records that Apple delivers to this phone through its development server. */
    void moveToSandbox(String token) {
        jdbc.update("UPDATE push_devices SET service = ? WHERE token = ?", PushService.APNS_SANDBOX.name(), token);
    }

    List<PushDevice> devicesOf(long userId) {
        return jdbc.query("SELECT token, service FROM push_devices WHERE user_id = ?",
                (row, number) -> new PushDevice(row.getString("token"), PushService.valueOf(row.getString("service"))),
                userId);
    }

    List<String> tokensOf(long userId) {
        return devicesOf(userId).stream().map(PushDevice::token).toList();
    }

    record PushDevice(String token, PushService service) {
    }
}
