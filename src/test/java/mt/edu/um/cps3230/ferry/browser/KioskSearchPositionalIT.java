package mt.edu.um.cps3230.ferry.browser;

import static mt.edu.um.cps3230.ferry.browser.RunningApplication.DATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.openqa.selenium.support.ui.ExpectedConditions.numberOfElementsToBe;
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
 * The kiosks' search page reached the way the page as it arrived allowed:
 * by element names, positions and text, with no identifiers. It passes on the
 * page with identifiers too, because adding them moved nothing. It is kept
 * for comparing with {@link KioskSearchPageIT}: each locator below says what
 * it depends on, and task 5 of the sheet breaks each kind in turn.
 */
class KioskSearchPositionalIT {

    private static final Duration WAIT = Duration.ofSeconds(5);

    /** The only input, the only select and the first button in the only form. */
    private static final By DATE_INPUT = By.cssSelector("form input");
    private static final By DIRECTION = By.cssSelector("form select");
    private static final By SEARCH_BUTTON = By.cssSelector("form button");
    /** Every row of the only table body. */
    private static final By ROWS = By.cssSelector("tbody tr");
    /** The button in the fifth cell of the row whose first cell shows 12:00. */
    private static final By NOON_BOOK_BUTTON = By.xpath("//tbody/tr[td[1][contains(., '12:00')]]/td[5]/button");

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

        assertThat(browser.findElements(ROWS)).isEmpty();
    }

    @Test
    void shouldListThatDaysSailingsWhenTheResultsHaveArrived() {
        pressSearch();
        new WebDriverWait(browser, WAIT).until(numberOfElementsToBe(ROWS, 2));

        List<String> departures = browser.findElements(ROWS).stream()
                .map(row -> row.findElement(By.xpath("td[1]")).getText())
                .toList();
        assertThat(departures).containsExactly("2026-10-06 07:45", "2026-10-06 12:00");
    }

    @Test
    void shouldOpenTheBookingPageForThatSailingWhenItsBookButtonIsPressed() {
        pressSearch();
        WebElement book = new WebDriverWait(browser, WAIT)
                .until(driver -> driver.findElements(NOON_BOOK_BUTTON).stream().findFirst().orElse(null));

        book.click();

        new WebDriverWait(browser, WAIT).until(urlContains("book.html?sailing=" + NOON.id()));
    }

    private void pressSearch() {
        Chrome.setDate(browser, browser.findElement(DATE_INPUT), DATE);
        new Select(browser.findElement(DIRECTION)).selectByValue(Terminal.CIRKEWWA.name());
        browser.findElement(SEARCH_BUTTON).click();
    }
}
