package com.fredlin.trading.journal;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JournalCodecCompatibilityTest {
    private static final List<String> LINES = List.of(
            "1|D|client%25%7C%3A%3B%0D%0A中😀|-9223372036854775808|9223372036854775807|a3856a72",
            "2|P|A||DEMO||123|5|0|REJECTED|拒绝%7C%0A||GTC|343c9384",
            "3|C|9001||NOT_FOUND|c37de0de",
            "4|M|20|buyer|123|10|MODIFIED|1:2:X%3AY:123:4:20:b%25:1:s%7C:BUY;2:3:X%3AY:123:6:20:b%25:2:q%3B:BUY|6869d091",
            "5|P|A|xyz|DEMO|BUY|123|10|20|FILLED||1:2:X%3AY:123:4:20:b%25:1:s%7C:BUY;2:3:X%3AY:123:6:20:b%25:2:q%3B:BUY|IOC|395263ba",
            "439|D|A|0|0|007b53d4");

    @Test void retainsExactTextIncludingEscapesNullFieldsAndLeadingZeroCrc() {
        for (String line : LINES) {
            assertEquals(line, JournalCodec.encode(JournalCodec.decode(line)));
        }
    }

    @Test void checksumSpansChunksAndFallsBackToUtf8AfterAnAsciiPrefix() {
        for (int size : List.of(503, 504, 505, 512, 1024, 8192, 1)) {
            for (String suffix : List.of("", "中文😀")) {
                String id = "x".repeat(size) + suffix;
                String body = "1|D|" + id + "|0|0";
                CRC32 crc = new CRC32();
                crc.update(body.getBytes(StandardCharsets.UTF_8));
                String expected = body + "|" + "%08x".formatted(crc.getValue());
                assertEquals(expected, JournalCodec.encode(new JournalRecord.Deposit(1, id, 0, 0)));
            }
        }
    }

    @Test void largeSweepDoesNotChangeTheFollowingRecord() {
        var template = (JournalRecord.Place) JournalCodec.decode(LINES.get(4));
        var many = new JournalRecord.Place(1, template.command(), 20, template.status(), null,
                java.util.Collections.nCopies(5000, template.trades().getFirst()));
        assertEquals(many, JournalCodec.decode(JournalCodec.encode(many)));
        assertEquals(LINES.getLast(), JournalCodec.encode(new JournalRecord.Deposit(439, "A", 0, 0)));
    }

    @Test void parallelWritersKeepSeparateScratchState() throws Exception {
        var results = new ArrayList<Future<?>>();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (String line : LINES) {
                results.add(pool.submit(() -> {
                    var record = JournalCodec.decode(line);
                    for (int i = 0; i < 2000; i++) assertEquals(line, JournalCodec.encode(record));
                }));
            }
            for (var result : results) result.get();
        }
    }
}
