package mt.edu.um.cps3230.ferry.browser;

import static mt.edu.um.cps3230.ferry.browser.RunningApplication.DATE;
import static mt.edu.um.cps3230.ferry.browser.RunningApplication.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.openqa.selenium.support.ui.ExpectedConditions.textToBePresentInElementLocated;
import static org.openqa.selenium.support.ui.ExpectedConditions.urlContains;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import mt.edu.um.cps3230.ferry.domain.Booking;
import mt.edu.um.cps3230.ferry.domain.Passenger;
import mt.edu.um.cps3230.ferry.domain.Sailing;
import mt.edu.um.cps3230.ferry.domain.Terminal;
import mt.edu.um.cps3230.ferry.domain.Vehicle;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

/**
 * {@code index.html} in Chrome. Every element the tests reach has an
 * {@code id} or a {@code data-testid}, so no locator depends on where an
 * element sits on the page or on what it says. The results arrive after a
 * request to the API, so every search waits, explicitly, for the summary
 * that says they are in.
 */
class SearchPageIT {

    private static final Duration WAIT = Duration.ofSeconds(5);

    private static final Sailing MORNING = sailing("2026-10-06-0745-CIRKEWWA", Terminal.CIRKEWWA, 7, 45, 900);
    private static final Sailing NOON = sailing("2026-10-06-1200-CIRKEWWA", Terminal.CIRKEWWA, 12, 0, 900);
    private static final Sailing BACK = sailing("2026-10-06-0830-MGARR", Terminal.MGARR, 8, 30, 900);
    private static final Sailing ONE_PLACE = sailing("2026-10-06-1800-CIRKEWWA", Terminal.CIRKEWWA, 18, 0, 1);

    private static final Passenger ANNA = new Passenger("Anna", LocalDate.of(1990, 4, 5), false);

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
        application = RunningApplication.with(MORNING, NOON, BACK, ONE_PLACE);
    }

    @AfterEach
    void stopTheApplication() {
        application.close();
    }

    @Test
    void shouldListThatDaysSailingsFromCirkewwaWhenTheDayIsSearched() {
        search(DATE, Terminal.CIRKEWWA);

        assertThat(cells("row-departs"))
                .containsExactly("2026-10-06 07:45", "2026-10-06 12:00", "2026-10-06 18:00");
    }

    @Test
    void shouldListTheSailingsFromMgarrWhenMgarrIsChosen() {
        search(DATE, Terminal.MGARR);

        assertThat(cells("row-departs")).containsExactly("2026-10-06 08:30");
        assertThat(cells("row-route")).containsExactly("Mġarr to Ċirkewwa");
    }

    @Test
    void shouldSayHowManySailingsWereFoundWhenTheResultsArrive() {
        search(DATE, Terminal.CIRKEWWA);

        assertThat(browser.findElement(By.id("results-summary")).getText()).isEqualTo("3 sailings found.");
    }

    @Test
    void shouldShowThePlacesLeftWhenABookingHoldsSome() {
        application.bookings().save(Booking.reservation("FF-9001", MORNING, List.of(ANNA, ANNA),
                Optional.of(new Vehicle("ABC 123")), "anna@example.com", NOW));

        search(DATE, Terminal.CIRKEWWA);

        WebElement morning = rowFor(MORNING);
        assertThat(cellIn(morning, "row-passenger-places")).isEqualTo("898");
        assertThat(cellIn(morning, "row-vehicle-places")).isEqualTo("139");
    }

    @Test
    void shouldShowFullInsteadOfALinkWhenNoPlaceIsLeft() {
        application.bookings().save(Booking.reservation("FF-9001", ONE_PLACE, List.of(ANNA),
                Optional.empty(), "anna@example.com", NOW));

        search(DATE, Terminal.CIRKEWWA);

        WebElement full = rowFor(ONE_PLACE);
        assertThat(full.findElements(By.cssSelector("[data-testid='row-full']"))).hasSize(1);
        assertThat(full.findElements(By.cssSelector("[data-testid='row-book-link']"))).isEmpty();
    }

    @Test
    void shouldOpenTheBookingPageForThatSailingWhenItsLinkIsFollowed() {
        search(DATE, Terminal.CIRKEWWA);

        rowFor(NOON).findElement(By.cssSelector("[data-testid='row-book-link']")).click();

        new WebDriverWait(browser, WAIT).until(urlContains("book.html?sailing=" + NOON.id()));
    }

    private void search(LocalDate date, Terminal from) {
        browser.get(application.url("index.html"));
        Chrome.setDate(browser, browser.findElement(By.id("search-date")), date);
        new Select(browser.findElement(By.id("search-from"))).selectByValue(from.name());
        browser.findElement(By.id("search-button")).click();
        new WebDriverWait(browser, WAIT).until(textToBePresentInElementLocated(By.id("results-summary"),
                "sailings found"));
    }

    private static List<String> cells(String testId) {
        return browser.findElements(By.cssSelector("[data-testid='" + testId + "']")).stream()
                .map(WebElement::getText)
                .toList();
    }

    private static WebElement rowFor(Sailing sailing) {
        return browser.findElement(By.cssSelector("[data-sailing-id='" + sailing.id() + "']"));
    }

    private static String cellIn(WebElement row, String testId) {
        return row.findElement(By.cssSelector("[data-testid='" + testId + "']")).getText();
    }

    private static Sailing sailing(String id, Terminal from, int hour, int minute, int passengerCapacity) {
        LocalDateTime departure = DATE.atTime(hour, minute);
        return new Sailing(id, from, from.opposite(), departure, passengerCapacity, 140);
    }
}
