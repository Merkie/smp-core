package tools.archers.smpcore;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * One SQLite connection, used only from the server thread. Every change is written through
 * immediately, so money and items survive a crash.
 */
public final class Database implements AutoCloseable {
    private static final String[] SCHEMA = {
        """
        CREATE TABLE IF NOT EXISTS players (
          uuid TEXT PRIMARY KEY,
          name TEXT NOT NULL,
          balance INTEGER NOT NULL DEFAULT 0,
          first_join INTEGER NOT NULL,
          last_seen INTEGER NOT NULL,
          playtime INTEGER NOT NULL DEFAULT 0,
          kills INTEGER NOT NULL DEFAULT 0,
          deaths INTEGER NOT NULL DEFAULT 0,
          mobs_killed INTEGER NOT NULL DEFAULT 0,
          blocks_placed INTEGER NOT NULL DEFAULT 0,
          blocks_broken INTEGER NOT NULL DEFAULT 0,
          money_sold INTEGER NOT NULL DEFAULT 0,
          money_spent INTEGER NOT NULL DEFAULT 0,
          npc INTEGER NOT NULL DEFAULT 0
        )""", // npc: 1 for somebody another plugin made up (see economy/Npcs)
        "CREATE INDEX IF NOT EXISTS players_name ON players (name COLLATE NOCASE)",
        "CREATE TABLE IF NOT EXISTS settings (uuid TEXT NOT NULL, setting TEXT NOT NULL, enabled INTEGER NOT NULL, PRIMARY KEY (uuid, setting))",
        "CREATE TABLE IF NOT EXISTS sell_progress (uuid TEXT NOT NULL, category TEXT NOT NULL, earned INTEGER NOT NULL, PRIMARY KEY (uuid, category))",
        """
        CREATE TABLE IF NOT EXISTS sell_history (
          uuid TEXT NOT NULL, item TEXT NOT NULL, amount INTEGER NOT NULL, money INTEGER NOT NULL,
          first_sold INTEGER NOT NULL, last_sold INTEGER NOT NULL, PRIMARY KEY (uuid, item)
        )""",
        """
        CREATE TABLE IF NOT EXISTS listings (
          id INTEGER PRIMARY KEY, seller TEXT NOT NULL, seller_name TEXT NOT NULL, item BLOB NOT NULL,
          price INTEGER NOT NULL, created INTEGER NOT NULL, expires INTEGER NOT NULL
        )""",
        """
        CREATE TABLE IF NOT EXISTS orders (
          id INTEGER PRIMARY KEY, owner TEXT NOT NULL, owner_name TEXT NOT NULL, item TEXT NOT NULL,
          amount INTEGER NOT NULL, delivered INTEGER NOT NULL, price INTEGER NOT NULL, created INTEGER NOT NULL,
          expires INTEGER NOT NULL, open INTEGER NOT NULL, stored BLOB NOT NULL
        )""",
        "CREATE TABLE IF NOT EXISTS teams (id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE COLLATE NOCASE, owner TEXT NOT NULL, created INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS team_members (uuid TEXT PRIMARY KEY, team INTEGER NOT NULL REFERENCES teams (id) ON DELETE CASCADE, joined INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS team_homes (team INTEGER PRIMARY KEY REFERENCES teams (id) ON DELETE CASCADE, world TEXT NOT NULL, x REAL NOT NULL, y REAL NOT NULL, z REAL NOT NULL, yaw REAL NOT NULL, pitch REAL NOT NULL)",
        "CREATE TABLE IF NOT EXISTS plus (uuid TEXT PRIMARY KEY, granted INTEGER NOT NULL, expires INTEGER NOT NULL DEFAULT 0)", // 0 is never
        "CREATE TABLE IF NOT EXISTS shards (uuid TEXT PRIMARY KEY, amount INTEGER NOT NULL)",
        """
        CREATE TABLE IF NOT EXISTS homes (
          uuid TEXT NOT NULL, slot INTEGER NOT NULL, name TEXT, world TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL,
          z INTEGER NOT NULL, color TEXT NOT NULL, respawn INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (uuid, slot)
        )""",
        "CREATE INDEX IF NOT EXISTS homes_bed ON homes (world, x, y, z)",
        """
        CREATE TABLE IF NOT EXISTS spawners (
          world TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, mob TEXT NOT NULL,
          count INTEGER NOT NULL, loot BLOB NOT NULL, rate REAL NOT NULL DEFAULT 1.0, PRIMARY KEY (world, x, y, z)
        )""",
        "CREATE TABLE IF NOT EXISTS shard_boosters (uuid TEXT PRIMARY KEY, expires INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS crate_keys (uuid TEXT NOT NULL, crate TEXT NOT NULL, amount INTEGER NOT NULL, PRIMARY KEY (uuid, crate))",
        "CREATE TABLE IF NOT EXISTS crate_blocks (world TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, crate TEXT NOT NULL, PRIMARY KEY (world, x, y, z))",
        // Rewards of opened crates, until the player has them
        "CREATE TABLE IF NOT EXISTS crate_rewards (id INTEGER PRIMARY KEY, uuid TEXT NOT NULL, crate TEXT NOT NULL, label TEXT NOT NULL, items BLOB NOT NULL, money INTEGER NOT NULL, shards INTEGER NOT NULL, experience INTEGER NOT NULL, created INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS crate_rewards_owner ON crate_rewards (uuid)",
        "CREATE TABLE IF NOT EXISTS bounties (uuid TEXT PRIMARY KEY, amount INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS ignores (uuid TEXT NOT NULL, ignored TEXT NOT NULL, PRIMARY KEY (uuid, ignored))",
        // What the Sell Wand sold, until the world is known to have it too (WandSales)
        "CREATE TABLE IF NOT EXISTS wand_sales (id INTEGER PRIMARY KEY, world TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL, items BLOB NOT NULL)",
    };

