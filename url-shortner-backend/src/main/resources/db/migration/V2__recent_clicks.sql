CREATE INDEX idx_recent_clicks ON click_event (url_mapping_id, clicked_at DESC, id DESC);
