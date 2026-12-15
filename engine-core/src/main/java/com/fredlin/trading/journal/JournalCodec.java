package com.fredlin.trading.journal;

import com.fredlin.trading.engine.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.CRC32;

public final class JournalCodec {
    private JournalCodec() {}

    private static final ThreadLocal<Encoder> ENCODER = ThreadLocal.withInitial(Encoder::new);

    public static String encode(JournalRecord record) {
        return ENCODER.get().encode(record);
    }

    /** Each writer owns its scratch state. Only an immutable line escapes. */
    private static final class Encoder {
        private static final int MAX_RETAINED_CHARS = 4096;
        private final StringBuilder line = new StringBuilder(256);
        private final byte[] ascii = new byte[512];
        private final CRC32 checksum = new CRC32();

        String encode(JournalRecord record) {
            line.setLength(0);
            try {
                line.append(record.seq());
                switch (record) {
                    case JournalRecord.Deposit d -> line.append("|D|").append(esc(d.accountId()))
                            .append('|').append(d.cash()).append('|').append(d.position());
                    case JournalRecord.Place p -> {
                        var c = p.command();
                        line.append("|P|").append(esc(c.clientId())).append('|').append(esc(c.clientOrderId()))
                                .append('|').append(esc(c.symbol())).append('|').append(field(c.side()))
                                .append('|').append(c.price()).append('|').append(c.quantity())
                                .append('|').append(p.orderId()).append('|').append(field(p.status()))
                                .append('|').append(esc(p.reason())).append('|');
                        appendTrades(p.trades());
                        line.append('|').append(field(c.timeInForce()));
                    }
                    case JournalRecord.Cancel c -> line.append("|C|").append(c.orderId())
                            .append('|').append(esc(c.clientId())).append('|').append(field(c.status()));
                    case JournalRecord.Modify m -> {
                        line.append("|M|").append(m.orderId()).append('|').append(esc(m.clientId()))
                                .append('|').append(m.newPrice()).append('|').append(m.newQuantity())
                                .append('|').append(field(m.status())).append('|');
                        appendTrades(m.trades());
                    }
                }
                int value = bodyCrc();
                line.append('|');
                for (int shift = 28; shift >= 0; shift -= 4) {
                    line.append(Character.forDigit((value >>> shift) & 15, 16));
                }
                return line.toString();
            } finally {
                // A single large sweep must not pin its full buffer on a long-lived worker.
                if (line.capacity() > MAX_RETAINED_CHARS) ENCODER.remove();
            }
        }

        private static String field(Enum<?> value) {
            return value == null ? "" : value.toString();
        }

        private void appendTrades(List<Trade> trades) {
            for (int i = 0; i < trades.size(); i++) {
                if (i != 0) line.append(';');
                var t = trades.get(i);
                line.append(t.tradeId()).append(':').append(t.sequence()).append(':').append(esc(t.symbol()))
                        .append(':').append(t.price()).append(':').append(t.quantity()).append(':').append(t.buyOrderId())
                        .append(':').append(esc(t.buyClientId())).append(':').append(t.sellOrderId())
                        .append(':').append(esc(t.sellClientId())).append(':').append(field(t.takerSide()));
            }
        }

        private int bodyCrc() {
            checksum.reset();
            // ASCII is byte-identical to UTF-8. Preserve JDK encoding semantics for all other text.
            int used = 0;
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                if (ch > 127) {
                    checksum.reset();
                    checksum.update(line.toString().getBytes(StandardCharsets.UTF_8));
                    return (int) checksum.getValue();
                }
                ascii[used++] = (byte) ch;
                if (used == ascii.length) {
                    checksum.update(ascii, 0, used);
                    used = 0;
                }
            }
            checksum.update(ascii, 0, used);
            return (int) checksum.getValue();
        }
    }

    public static JournalRecord decode(String line) {
        int split = line.lastIndexOf('|');
        if (split < 0) throw new JournalCorruptedException("日志缺少 CRC32");
        String body = line.substring(0, split);
        if (!crc(body).equals(line.substring(split + 1))) throw new JournalCorruptedException("日志 CRC32 不匹配");
        String[] f = body.split("\\|", -1);
        try {
            long seq = num(f[0]);
            return switch (f[1]) {
                case "D" -> {
                    require(f, 5, 5);
                    yield new JournalRecord.Deposit(seq, unesc(f[2]), num(f[3]), num(f[4]));
                }
                case "P" -> {
                    require(f, 12, 13);
                    var cmd = new NewOrder(unesc(f[2]), unesc(f[4]),
                            f[5].isEmpty() ? null : Side.valueOf(f[5]), num(f[6]), num(f[7]), unesc(f[3]),
                            f.length == 12 ? TimeInForce.GTC : TimeInForce.valueOf(f[12]));
                    yield new JournalRecord.Place(seq, cmd, num(f[8]), OrderStatus.valueOf(f[9]), unesc(f[10]), parseTrades(f[11]));
                }
                case "C" -> {
                    require(f, 5, 5);
                    yield new JournalRecord.Cancel(seq, num(f[2]), unesc(f[3]), CancelStatus.valueOf(f[4]));
                }
                case "M" -> {
                    require(f, 8, 8);
                    yield new JournalRecord.Modify(seq, num(f[2]), unesc(f[3]), num(f[4]), num(f[5]),
                            ModifyStatus.valueOf(f[6]), parseTrades(f[7]));
                }
                default -> throw new IllegalArgumentException("未知记录类型");
            };
        } catch (IllegalArgumentException | IndexOutOfBoundsException ex) {
            throw new JournalCorruptedException("日志字段不合法", ex);
        }
    }
    private static void require(String[] f, int min, int max) {
        if (f.length < min || f.length > max) throw new IllegalArgumentException("日志字段数量不符");
    }
    private static List<Trade> parseTrades(String value) {
        if (value.isEmpty()) return List.of();
        var result = new ArrayList<Trade>();
        for (String text : value.split(";", -1)) {
            String[] f = text.split(":", -1);
            require(f, 10, 10);
            result.add(new Trade(num(f[0]), num(f[1]), unesc(f[2]), num(f[3]), num(f[4]), num(f[5]),
                    unesc(f[6]), num(f[7]), unesc(f[8]), Side.valueOf(f[9])));
        }
        return result;
    }
    private static long num(String s) { return Long.parseLong(s); }
    private static final HexFormat HEX = HexFormat.of();
    private static String crc(String s) {
        var crc = new CRC32();
        crc.update(s.getBytes(StandardCharsets.UTF_8));
        return HEX.toHexDigits((int) crc.getValue());
    }
    static String esc(String s) {
        if (s == null) return "";
        return s.replace("%", "%25").replace("|", "%7C").replace(":", "%3A")
                .replace(";", "%3B").replace("\n", "%0A").replace("\r", "%0D");
    }
    static String unesc(String s) {
        if (s.isEmpty()) return null;
        return s.replace("%7C", "|").replace("%3A", ":").replace("%3B", ";")
                .replace("%0A", "\n").replace("%0D", "\r").replace("%25", "%");
    }
}
