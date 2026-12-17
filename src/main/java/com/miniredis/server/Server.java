package com.miniredis.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Server {
    private final int requestedPort;
    private ServerSocket serverSocket;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private volatile boolean running = false;

    public Server(int port) {
        this.requestedPort = port;
    }

    /** Binds the port and starts accepting clients on a background thread. */
    public void start() throws IOException {
        serverSocket = new ServerSocket(requestedPort);
        running = true;
        System.out.println("mini-redis listening on port " + getPort());

        Thread acceptor = new Thread(this::acceptLoop, "acceptor");
        acceptor.start();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true); // don't batch small replies (Nagle's algorithm)
                pool.submit(new ClientHandler(socket));
            } catch (SocketException e) {
                if (running) e.printStackTrace(); // otherwise: closed by stop()
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    public int getPort() {
        return serverSocket.getLocalPort(); // useful when requestedPort == 0 (tests)
    }

    public void stop() throws IOException {
        running = false;
        serverSocket.close();
        pool.shutdownNow();
    }
}