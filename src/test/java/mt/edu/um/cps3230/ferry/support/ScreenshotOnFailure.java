package mt.edu.um.cps3230.ferry.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;

/**
 * Saves a picture of the page when a browser test fails, so that a failure on
 * a computer nobody is watching leaves something to look at. Register it in a
 * browser test class, next to the field that holds the browser:
 *
 * <pre>{@code
 * @RegisterExtension
 * ScreenshotOnFailure screenshots = new ScreenshotOnFailure(() -> browser);
 * }</pre>
 *
 * <p>The picture is a PNG named after the test,
 * {@code target/screenshots/SearchPageIT.shouldListTheSailings.png}. A test
 * that runs more than once keeps the picture of its last failure.
 *
 * <p>JUnit calls {@link #afterTestExecution} straight after the test method,
 * before any {@code @AfterEach} method, so the page is still as the test left
 * it. A test that passed leaves no picture.
 */
public final class ScreenshotOnFailure implements AfterTestExecutionCallback {

    /** Where the pictures go, unless the second constructor says otherwise. */
    public static final Path DIRECTORY = Path.of("target", "screenshots");

    private final Supplier<? extends WebDriver> browser;
    private final Path directory;

    /**
     * Takes the browser through a supplier, not as a value, because this
     * object is often made before the browser is opened: always, when it is
     * held in a static field or the browser is opened in {@code @BeforeEach}.
     */
    public ScreenshotOnFailure(Supplier<? extends WebDriver> browser) {
        this(browser, DIRECTORY);
    }

    /** As above, with the pictures kept somewhere else. */
    public ScreenshotOnFailure(Supplier<? extends WebDriver> browser, Path directory) {
        this.browser = browser;
        this.directory = directory;
    }

    @Override
    public void afterTestExecution(ExtensionContext context) {
        Throwable failure = context.getExecutionException().orElse(null);
        if (failure == null) {
            return;
        }
        try {
            byte[] png = ((TakesScreenshot) browser.get()).getScreenshotAs(OutputType.BYTES);
            Files.createDirectories(directory);
            Files.write(directory.resolve(nameOf(context) + ".png"), png);
        } catch (IOException | RuntimeException problem) {
            // The test has already failed, and that failure is the one to read. Whatever
            // stopped the picture (no browser, a browser that has gone, a full disk) is
            // added to its stack trace as a note, and does not take its place.
            failure.addSuppressed(problem);
        }
    }

    private static String nameOf(ExtensionContext context) {
        return context.getRequiredTestClass().getSimpleName() + "."
                + context.getRequiredTestMethod().getName();
    }
}
