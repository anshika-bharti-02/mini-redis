
package com.miniredis;

import com.miniredis.server.Server;
import java.io.IOException;

public class Main {
    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 6380;
        new Server(port).start();
    }
}