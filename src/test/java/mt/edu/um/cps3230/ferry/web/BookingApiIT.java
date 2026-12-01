package mt.edu.um.cps3230.ferry.web;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.javalin.Javalin;
import io.restassured.RestAssured;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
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
import mt.edu.um.cps3230.ferry.adapters.weather.OpenMeteoWeatherFeed;
import mt.edu.um.cps3230.ferry.domain.BookingReferences;
import mt.edu.um.cps3230.ferry.domain.BookingService;
import mt.edu.um.cps3230.ferry.domain.CancellationPolicy;
import mt.edu.um.cps3230.ferry.domain.PriceCalculator;
import mt.edu.um.cps3230.ferry.domain.Sailing;
import mt.edu.um.cps3230.ferry.domain.SailingSearch;
import mt.edu.um.cps3230.ferry.domain.Terminal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The application over HTTP, wired the way {@code Main} wires it: the real
 * JDBC adapters on a new H2 database in memory, and the real Open-Meteo
 * adapter, pointed at WireMock. Three things differ from {@code Main}, so
 * that every answer is known in advance: a fixed clock, numbered references,
 * and notifications kept in memory instead of written to a file.
 *
 * <p>Each test starts the application on a free port and talks to it with
 * REST Assured, so every request goes through Javalin, the JSON on both
 * sides, the services and the SQL.
 */
class BookingApiIT {

    private static final LocalDate DATE = LocalDate.of(2026, 10, 6);
    /** Well before the sailing, so a booking can still be made and called off. */
    private static final LocalDateTime NOW = DATE.atTime(5, 0);
    private static final String SAILING_ID = "2026-10-06-0745-CIRKEWWA";

    private static final String ONE_ADULT_WITH_A_CAR = """
            {"sailingId": "%s", "contactEmail": "traveller@example.com",
             "vehicleRegistration": "ABC 123",
             "passengers": [{"name": "Anna", "dateOfBirth": "1990-04-05", "gozoResident": false}]}
            """.formatted(SAILING_ID);

    @RegisterExtension
    static WireMockExtension openMeteo = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private Javalin app;

    @BeforeEach
    void startTheApplication() {
        DataSource database = Database.inMemory("api-" + UUID.randomUUID());
        Database.applySchema(database);
        JdbcSailingRepository sailings = new JdbcSailingRepository(database);
        JdbcBookingRepository bookings = new JdbcBookingRepository(database);
        sailings.save(new Sailing(SAILING_ID, Terminal.CIRKEWWA, Terminal.MGARR,
                DATE.atTime(7, 45), 900, 140));
        sailings.save(new Sailing("2026-10-06-0615-MGARR", Terminal.MGARR, Terminal.CIRKEWWA,
                DATE.atTime(6, 15), 900, 140));

        Clock clock = Clock.fixed(NOW.atZone(MaltaTime.ZONE).toInstant(), MaltaTime.ZONE);
        PriceCalculator prices = new PriceCalculator();
        FakePaymentGateway payments = new FakePaymentGateway();
        InMemoryNotificationGateway notifications = new InMemoryNotificationGateway();
        AtomicInteger counter = new AtomicInteger();
        BookingReferences references = () -> String.format("FF-%04d", counter.incrementAndGet());
        OpenMeteoWeatherFeed weather = new OpenMeteoWeatherFeed(HttpClient.newHttpClient(),
                openMeteo.baseUrl() + "/v1/marine", openMeteo.baseUrl() + "/v1/forecast",
                OpenMeteoWeatherFeed.LATITUDE, OpenMeteoWeatherFeed.LONGITUDE);

        app = new Routes(
                new BookingService(clock, sailings, bookings, payments, notifications, prices, references),
                new SailingSearch(clock, sailings), sailings,
                new CancellationPolicy(weather, bookings, payments, notifications, prices),
                prices).toJavalin();
        app.start(0);
        RestAssured.port = app.port();
    }

    @AfterEach
    void stopTheApplication() {
        app.stop();
        RestAssured.reset();
    }

