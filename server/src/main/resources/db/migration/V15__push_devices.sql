-- One row per phone that receives push notifications. The token is an address that Firebase gives the app.
CREATE TABLE push_devices (
    token VARCHAR(512) PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    registered_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX push_devices_user_id_idx ON push_devices(user_id);
