package mt.edu.um.cps3230.ferry.browser;

import static mt.edu.um.cps3230.ferry.browser.RunningApplication.DATE;
import static mt.edu.um.cps3230.ferry.browser.RunningApplication.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.openqa.selenium.support.ui.ExpectedConditions.textToBe;
import static org.openqa.selenium.support.ui.ExpectedConditions.textToBePresentInElementLocated;
import static org.openqa.selenium.support.ui.ExpectedConditions.urlContains;
import static org.openqa.selenium.support.ui.ExpectedConditions.visibilityOfElementLocated;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import mt.edu.um.cps3230.ferry.domain.Booking;
import mt.edu.um.cps3230.ferry.domain.Passenger;
import mt.edu.um.cps3230.ferry.domain.Sailing;
import mt.edu.um.cps3230.ferry.domain.Terminal;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;

/**
 * {@code book.html} and {@code booking.html} in Chrome: the live price, a
 * booking held, paid for and confirmed, a card turned down, and a booking
 * called off. Each page asks the API for what it shows after it has loaded,
 * so the tests wait for what they expect to see rather than for a fixed time.
 */
class BookingPagesIT {

    private static final Duration WAIT = Duration.ofSeconds(5);

    private static final Sailing MORNING = new Sailing("2026-10-06-0745-CIRKEWWA", Terminal.CIRKEWWA,
            Terminal.MGARR, DATE.atTime(7, 45), 900, 140);

    private static WebDriver browser;
    private RunningApplication application;

    @BeforeAll
    static void openTheBrowser() {
        browser = Chrome.headless();
    }

    @AfterAll
    static void closeTheBrowser() {
        browser.quit();
    }

    @BeforeEach
    void startTheApplication() {
        application = RunningApplication.with(MORNING);
    }

    @AfterEach
    void stopTheApplication() {
        application.close();
    }

    @Test
    void shouldShowThePriceOfOneAdultWhenTheirDateOfBirthIsGiven() {
        openTheBookingPageFor(MORNING);

        describeTheFirstPassenger("Anna", LocalDate.of(1990, 4, 5));

        waitFor(textToBe(By.id("quote-amount"), "€4.65"));
    }

    @Test
    void shouldAddTheVehicleToThePriceWhenTheVehicleIsTicked() {
        openTheBookingPageFor(MORNING);
        describeTheFirstPassenger("Anna", LocalDate.of(1990, 4, 5));
        waitFor(textToBe(By.id("quote-amount"), "€4.65"));

        browser.findElement(By.id("vehicle-toggle")).click();

        waitFor(textToBe(By.id("quote-amount"), "€20.35"));
    }

    @Test
    void shouldConfirmTheBookingWhenThePlacesAreHeldAndPaidFor() {
        openTheBookingPageFor(MORNING);
        describeTheFirstPassenger("Anna", LocalDate.of(1990, 4, 5));
        browser.findElement(By.id("contact-email")).sendKeys("anna@example.com");

        browser.findElement(By.id("reserve-button")).click();
        waitFor(visibilityOfElementLocated(By.id("payment-section")));
        assertThat(browser.findElement(By.id("reserved-reference")).getText()).isEqualTo("FF-0001");

        browser.findElement(By.id("confirm-button")).click();
        waitFor(urlContains("booking.html?ref=FF-0001"));
        waitFor(textToBe(By.id("booking-status"), "CONFIRMED"));
        assertThat(browser.findElement(By.id("booking-passengers")).getText()).isEqualTo("Anna");
    }

    @Test
    void shouldSayWhyWhenTheCardIsTurnedDown() {
        openTheBookingPageFor(MORNING);
        describeTheFirstPassenger("Anna", LocalDate.of(1990, 4, 5));
        browser.findElement(By.id("contact-email")).sendKeys("anna@example.com");
        browser.findElement(By.id("reserve-button")).click();
        waitFor(visibilityOfElementLocated(By.id("payment-section")));

        WebElement card = browser.findElement(By.id("card-number"));
        card.clear();
        card.sendKeys("4111111111110000");
        browser.findElement(By.id("confirm-button")).click();

        waitFor(textToBePresentInElementLocated(By.id("book-errors"), "turned down"));
        assertThat(browser.getCurrentUrl()).contains("book.html");
    }

    @Test
    void shouldCallTheBookingOffWhenCancelIsPressed() {
        application.bookings().save(Booking.reservation("FF-9001", MORNING,
                List.of(new Passenger("Anna", LocalDate.of(1990, 4, 5), false)), Optional.empty(),
                "anna@example.com", NOW));
        browser.get(application.url("booking.html?ref=FF-9001"));
        waitFor(textToBe(By.id("booking-status"), "RESERVED"));

        browser.findElement(By.id("cancel-button")).click();

        waitFor(textToBe(By.id("booking-status"), "CANCELLED"));
        assertThat(browser.findElement(By.id("cancel-result")).getText())
                .isEqualTo("This booking has been called off.");
    }

    private void openTheBookingPageFor(Sailing sailing) {
        browser.get(application.url("book.html?sailing=" + sailing.id()));
        waitFor(textToBePresentInElementLocated(By.id("sailing-summary"), "passenger places left"));
    }

    /**
     * Fills in the page's first passenger row, whose fields are numbered 0. The
     * name ends with Tab, as a person moves on to the next field: leaving the
     * name field is a change the page asks for a new price on, and if the test
     * left it later, by clicking the vehicle box say, that request would race
     * the one the click sends, and the page shows whichever answer comes last.
     */
    private static void describeTheFirstPassenger(String name, LocalDate dateOfBirth) {
        browser.findElement(By.id("passenger-name-0")).sendKeys(name + Keys.TAB);
        Chrome.setDate(browser, browser.findElement(By.id("passenger-dob-0")), dateOfBirth);
    }

    private static void waitFor(Function<WebDriver, ?> condition) {
        new WebDriverWait(browser, WAIT).until(condition);
    }
}
