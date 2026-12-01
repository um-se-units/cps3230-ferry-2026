package mt.edu.um.cps3230.ferry.adapters.jdbc;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import mt.edu.um.cps3230.ferry.domain.Booking;
import mt.edu.um.cps3230.ferry.domain.Passenger;
import mt.edu.um.cps3230.ferry.domain.Sailing;
import mt.edu.um.cps3230.ferry.domain.SailingAvailability;
import mt.edu.um.cps3230.ferry.domain.Terminal;
import mt.edu.um.cps3230.ferry.domain.Vehicle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link JdbcSailingRepository} against a real database, as in
 * {@link JdbcBookingRepositoryIT}. The search does its counting in SQL, so
 * which bookings take up places is decided by the queries, and only a test
 * against a database can check them.
 */
class JdbcSailingRepositoryIT {

    private static final LocalDate DATE = LocalDate.of(2026, 10, 6);
    private static final LocalDateTime NOW = DATE.atTime(6, 0);
    /** What {@code SailingSearch} passes at {@link #NOW}: reservations made before this have run out. */
    private static final LocalDateTime HELD_SINCE = NOW.minus(Booking.RESERVATION_WINDOW);

    private static final Sailing MORNING = new Sailing("2026-10-06-0745-CIRKEWWA",
            Terminal.CIRKEWWA, Terminal.MGARR, DATE.atTime(7, 45), 900, 140);
    private static final Sailing NOON = new Sailing("2026-10-06-1200-CIRKEWWA",
            Terminal.CIRKEWWA, Terminal.MGARR, DATE.atTime(12, 0), 900, 140);
    private static final Sailing BACK = new Sailing("2026-10-06-0830-MGARR",
            Terminal.MGARR, Terminal.CIRKEWWA, DATE.atTime(8, 30), 900, 140);
    private static final Sailing NEXT_DAY = new Sailing("2026-10-07-0745-CIRKEWWA",
            Terminal.CIRKEWWA, Terminal.MGARR, DATE.plusDays(1).atTime(7, 45), 900, 140);

    private static final Passenger ANNA = new Passenger("Anna", LocalDate.of(1990, 4, 5), false);
    private static final Passenger BEN = new Passenger("Ben", LocalDate.of(2018, 4, 5), true);

    private DataSource database;
    private JdbcSailingRepository sailings;
    private JdbcBookingRepository bookings;

    @BeforeEach
    void openANewDatabase() {
        database = Database.inMemory("sailings-" + UUID.randomUUID());
        Database.applySchema(database);
        sailings = new JdbcSailingRepository(database);
        bookings = new JdbcBookingRepository(database);
        sailings.saveAll(List.of(NOON, MORNING, BACK, NEXT_DAY));
    }

    @Test
    void shouldReadBackEveryFieldWhenASailingIsSaved() {
        assertThat(sailings.findById(MORNING.id())).contains(MORNING);
    }

    @Test
    void shouldReplaceTheSailingWhenItIsSavedAgain() {
        Sailing smaller = new Sailing(MORNING.id(), Terminal.CIRKEWWA, Terminal.MGARR,
                MORNING.departsAt(), 10, 2);

        sailings.save(smaller);

        assertThat(sailings.findById(MORNING.id())).contains(smaller);
    }

    @Test
    void shouldFindNothingWhenTheIdIsNotKnown() {
        assertThat(sailings.findById("no-such-sailing")).isEmpty();
    }

    @Test
    void shouldKeepWhatIsStoredWhenTheSchemaIsAppliedAgain() {
        Database.applySchema(database);

        assertThat(sailings.findById(MORNING.id())).contains(MORNING);
    }

    @Test
    void shouldReturnOnlyThatDaysSailingsFromThatTerminalWhenSearched() {
        assertThat(sailings.search(DATE, Terminal.CIRKEWWA, HELD_SINCE))
                .extracting(found -> found.sailing().id())
                .containsExactlyInAnyOrder(MORNING.id(), NOON.id());
    }

    @Test
    void shouldCountNothingWhenNoBookingIsMade() {
        SailingAvailability morning = availabilityOf(MORNING);

        assertThat(morning.passengersBooked()).isZero();
        assertThat(morning.vehiclesBooked()).isZero();
    }

    @Test
    void shouldCountEveryPassengerAndTheVehicleWhenAReservationIsHeld() {
        bookings.save(Booking.reservation("FF-0001", MORNING, List.of(ANNA, BEN),
                Optional.of(new Vehicle("ABC 123")), "anna@example.com", NOW));

        SailingAvailability morning = availabilityOf(MORNING);

        assertThat(morning.passengersBooked()).isEqualTo(2);
        assertThat(morning.vehiclesBooked()).isEqualTo(1);
    }

    @Test
    void shouldCountAPaidBookingWhenItWasReservedLongBeforeTheCutOff() {
        bookings.save(reservation("FF-0001", MORNING, NOW.minusHours(3)).confirmedWith("PAY-1"));

        assertThat(availabilityOf(MORNING).passengersBooked()).isEqualTo(1);
    }

    @Test
    void shouldNotCountACancelledBookingWhenPlacesAreCounted() {
        bookings.save(reservation("FF-0001", MORNING, NOW).cancelled());

        SailingAvailability morning = availabilityOf(MORNING);

        assertThat(morning.passengersBooked()).isZero();
        assertThat(morning.vehiclesBooked()).isZero();
    }

    @Test
    void shouldNotCountAReservationWhenItWasMadeBeforeTheCutOff() {
        bookings.save(reservation("FF-0001", MORNING, HELD_SINCE.minusMinutes(1)));

        SailingAvailability morning = availabilityOf(MORNING);

        assertThat(morning.passengersBooked()).isZero();
        assertThat(morning.vehiclesBooked()).isZero();
    }

    @Test
    void shouldCountABookingOnlyOnItsOwnSailingWhenTwoSailingsLeaveThatDay() {
        bookings.save(reservation("FF-0001", NOON, NOW));

        assertThat(availabilityOf(MORNING).passengersBooked()).isZero();
        assertThat(availabilityOf(NOON).passengersBooked()).isEqualTo(1);
    }

    private SailingAvailability availabilityOf(Sailing sailing) {
        return sailings.search(sailing.date(), sailing.from(), HELD_SINCE).stream()
                .filter(found -> found.sailing().id().equals(sailing.id()))
                .findFirst()
                .orElseThrow();
    }

    /** One adult with a car, reserved at the given time. */
    private static Booking reservation(String reference, Sailing sailing, LocalDateTime reservedAt) {
        return Booking.reservation(reference, sailing, List.of(ANNA),
                Optional.of(new Vehicle("ABC 123")), "anna@example.com", reservedAt);
    }
}
