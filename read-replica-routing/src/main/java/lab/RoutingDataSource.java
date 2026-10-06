package lab;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.Callable;
import javax.sql.DataSource;

/**
 * Routes each connection request to the primary or the replica, based on a thread-bound
 * read-only flag. Framework-free equivalent of Spring's AbstractRoutingDataSource.
 */
public final class RoutingDataSource {
    public enum Target { PRIMARY, REPLICA }

    private static final ThreadLocal<Target> CURRENT = new ThreadLocal<>();

    private final DataSource primary;
    private final DataSource replica;

    public RoutingDataSource(DataSource primary, DataSource replica) {
        this.primary = primary;
        this.replica = replica;
    }

    /** Runs {@code work} with every connection it opens sent to {@code target}. */
    public static <T> T on(Target target, Callable<T> work) throws Exception {
        Target previous = CURRENT.get();
        CURRENT.set(target);
        try {
            return work.call();
        } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    /** Default is PRIMARY: only code that explicitly says "read-only" may see stale data. */
    public Connection getConnection() throws SQLException {
        Target t = CURRENT.get() == null ? Target.PRIMARY : CURRENT.get();
        Connection c = (t == Target.REPLICA ? replica : primary).getConnection();
        if (t == Target.REPLICA) c.setReadOnly(true); // a write on the replica path fails loudly
        return c;
    }

    /** Exposes the router as a plain DataSource for frameworks. */
    public DataSource asDataSource() {
        return (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {DataSource.class},
                (proxy, method, args) -> {
                    try {
                        return method.getName().equals("getConnection") && (args == null || args.length == 0)
                                ? getConnection()
                                : method.invoke(primary, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }
}
