package mt.edu.um.cps3230.ferry.browser;

import java.time.LocalDate;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;

/** Chrome for the browser tests, and the one thing about it a test cannot do by typing. */
final class Chrome {

    private Chrome() {
    }

    /**
     * Chrome with no window. Selenium Manager, part of Selenium, finds the
     * Chrome on this computer and fetches the driver that matches it.
     */
    static WebDriver headless() {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--window-size=1280,1024");
        return new ChromeDriver(options);
    }

    /**
     * Puts a date in a date input. Chrome draws the date picker itself, in the
     * computer's own date format, so the keys a test would type depend on where
     * it runs. Setting the value, then sending the events that typing would
     * have sent, works the same everywhere.
     */
    static void setDate(WebDriver browser, WebElement input, LocalDate date) {
        ((JavascriptExecutor) browser).executeScript(
                "arguments[0].value = arguments[1];"
                        + "arguments[0].dispatchEvent(new Event('input', {bubbles: true}));"
                        + "arguments[0].dispatchEvent(new Event('change', {bubbles: true}));",
                input, date.toString());
    }
}
