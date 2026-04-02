package dev.townsend;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Entry point for the jadx-server process.
 *
 * Reads JSON-RPC requests from stdin, dispatches them to handlers,
 * and writes responses to stdout.
 */
public class Main {

    private static final ExecutorService executor = Executors.newFixedThreadPool(4);

    public static void main(String[] args) {
        System.err.println("[jadx-server] starting");

        try {
            RpcDispatch dispatcher = new RpcDispatch(executor);
            dispatcher.run();
        } catch (Exception e) {
            System.err.println("[jadx-server] error: " + e.getMessage());
            e.printStackTrace(System.err);
            System.exit(1);
        } finally {
            executor.shutdown();
        }
    }
}
