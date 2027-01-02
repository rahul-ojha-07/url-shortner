-- Existing events predate the stream and retain NULL delivery IDs.
ALTER TABLE click_event ADD COLUMN delivery_id VARCHAR(36),
    ADD UNIQUE INDEX uk_click_delivery (delivery_id);
