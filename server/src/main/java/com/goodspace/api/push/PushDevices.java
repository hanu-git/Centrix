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

    /** A phone belongs to whoever signed in on it last. Only each person's most recent phones are kept. */
    @Transactional
    public void register(long userId, String token) {
        jdbc.update("""
                INSERT INTO push_devices (token, user_id, registered_at) VALUES (?, ?, clock_timestamp())
                ON CONFLICT (token) DO UPDATE SET user_id = excluded.user_id, registered_at = excluded.registered_at
                """, token, userId);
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

    List<String> tokensOf(long userId) {
        return jdbc.queryForList("SELECT token FROM push_devices WHERE user_id = ?", String.class, userId);
    }
}