    private final Connection connection;

    public Database(File file) throws SQLException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA synchronous = NORMAL");
            statement.execute("PRAGMA foreign_keys = ON");
            for (String sql : SCHEMA) statement.execute(sql);
            migrate(statement);
        }
    }

    private static void migrate(Statement statement) throws SQLException {
        addColumn(statement, "spawners", "rate", "REAL NOT NULL DEFAULT 1.0");
        addColumn(statement, "plus", "expires", "INTEGER NOT NULL DEFAULT 0");
        addColumn(statement, "players", "npc", "INTEGER NOT NULL DEFAULT 0");
    }

    private static void addColumn(Statement statement, String table, String column, String type) throws SQLException {
        try (ResultSet columns = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (columns.next()) if (column.equalsIgnoreCase(columns.getString("name"))) return;
        }
        statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
    }

    @FunctionalInterface
    public interface Row<T> {
        T read(ResultSet row) throws SQLException;
    }

    public int update(String sql, Object... args) {
        try (PreparedStatement statement = prepare(sql, args)) {
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(sql, e);
        }
    }

    /** Runs an INSERT and returns the new row's id. */
    public long insert(String sql, Object... args) {
        try (PreparedStatement statement = prepare(sql, args)) {
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(sql, e);
        }
    }

    public <T> List<T> query(String sql, Row<T> row, Object... args) {
        try (PreparedStatement statement = prepare(sql, args); ResultSet results = statement.executeQuery()) {
            List<T> list = new ArrayList<>();
            while (results.next()) list.add(row.read(results));
            return list;
        } catch (SQLException e) {
            throw new IllegalStateException(sql, e);
        }
    }

    /**
     * Like query, for what is read once at the start. A row that can't be read (the first column is its id) is logged,
     * skipped and left in the table: one broken item must not keep the whole plugin from starting.
     */
    public <T> List<T> load(String what, String sql, Row<T> row) {
        List<T> list = new ArrayList<>();
        query(sql, r -> {
            String id = r.getString(1);
            try {
                list.add(row.read(r));
            } catch (RuntimeException | SQLException e) {
                Logger.getLogger("SMPCore").severe("Skipped " + what + " " + id + ", which can't be read: " + e);
            }
            return null;
        });
        return list;
    }

    public <T> Optional<T> first(String sql, Row<T> row, Object... args) {
        return query(sql, row, args).stream().findFirst();
    }

    public long number(String sql, Object... args) {
        return first(sql, r -> r.getLong(1), args).orElse(0L);
    }

    /** Runs body in one transaction: all of its writes happen, or none do. */
    public void transaction(Runnable body) {
        try {
            connection.setAutoCommit(false);
            try {
                body.run();
                connection.commit();
            } catch (RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private PreparedStatement prepare(String sql, Object... args) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
        for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i] instanceof java.util.UUID id ? id.toString() : args[i]);
        return statement;
    }

    @Override
    public void close() throws SQLException {
        connection.close();
    }
}
