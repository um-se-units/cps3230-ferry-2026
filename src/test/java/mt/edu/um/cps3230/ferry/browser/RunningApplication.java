package mt.edu.um.cps3230.ferry.browser;

import io.javalin.Javalin;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import mt.edu.um.cps3230.ferry.adapters.inmemory.InMemoryNotificationGateway;
import mt.edu.um.cps3230.ferry.adapters.jdbc.Database;
import mt.edu.um.cps3230.ferry.adapters.jdbc.JdbcBookingRepository;
import mt.edu.um.cps3230.ferry.adapters.jdbc.JdbcSailingRepository;
import mt.edu.um.cps3230.ferry.adapters.payment.FakePaymentGateway;
import mt.edu.um.cps3230.ferry.adapters.weather.FixedWeatherFeed;
import mt.edu.um.cps3230.ferry.domain.BookingReferences;
import mt.edu.um.cps3230.ferry.domain.BookingService;
import mt.edu.um.cps3230.ferry.domain.CancellationPolicy;
import mt.edu.um.cps3230.ferry.domain.PriceCalculator;
import mt.edu.um.cps3230.ferry.domain.Sailing;
import mt.edu.um.cps3230.ferry.domain.SailingSearch;
import mt.edu.um.cps3230.ferry.web.MaltaTime;
import mt.edu.um.cps3230.ferry.web.Routes;

/**
 * The whole application on a free port, for a browser to talk to. It is wired
 * as {@code Main} wires it, with the same differences as week 7's API test, so
 * that every page shows something known in advance: a new H2 database for each
 * test, a clock fixed at {@link #NOW}, numbered references starting at
 * {@code FF-0001}, a calm forecast, and notifications kept in memory.
 */
final class RunningApplication implements AutoCloseable {

    static final LocalDate DATE = LocalDate.of(2026, 10, 6);
    /** Early that morning, before the first sailing a test uses, so anything can still be booked. */
    static final LocalDateTime NOW = DATE.atTime(5, 0);

    private final Javalin app;
    private final JdbcBookingRepository bookings;

    private RunningApplication(Javalin app, JdbcBookingRepository bookings) {
        this.app = app;
        this.bookings = bookings;
    }

    /** Starts the application with these sailings, and nothing booked on them. */
    static RunningApplication with(Sailing... sailings) {
        DataSource database = Database.inMemory("browser-" + UUID.randomUUID());
        Database.applySchema(database);
        JdbcSailingRepository sailingRepository = new JdbcSailingRepository(database);
        JdbcBookingRepository bookingRepository = new JdbcBookingRepository(database);
        for (Sailing sailing : sailings) {
            sailingRepository.save(sailing);
        }

        Clock clock = Clock.fixed(NOW.atZone(MaltaTime.ZONE).toInstant(), MaltaTime.ZONE);
        PriceCalculator prices = new PriceCalculator();
        FakePaymentGateway payments = new FakePaymentGateway();
        InMemoryNotificationGateway notifications = new InMemoryNotificationGateway();
        AtomicInteger counter = new AtomicInteger();
        BookingReferences references = () -> String.format("FF-%04d", counter.incrementAndGet());

        Javalin app = new Routes(
                new BookingService(clock, sailingRepository, bookingRepository, payments, notifications,
                        prices, references),
                new SailingSearch(clock, sailingRepository), sailingRepository,
                new CancellationPolicy(FixedWeatherFeed.calm(), bookingRepository, payments, notifications,
                        prices),
                prices).toJavalin();
        app.start(0);
        return new RunningApplication(app, bookingRepository);
    }

    /** Where a page is, for the browser to open. */
    String url(String page) {
        return "http://localhost:" + app.port() + "/" + page;
    }

    /** For a test to put a booking in place before the browser looks. */
    JdbcBookingRepository bookings() {
        return bookings;
    }

    @Override
    public void close() {
        app.stop();
    }
}
