package mt.edu.um.cps3230.ferry.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.io.TempDir;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;

/**
 * No browser is started here: a mock stands in for Chrome, and another for
 * what JUnit tells an extension about the test that has just run.
 */
class ScreenshotOnFailureTest {

    private static final byte[] PICTURE = {1, 2, 3};

    @TempDir
    private Path directory;

    @Test
    void shouldSaveAPictureNamedAfterTheTestWhenTheTestFailed(TestInfo thisTest) {
        WebDriver browser = browserShowing(PICTURE);
        ScreenshotOnFailure screenshots = new ScreenshotOnFailure(() -> browser, directory);

        screenshots.afterTestExecution(aTest(thisTest, new AssertionError("the price was wrong")));

        assertThat(directory.resolve(
                "ScreenshotOnFailureTest.shouldSaveAPictureNamedAfterTheTestWhenTheTestFailed.png"))
                .hasBinaryContent(PICTURE);
    }

    @Test
    void shouldSaveNothingWhenTheTestPassed(TestInfo thisTest) {
        WebDriver browser = browserShowing(PICTURE);
        ScreenshotOnFailure screenshots = new ScreenshotOnFailure(() -> browser, directory);

        screenshots.afterTestExecution(aTest(thisTest, null));

        assertThat(directory).isEmptyDirectory();
    }

    @Test
    void shouldNoteWhatWentWrongOnTheFailureWhenThePictureCannotBeTaken(TestInfo thisTest) {
        WebDriverException gone = new WebDriverException("the browser has gone");
        WebDriver browser = mock(WebDriver.class, withSettings().extraInterfaces(TakesScreenshot.class));
        when(((TakesScreenshot) browser).getScreenshotAs(OutputType.BYTES)).thenThrow(gone);
        ScreenshotOnFailure screenshots = new ScreenshotOnFailure(() -> browser, directory);
        AssertionError failure = new AssertionError("the price was wrong");

        screenshots.afterTestExecution(aTest(thisTest, failure));

        assertThat(failure.getSuppressed()).containsExactly(gone);
        assertThat(directory).isEmptyDirectory();
    }

    @Test
    void shouldNoteWhatWentWrongOnTheFailureWhenNoBrowserWasOpened(TestInfo thisTest) {
        ScreenshotOnFailure screenshots = new ScreenshotOnFailure(() -> null, directory);
        AssertionError failure = new AssertionError("the page never opened");

        screenshots.afterTestExecution(aTest(thisTest, failure));

        assertThat(failure.getSuppressed()).hasSize(1);
    }

    private static WebDriver browserShowing(byte[] picture) {
        WebDriver browser = mock(WebDriver.class, withSettings().extraInterfaces(TakesScreenshot.class));
        when(((TakesScreenshot) browser).getScreenshotAs(OutputType.BYTES)).thenReturn(picture);
        return browser;
    }

    /** What JUnit would say about this very test, had it ended with that failure, or with none. */
    private static ExtensionContext aTest(TestInfo test, Throwable failure) {
        ExtensionContext context = mock(ExtensionContext.class);
        when(context.getExecutionException()).thenReturn(Optional.ofNullable(failure));
        doReturn(test.getTestClass().orElseThrow()).when(context).getRequiredTestClass();
        when(context.getRequiredTestMethod()).thenReturn(test.getTestMethod().orElseThrow());
        return context;
    }
}
