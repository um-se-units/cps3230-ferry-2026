package mt.edu.um.cps3230.ferry.browser;

import static mt.edu.um.cps3230.ferry.browser.RunningApplication.DATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.openqa.selenium.support.ui.ExpectedConditions.textToBePresentInElementLocated;
import static org.openqa.selenium.support.ui.ExpectedConditions.urlContains;

import java.time.Duration;
import java.util.List;
import mt.edu.um.cps3230.ferry.domain.Sailing;
import mt.edu.um.cps3230.ferry.domain.Terminal;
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
 * {@code search-legacy.html}, the kiosks' search page, once it has been given
 * the same identifiers as {@code index.html}. The page still shows its results
 * a moment after the API has answered, so a test that looked straight after
 * pressing Search would find no rows. Each search waits explicitly, for at
 * most {@link #WAIT}, for the summary that says the results are in: no
 * {@code Thread.sleep}, and no longer than the page takes.
 */
class KioskSearchPageIT {

    private static final Duration WAIT = Duration.ofSeconds(5);

    private static final Sailing MORNING = new Sailing("2026-10-06-0745-CIRKEWWA", Terminal.CIRKEWWA,
            Terminal.MGARR, DATE.atTime(7, 45), 900, 140);
    private static final Sailing NOON = new Sailing("2026-10-06-1200-CIRKEWWA", Terminal.CIRKEWWA,
            Terminal.MGARR, DATE.atTime(12, 0), 900, 140);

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
    void startTheApplicationAndOpenThePage() {
        application = RunningApplication.with(MORNING, NOON);
        browser.get(application.url("search-legacy.html"));
    }

    @AfterEach
    void stopTheApplication() {
        application.close();
    }

    @Test
    void shouldShowNoRowsWhenTheResultsAreStillOnTheirWay() {
        pressSearch();

        assertThat(browser.findElements(By.cssSelector("[data-testid='result-row']"))).isEmpty();
        assertThat(browser.findElement(By.id("results-summary")).getText()).isEqualTo("Searching.");
    }

    @Test
    void shouldListThatDaysSailingsWhenTheResultsHaveArrived() {
        pressSearch();
        waitForTheResults();

        List<String> departures = browser.findElements(By.cssSelector("[data-testid='row-departs']")).stream()
                .map(WebElement::getText)
                .toList();
        assertThat(departures).containsExactly("2026-10-06 07:45", "2026-10-06 12:00");
    }

    @Test
    void shouldOpenTheBookingPageForThatSailingWhenItsBookButtonIsPressed() {
        pressSearch();
        waitForTheResults();

        browser.findElement(By.cssSelector("[data-sailing-id='" + NOON.id() + "']"))
                .findElement(By.cssSelector("[data-testid='row-book-button']"))
                .click();

        new WebDriverWait(browser, WAIT).until(urlContains("book.html?sailing=" + NOON.id()));
    }

    private void pressSearch() {
        Chrome.setDate(browser, browser.findElement(By.id("search-date")), DATE);
        new Select(browser.findElement(By.id("search-from"))).selectByValue(Terminal.CIRKEWWA.name());
        browser.findElement(By.id("search-button")).click();
    }

    private void waitForTheResults() {
        new WebDriverWait(browser, WAIT).until(textToBePresentInElementLocated(By.id("results-summary"),
                "sailings found"));
    }
}
