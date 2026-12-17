package com.miniredis.protocol;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class RespParserTest {

    private void feed(RespParser p, String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        p.feed(b, b.length);
    }

    @Test
    void parsesSimpleCommand() throws Exception {
        RespParser p = new RespParser();
        feed(p, "*3\r\n$3\r\nSET\r\n$1\r\na\r\n$1\r\nb\r\n");
        assertEquals(List.of("SET", "a", "b"), p.next());
        assertNull(p.next());
    }

    @Test
    void handlesPartialDataByteByByte() throws Exception {
        String full = "*2\r\n$3\r\nGET\r\n$3\r\nkey\r\n";
        RespParser p = new RespParser();
        for (int i = 0; i < full.length() - 1; i++) {
            feed(p, String.valueOf(full.charAt(i)));
            assertNull(p.next(), "should be incomplete at byte " + i);
        }
        feed(p, String.valueOf(full.charAt(full.length() - 1)));
        assertEquals(List.of("GET", "key"), p.next());
    }

    @Test
    void handlesPipelinedCommands() throws Exception {
        RespParser p = new RespParser();
        feed(p, "*1\r\n$4\r\nPING\r\n*2\r\n$3\r\nGET\r\n$1\r\nx\r\n");
        assertEquals(List.of("PING"), p.next());
        assertEquals(List.of("GET", "x"), p.next());
        assertNull(p.next());
    }

    @Test
    void parsesInlineCommands() throws Exception {
        RespParser p = new RespParser();
        feed(p, "SET  name   Aman\r\n");
        assertEquals(List.of("SET", "name", "Aman"), p.next());
    }

    @Test
    void parsesValueContainingCrlf() throws Exception {
        RespParser p = new RespParser();
        feed(p, "*2\r\n$3\r\nGET\r\n$4\r\na\r\nb\r\n"); // bulk contains \r\n inside
        assertEquals(List.of("GET", "a\r\nb"), p.next());
    }

    @Test
    void rejectsBadProtocol() {
        RespParser p = new RespParser();
        feed(p, "*1\r\n:5\r\n");
        assertThrows(ProtocolException.class, p::next);
    }
}
