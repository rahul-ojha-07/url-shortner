ALTER TABLE click_event ADD COLUMN device VARCHAR(12) NOT NULL DEFAULT 'UNKNOWN',
    ADD INDEX idx_click_device (url_mapping_id, device);
