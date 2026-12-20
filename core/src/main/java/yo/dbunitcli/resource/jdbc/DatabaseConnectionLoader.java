package yo.dbunitcli.resource.jdbc;

import org.dbunit.DatabaseUnitException;
import org.dbunit.database.DatabaseConfig;
import org.dbunit.database.DatabaseConnection;
import org.dbunit.database.ForwardOnlyResultSetTableFactory;
import org.dbunit.database.IDatabaseConnection;
import org.dbunit.ext.h2.H2DataTypeFactory;
import org.dbunit.ext.mssql.MsSqlDataTypeFactory;
import org.dbunit.ext.oracle.Oracle10DataTypeFactory;
import org.dbunit.ext.postgresql.PostgresqlDataTypeFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public record DatabaseConnectionLoader(Properties jdbcProp) {

    private static final Logger LOGGER = LoggerFactory.getLogger(DatabaseConnectionLoader.class);

    private static final int CONNECT_TIMEOUT_SECONDS = 30;

    /**
     * 接続を閉じる。閉じられなくても処理は続けられるため、失敗は警告ログに残すだけにする
     */
    public static void close(final IDatabaseConnection connection) {
        try {
            connection.close();
        } catch (final SQLException e) {
            DatabaseConnectionLoader.LOGGER.warn("failed to close connection", e);
        }
    }

    public IDatabaseConnection loadConnection() {
        final String url = this.required("url");
        final String user = this.required("user");
        final String pass = this.required("pass");
        final IDatabaseConnection result;
        Connection conn = null;
        try {
            if (url.contains("jdbc:oracle:thin")) {
                Class.forName("oracle.jdbc.driver.OracleDriver");
                final Properties props = baseProperties(user, pass);
                props.setProperty("oracle.net.CONNECT_TIMEOUT", String.valueOf(CONNECT_TIMEOUT_SECONDS * 1000));
                conn = DriverManager.getConnection(url, props);
                result = new DatabaseConnection(conn, user);
                final DatabaseConfig config = result.getConfig();
                config.setProperty(DatabaseConfig.PROPERTY_DATATYPE_FACTORY, new Oracle10DataTypeFactory());
                config.setProperty(DatabaseConfig.FEATURE_ALLOW_EMPTY_FIELDS, Boolean.TRUE);
                config.setProperty(DatabaseConfig.FEATURE_SKIP_ORACLE_RECYCLEBIN_TABLES, Boolean.TRUE);
                config.setProperty(DatabaseConfig.FEATURE_BATCHED_STATEMENTS, Boolean.TRUE);
                config.setProperty(DatabaseConfig.PROPERTY_RESULTSET_TABLE_FACTORY, new ForwardOnlyResultSetTableFactory());
            } else if (url.contains("jdbc:sqlserver")) {
                Class.forName("com.microsoft.sqlserver.jdbc.SQLServerDriver");
                final Properties props = baseProperties(user, pass);
                props.setProperty("loginTimeout", String.valueOf(CONNECT_TIMEOUT_SECONDS));
                conn = DriverManager.getConnection(url, props);
                result = new DatabaseConnection(conn, conn.getCatalog());
                final DatabaseConfig config = result.getConfig();
                config.setProperty(DatabaseConfig.PROPERTY_DATATYPE_FACTORY, new MsSqlDataTypeFactory());
                config.setProperty(DatabaseConfig.FEATURE_ALLOW_EMPTY_FIELDS, Boolean.TRUE);
                config.setProperty(DatabaseConfig.FEATURE_BATCHED_STATEMENTS, Boolean.TRUE);
                config.setProperty(DatabaseConfig.PROPERTY_RESULTSET_TABLE_FACTORY, new ForwardOnlyResultSetTableFactory());
            } else if (url.contains("jdbc:postgresql")) {
                Class.forName("org.postgresql.Driver");
                final Properties props = baseProperties(user, pass);
                props.setProperty("connectTimeout", String.valueOf(CONNECT_TIMEOUT_SECONDS));
                // socketTimeout covers data transfer after connect, so allow more time than connectTimeout
                props.setProperty("socketTimeout", String.valueOf(CONNECT_TIMEOUT_SECONDS * 2));
                conn = DriverManager.getConnection(url, props);
                result = new DatabaseConnection(conn);
                final DatabaseConfig config = result.getConfig();
                config.setProperty(DatabaseConfig.PROPERTY_DATATYPE_FACTORY, new PostgresqlDataTypeFactory());
                config.setProperty(DatabaseConfig.FEATURE_ALLOW_EMPTY_FIELDS, Boolean.TRUE);
                config.setProperty(DatabaseConfig.FEATURE_BATCHED_STATEMENTS, Boolean.TRUE);
                config.setProperty(DatabaseConfig.FEATURE_QUALIFIED_TABLE_NAMES, Boolean.FALSE);
                config.setProperty(DatabaseConfig.PROPERTY_RESULTSET_TABLE_FACTORY, new ForwardOnlyResultSetTableFactory());
            } else if (url.contains("jdbc:h2")) {
                Class.forName("org.h2.Driver");
                // H2 is embedded/local; no network timeout needed
                conn = DriverManager.getConnection(url, user, pass);
                result = new DatabaseConnection(conn);
                final DatabaseConfig config = result.getConfig();
                config.setProperty(DatabaseConfig.PROPERTY_DATATYPE_FACTORY, new H2DataTypeFactory());
                config.setProperty(DatabaseConfig.FEATURE_ALLOW_EMPTY_FIELDS, Boolean.TRUE);
                config.setProperty(DatabaseConfig.FEATURE_BATCHED_STATEMENTS, Boolean.TRUE);
                config.setProperty(DatabaseConfig.FEATURE_QUALIFIED_TABLE_NAMES, Boolean.FALSE);
                config.setProperty(DatabaseConfig.PROPERTY_RESULTSET_TABLE_FACTORY, new ForwardOnlyResultSetTableFactory());
            } else {
                throw new UnsupportedOperationException("unknown url :" + url);
            }
            return result;
        } catch (final ClassNotFoundException | SQLException | DatabaseUnitException | RuntimeException ex) {
            if (conn != null) {
                try {
                    conn.close();
                } catch (final SQLException closeEx) {
                    ex.addSuppressed(closeEx);
                }
            }
            if (ex instanceof final RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new AssertionError(ex);
        }
    }

    /**
     * 接続先DBの種類（oracle / sqlserver / postgresql / h2）。urlから判別できなければ空文字
     */
    public String dbType() {
        final String url = String.valueOf(this.jdbcProp.get("url"));
        if (url.contains("jdbc:oracle:thin")) {
            return "oracle";
        } else if (url.contains("jdbc:sqlserver")) {
            return "sqlserver";
        } else if (url.contains("jdbc:postgresql")) {
            return "postgresql";
        } else if (url.contains("jdbc:h2")) {
            return "h2";
        }
        return "";
    }

    private String required(final String key) {
        final Object value = this.jdbcProp.get(key);
        if (value == null) {
            throw new IllegalArgumentException("jdbc property '" + key + "' is required");
        }
        return value.toString();
    }

    private static Properties baseProperties(final String user, final String pass) {
        final Properties props = new Properties();
        props.setProperty("user", user);
        props.setProperty("password", pass);
        return props;
    }
}
