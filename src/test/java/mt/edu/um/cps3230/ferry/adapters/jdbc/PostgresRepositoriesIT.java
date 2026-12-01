package mt.edu.um.cps3230.ferry.adapters.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;
import javax.sql.DataSource;
import mt.edu.um.cps3230.ferry.domain.Booking;
import mt.edu.um.cps3230.ferry.domain.BookingStatus;
import mt.edu.um.cps3230.ferry.domain.Passenger;
import mt.edu.um.cps3230.ferry.domain.Sailing;
import mt.edu.um.cps3230.ferry.domain.SailingAvailability;
import mt.edu.um.cps3230.ferry.domain.Terminal;
import mt.edu.um.cps3230.ferry.domain.Vehicle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The two JDBC adapters against PostgreSQL, which {@code schema.sql} promises
 * to run on unchanged. Testcontainers starts PostgreSQL in Docker, so these
 * tests run only with the {@code postgres} profile, and only with Docker
 * running:
 *
 * <pre>mvn verify -Pintegration,postgres</pre>
 *
 * <p>The tests reach PostgreSQL through a Testcontainers JDBC URL, which
 * needs nothing from Testcontainers to compile. Without the profile,
 * Testcontainers is not on the class path and every test here is skipped.
 */
class PostgresRepositoriesIT {

    /** {@code TC_DAEMON} keeps one container running between connections, for the whole run. */
    private static final String URL = "jdbc:tc:postgresql:17-alpine:///ferry?TC_DAEMON=true";
    private static final String TESTCONTAINERS_DRIVER = "org.testcontainers.jdbc.ContainerDatabaseDriver";

    private static final LocalDate DATE = LocalDate.of(2026, 10, 6);
    private static final LocalDateTime NOW = DATE.atTime(6, 0);
    private static final LocalDateTime HELD_SINCE = NOW.minus(Booking.RESERVATION_WINDOW);

    private static final Sailing MORNING = new Sailing("2026-10-06-0745-CIRKEWWA",
            Terminal.CIRKEWWA, Terminal.MGARR, DATE.atTime(7, 45), 900, 140);

    private static final Passenger ANNA = new Passenger("Anna", LocalDate.of(1990, 4, 5), false);
    private static final Passenger BEN = new Passenger("Ben", LocalDate.of(2018, 4, 5), true);

    private DataSource database;
    private JdbcSailingRepository sailings;
    private JdbcBookingRepository bookings;

    @BeforeAll
    static void skipWithoutThePostgresProfile() {
        assumeTrue(onTheClassPath(TESTCONTAINERS_DRIVER),
                "Testcontainers is not on the class path: run with -Pintegration,postgres");
    }

    @BeforeEach
    void startFromEmptyTables() throws SQLException {
        database = new UrlDataSource(URL);
        Database.applySchema(database);
        try (Connection connection = database.getConnection();
                Statement sql = connection.createStatement()) {
            sql.execute("DELETE FROM passengers");
            sql.execute("DELETE FROM bookings");
            sql.execute("DELETE FROM sailings");
        }
        sailings = new JdbcSailingRepository(database);
        bookings = new JdbcBookingRepository(database);
        sailings.save(MORNING);
    }

    @Test
    void shouldKeepWhatIsStoredWhenTheSchemaIsAppliedAgain() {
        Database.applySchema(database);

        assertThat(sailings.findById(MORNING.id())).contains(MORNING);
    }

    @Test
    void shouldReadBackEveryFieldWhenAPaidBookingWithAVehicleIsSaved() {
        Booking booking = new Booking("FF-0001", MORNING, List.of(ANNA, BEN),
                Optional.of(new Vehicle("ABC 123")), "anna@example.com", BookingStatus.CONFIRMED,
                NOW, Optional.of("PAY-1"));

        bookings.save(booking);

        assertThat(bookings.findByReference("FF-0001")).contains(booking);
    }

    @Test
    void shouldStoreTheNewStatusWhenABookingIsSavedAgain() {
        Booking reserved = reservation("FF-0001", NOW);
        bookings.save(reserved);
        Booking confirmed = reserved.confirmedWith("PAY-1");

        bookings.save(confirmed);

        assertThat(bookings.findByReference("FF-0001")).contains(confirmed);
    }

    @Test
    void shouldCountOnlyTheBookingsThatHoldPlacesWhenSearched() {
        bookings.save(reservation("FF-0001", NOW));
        bookings.save(reservation("FF-0002", NOW).cancelled());
        bookings.save(reservation("FF-0003", HELD_SINCE.minusMinutes(1)));

        SailingAvailability morning = sailings.search(DATE, Terminal.CIRKEWWA, HELD_SINCE).get(0);

        assertThat(morning.passengersBooked()).isEqualTo(1);
        assertThat(morning.vehiclesBooked()).isEqualTo(1);
    }

    /** One adult with a car, reserved at the given time. */
    private static Booking reservation(String reference, LocalDateTime reservedAt) {
        return Booking.reservation(reference, MORNING, List.of(ANNA),
                Optional.of(new Vehicle("ABC 123")), "anna@example.com", reservedAt);
    }

    private static boolean onTheClassPath(String className) {
        try {
            Class.forName(className, false, PostgresRepositoriesIT.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }

    /** Just enough of a {@link DataSource} to hand the adapters connections from {@link DriverManager}. */
    private record UrlDataSource(String url) implements DataSource {

        @Override
        public Connection getConnection() throws SQLException {
            return DriverManager.getConnection(url);
        }

        @Override
        public Connection getConnection(String user, String password) throws SQLException {
            return DriverManager.getConnection(url, user, password);
        }

        @Override
        public PrintWriter getLogWriter() {
            return DriverManager.getLogWriter();
        }

        @Override
        public void setLogWriter(PrintWriter writer) {
            throw new UnsupportedOperationException("not needed by these tests");
        }

        @Override
        public void setLoginTimeout(int seconds) {
            throw new UnsupportedOperationException("not needed by these tests");
        }

        @Override
        public int getLoginTimeout() {
            return 0;
        }

        @Override
        public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            throw new SQLFeatureNotSupportedException("not needed by these tests");
        }

        @Override
        public <T> T unwrap(Class<T> type) throws SQLException {
            throw new SQLException("not a wrapper");
        }

        @Override
        public boolean isWrapperFor(Class<?> type) {
            return false;
        }
    }
}
