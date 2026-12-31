package in.rahulojha.urlshortner.service;

import in.rahulojha.urlshortner.repository.ClickEventRepository;
import in.rahulojha.urlshortner.repository.UrlRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ClickRecorder {
    private final UrlRepository urls;
    private final ClickEventRepository events;

    @Transactional
    public void record(String shortKey) {
        // The update holds the mapping row lock through the event insert.
        if (urls.incrementClickCount(shortKey) == 1 && events.insertForKey(shortKey) != 1) {
            throw new IllegalStateException("Failed to insert click event");
        }
    }
}
