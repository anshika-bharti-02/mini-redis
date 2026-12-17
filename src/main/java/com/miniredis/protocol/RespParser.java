package com.miniredis.protocol;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Incremental RESP request parser.
 * Usage: feed(bytes) whenever data arrives, then call next() until it returns null.
 * next() returns null when the buffered data does not yet contain a full command.
 */
public class RespParser {
    private static final int MAX_BULK_LEN = 512 * 1024 * 1024; // 512 MB, same as Redis
    private static final int MAX_ARRAY_LEN = 1024 * 1024;
    private static final int MAX_INLINE_LEN = 64 * 1024;

    private byte[] buf = new byte[4096];
    private int start = 0; // first unconsumed byte
    private int end = 0;   // one past the last valid byte

    /** Append newly received bytes to the internal buffer. */
    public void feed(byte[] data, int len) {
        if (start > 0) { // compact: move unconsumed bytes to the front
            System.arraycopy(buf, start, buf, 0, end - start);
            end -= start;
            start = 0;
        }
        if (end + len > buf.length) {
            buf = Arrays.copyOf(buf, Math.max(buf.length * 2, end + len));
        }
        System.arraycopy(data, 0, buf, end, len);
        end += len;
    }

    /**
     * @return the next complete command as a list of arguments, an empty list for a blank
     *         line, or null if more bytes are needed.
     */
    public List<String> next() throws ProtocolException {
        if (start == end) return null;
        return buf[start] == '*' ? parseArray() : parseInline();
    }

    private List<String> parseArray() throws ProtocolException {
        int pos = start;
        int lineEnd = findCrlf(pos);
        if (lineEnd < 0) return null;

        int count = parseInt(pos + 1, lineEnd);
        pos = lineEnd + 2;

        if (count < 0) { // null array: treat as blank
            start = pos;
            return new ArrayList<>();
        }
        if (count > MAX_ARRAY_LEN) throw new ProtocolException("invalid multibulk length");

        List<String> args = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (pos >= end) return null;
            if (buf[pos] != '$') {
                throw new ProtocolException("expected '$', got '" + (char) buf[pos] + "'");
            }
            lineEnd = findCrlf(pos);
            if (lineEnd < 0) return null;

            int len = parseInt(pos + 1, lineEnd);
            if (len < 0 || len > MAX_BULK_LEN) throw new ProtocolException("invalid bulk length");
            pos = lineEnd + 2;

            if (pos + len + 2 > end) return null; // payload + CRLF not fully arrived

            args.add(new String(buf, pos, len, StandardCharsets.UTF_8));
            pos += len;
            if (buf[pos] != '\r' || buf[pos + 1] != '\n') {
                throw new ProtocolException("bulk string not terminated by CRLF");
            }
            pos += 2;
        }
        start = pos; // only consume once the WHOLE command is available
        return args;
    }

    private List<String> parseInline() throws ProtocolException {
        int lineEnd = findCrlf(start);
        if (lineEnd < 0) {
            if (end - start > MAX_INLINE_LEN) throw new ProtocolException("inline request too long");
            return null;
        }
        String line = new String(buf, start, lineEnd - start, StandardCharsets.UTF_8).trim();
        start = lineEnd + 2;
        List<String> args = new ArrayList<>();
        if (!line.isEmpty()) args.addAll(Arrays.asList(line.split("\\s+")));
        return args;
    }

    private int findCrlf(int from) {
        for (int i = from; i + 1 < end; i++) {
            if (buf[i] == '\r' && buf[i + 1] == '\n') return i;
        }
        return -1;
    }

    private int parseInt(int from, int to) throws ProtocolException {
        try {
            return Integer.parseInt(new String(buf, from, to - from, StandardCharsets.US_ASCII));
        } catch (NumberFormatException e) {
            throw new ProtocolException("invalid integer in protocol");
        }
    }
}
