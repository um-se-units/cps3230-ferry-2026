package mt.edu.um.cps3230.ferry.adapters.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import mt.edu.um.cps3230.ferry.domain.Booking;
import mt.edu.um.cps3230.ferry.domain.BookingStatus;
import mt.edu.um.cps3230.ferry.domain.Passenger;
import mt.edu.um.cps3230.ferry.domain.Sailing;
import mt.edu.um.cps3230.ferry.domain.Terminal;
import mt.edu.um.cps3230.ferry.domain.Vehicle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link JdbcBookingRepository} against a real database: H2 in memory, a new
 * one for every test, with the schema the application itself uses. What these
 * tests check is what a fake cannot show: that every part of a booking makes
 * the trip into the tables and back, and that saving a booking again replaces
 * it rather than adding to it.
 */
class JdbcBookingRepositoryIT {

    private static final LocalDate DATE = LocalDate.of(2026, 10, 6);
    private static final LocalDateTime RESERVED_AT = DATE.atTime(6, 0);

    private static final Sailing MORNING = new Sailing("2026-10-06-0745-CIRKEWWA",
            Terminal.CIRKEWWA, Terminal.MGARR, DATE.atTime(7, 45), 900, 140);
    private static final Sailing EVENING = new Sailing("2026-10-06-1900-MGARR",
            Terminal.MGARR, Terminal.CIRKEWWA, DATE.atTime(19, 0), 900, 140);

    private static final Passenger ANNA = new Passenger("Anna", LocalDate.of(1990, 4, 5), false);
    private static final Passenger BEN = new Passenger("Ben", LocalDate.of(2018, 4, 5), true);

    private JdbcBookingRepository bookings;

    @BeforeEach
    void openANewDatabase() {
        DataSource database = Database.inMemory("bookings-" + UUID.randomUUID());
        Database.applySchema(database);
        JdbcSailingRepository sailings = new JdbcSailingRepository(database);
        sailings.save(MORNING);
        sailings.save(EVENING);
        bookings = new JdbcBookingRepository(database);
    }

    @Test
    void shouldReadBackEveryFieldWhenAPaidBookingWithAVehicleIsSaved() {
        Booking booking = new Booking("FF-0001", MORNING, List.of(ANNA, BEN),
                Optional.of(new Vehicle("ABC 123")), "anna@example.com", BookingStatus.CONFIRMED,
                RESERVED_AT, Optional.of("PAY-1"));

        bookings.save(booking);

        assertThat(bookings.findByReference("FF-0001")).contains(booking);
    }

    @Test
    void shouldReadBackNeitherAVehicleNorAPaymentWhenTheReservationHasNone() {
        bookings.save(reservation("FF-0001", MORNING, ANNA));

        Booking read = bookings.findByReference("FF-0001").orElseThrow();

        assertThat(read.vehicle()).isEmpty();
        assertThat(read.paymentReference()).isEmpty();
    }

    @Test
    void shouldKeepThePassengersInTheirOrderWhenABookingIsReadBack() {
        bookings.save(reservation("FF-0001", MORNING, BEN, ANNA));

        assertThat(bookings.findByReference("FF-0001").orElseThrow().passengers())
                .containsExactly(BEN, ANNA);
    }

    @Test
    void shouldStoreTheNewStatusWhenABookingIsSavedAgain() {
        Booking reserved = reservation("FF-0001", MORNING, ANNA, BEN);
        bookings.save(reserved);
        Booking confirmed = reserved.confirmedWith("PAY-1");

        bookings.save(confirmed);

        assertThat(bookings.findByReference("FF-0001")).contains(confirmed);
    }

    @Test
    void shouldKeepOneCopyOfEachPassengerWhenABookingIsSavedThreeTimes() {
        Booking reserved = reservation("FF-0001", MORNING, ANNA, BEN);
        Booking confirmed = reserved.confirmedWith("PAY-1");

        bookings.save(reserved);
        bookings.save(confirmed);
        bookings.save(confirmed.cancelled());

        assertThat(bookings.findByReference("FF-0001").orElseThrow().passengers())
                .containsExactly(ANNA, BEN);
    }

    @Test
    void shouldFindOnlyTheBookingsOnThatSailingWhenSearchedBySailing() {
        bookings.save(reservation("FF-0001", MORNING, ANNA));
        bookings.save(reservation("FF-0002", EVENING, ANNA));
        bookings.save(reservation("FF-0003", MORNING, BEN).cancelled());

        assertThat(bookings.findBySailingId(MORNING.id()))
                .extracting(Booking::reference)
                .containsExactlyInAnyOrder("FF-0001", "FF-0003");
    }

    @Test
    void shouldFindNothingWhenTheReferenceIsNotKnown() {
        assertThat(bookings.findByReference("FF-9999")).isEmpty();
    }

    @Test
    void shouldRefuseWhenTheBookingIsForASailingTheDatabaseDoesNotHave() {
        Sailing missing = new Sailing("2026-10-07-0745-CIRKEWWA", Terminal.CIRKEWWA,
                Terminal.MGARR, DATE.plusDays(1).atTime(7, 45), 900, 140);

        assertThatIllegalStateException()
                .isThrownBy(() -> bookings.save(reservation("FF-0001", missing, ANNA)));
    }

    private static Booking reservation(String reference, Sailing sailing, Passenger... passengers) {
        return Booking.reservation(reference, sailing, List.of(passengers), Optional.empty(),
                "anna@example.com", RESERVED_AT);
    }
}
