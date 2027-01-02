package in.rahulojha.urlshortner.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DeviceTypeTest {
    @Test
    void classifiesClientHintsWithoutCountingBotsAsPhones() {
        assertEquals(DeviceType.MOBILE, DeviceType.parse("Mozilla/5.0 (Linux; Android 13) Mobile Safari"));
        assertEquals(DeviceType.TABLET, DeviceType.parse("Mozilla/5.0 (iPad) Mobile"));
        assertEquals(DeviceType.TABLET, DeviceType.parse("Mozilla/5.0 (Linux; Android 12) Safari"));
        assertEquals(DeviceType.DESKTOP, DeviceType.parse("Mozilla/5.0 (Windows NT 10.0; Win64)"));
        assertEquals(DeviceType.UNKNOWN, DeviceType.parse("Googlebot Mobile"));
        assertEquals(DeviceType.UNKNOWN, DeviceType.parse(null));
    }
}