    @Test
    void shouldListTheSailingsInTheDatabaseWhenTheDayIsSearched() {
        given().when().get("/api/sailings?date=2026-10-06&from=CIRKEWWA")
                .then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].id", equalTo(SAILING_ID))
                .body("[0].passengerPlacesLeft", equalTo(900));
    }

    @Test
    void shouldWriteTimesInMaltaTimeWithTheirOffsetWhenASailingIsShown() {
        given().when().get("/api/sailings/" + SAILING_ID)
                .then().statusCode(200)
                .body("departsAt", equalTo("2026-10-06T07:45:00+02:00"));
    }

    @Test
    void shouldAnswerCreatedWithThePriceWhenABookingIsMade() {
        given().contentType("application/json").body(ONE_ADULT_WITH_A_CAR)
                .when().post("/api/bookings")
                .then().statusCode(201)
                .body("reference", equalTo("FF-0001"))
                .body("status", equalTo("RESERVED"))
                .body("priceCents", equalTo(2035));
    }

    @Test
    void shouldReadTheBookingBackFromTheDatabaseWhenItsReferenceIsAskedFor() {
        String reference = reserve();

        given().when().get("/api/bookings/" + reference)
                .then().statusCode(200)
                .body("passengers[0].name", equalTo("Anna"))
                .body("vehicleRegistration", equalTo("ABC 123"))
                .body("reservedAt", equalTo("2026-10-06T05:00:00+02:00"));
    }

    @Test
    void shouldStoreTheConfirmationWhenTheCardIsGood() {
        String reference = reserve();

        given().contentType("application/json").body("{\"cardNumber\": \"4111111111111111\"}")
                .when().post("/api/bookings/" + reference + "/confirm")
                .then().statusCode(200).body("status", equalTo("CONFIRMED"));

        given().when().get("/api/bookings/" + reference)
                .then().body("status", equalTo("CONFIRMED"));
    }

    @Test
    void shouldTakeThePlacesOffTheSailingWhenABookingIsHeld() {
        reserve();

        given().when().get("/api/sailings/" + SAILING_ID)
                .then().body("passengerPlacesLeft", equalTo(899))
                .body("vehiclePlacesLeft", equalTo(139));
    }

    @Test
    void shouldGiveThePlacesBackWhenABookingIsCancelled() {
        String reference = reserve();

        given().when().post("/api/bookings/" + reference + "/cancel")
                .then().statusCode(200).body("status", equalTo("CANCELLED"));

        given().when().get("/api/sailings/" + SAILING_ID)
                .then().body("passengerPlacesLeft", equalTo(900))
                .body("vehiclePlacesLeft", equalTo(140));
    }

    @Test
    void shouldAnswerNotFoundWhenTheBookingIsNotKnown() {
        given().when().get("/api/bookings/FF-9999")
                .then().statusCode(404)
                .body("errors[0]", containsString("no booking"));
    }

    @Test
    void shouldAnswerNotFoundWhenTheSailingIsNotKnown() {
        given().when().get("/api/sailings/no-such-sailing")
                .then().statusCode(404)
                .body("errors[0]", containsString("no sailing"));
    }

    @Test
    void shouldAnswerBadRequestWithTheErrorsWhenTheBodyIsNotJson() {
        given().contentType("application/json").body("a booking, please")
                .when().post("/api/bookings")
                .then().statusCode(400)
                .body("errors", hasSize(1));
    }

    @Test
    void shouldCancelTheBookingsOnTheSailingWhenOpenMeteoReportsAStorm() {
        String reference = reserve();
        weatherIs("storm-marine.json", "storm-forecast.json");

        given().when().post("/api/admin/sailings/" + SAILING_ID + "/weather-check")
                .then().statusCode(200).body("status", equalTo("CANCELLED"));

        given().when().get("/api/bookings/" + reference)
                .then().body("status", equalTo("CANCELLED"));
    }

    @Test
    void shouldLeaveTheBookingsAloneWhenOpenMeteoReportsACalmDay() {
        String reference = reserve();
        weatherIs("calm-marine.json", "calm-forecast.json");

        given().when().post("/api/admin/sailings/" + SAILING_ID + "/weather-check")
                .then().statusCode(200).body("status", equalTo("SAILS"));

        given().when().get("/api/bookings/" + reference)
                .then().body("status", equalTo("RESERVED"));
    }

    private String reserve() {
        return given().contentType("application/json").body(ONE_ADULT_WITH_A_CAR)
                .when().post("/api/bookings")
                .then().statusCode(201).extract().path("reference");
    }

    /** OpenMeteoWeatherFeedIT checks the requests; here any request for the day gets the recording. */
    private static void weatherIs(String marine, String forecast) {
        openMeteo.stubFor(get(urlPathEqualTo("/v1/marine")).willReturn(recorded(marine)));
        openMeteo.stubFor(get(urlPathEqualTo("/v1/forecast")).willReturn(recorded(forecast)));
    }

    private static ResponseDefinitionBuilder recorded(String name) {
        try (InputStream source = BookingApiIT.class.getResourceAsStream("/wiremock/" + name)) {
            if (source == null) {
                throw new IllegalStateException("no recording called " + name);
            }
            return aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                    .withBody(new String(source.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException failure) {
            throw new IllegalStateException("could not read the recording " + name, failure);
        }
    }
}
