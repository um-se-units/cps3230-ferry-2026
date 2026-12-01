package mt.edu.um.cps3230.ferry.adapters.weather;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.http.HttpClient;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.TimeUnit;
import mt.edu.um.cps3230.ferry.ports.Forecast;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * The adapter against the real Open-Meteo, to find out whether the service
 * still answers the way the recordings say it does. It needs the network and
 * a service that is up, which no ordinary build should depend on, so it runs
 * only when asked for:
 *
 * <pre>mvn verify -Pintegration -Dferry.live=true</pre>
 *
 * <p>Without the switch it is skipped. A failure here says that the service
 * has changed, or is down, and that the recordings may need making again; it
 * says nothing about the code.
 *
 * <p>The adapter sets no timeout of its own, so a service that never answers
 * would keep this test waiting for as long as the connection stays open. The
 * test runs on a thread of its own and gives up after {@link #SECONDS_ALLOWED}
 * seconds; an answer normally takes about one.
 */
class OpenMeteoLiveIT {

    private static final int SECONDS_ALLOWED = 30;

    @Test
    @Timeout(value = SECONDS_ALLOWED, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void shouldReadAForecastInRangeWhenTheRealServiceIsAskedAboutTomorrow() {
        assumeTrue(Boolean.getBoolean("ferry.live"), "a live test: run with -Dferry.live=true");
        LocalDateTime tomorrowMorning = LocalDate.now(ZoneId.of("Europe/Malta")).plusDays(1).atTime(7, 45);

        Forecast forecast = new OpenMeteoWeatherFeed(HttpClient.newHttpClient()).forecastAt(tomorrowMorning);

        assertThat(forecast.waveHeightMetres()).isBetween(0.0, 15.0);
        assertThat(forecast.windGustKph()).isBetween(0.0, 250.0);
    }
}
