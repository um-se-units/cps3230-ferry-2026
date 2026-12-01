package mt.edu.um.cps3230.ferry.adapters.weather;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.github.tomakehurst.wiremock.client.MappingBuilder;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import mt.edu.um.cps3230.ferry.ports.Forecast;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * {@link OpenMeteoWeatherFeed} over HTTP, against WireMock standing in for
 * Open-Meteo with the answers recorded in {@code src/test/resources/wiremock}.
 *
 * <p>Each stub matches the whole request the adapter should make, its query
 * included, not just the path. A stub that answered any request could not
 * tell a right request from a wrong one: the adapter would get the recording
 * whatever it asked for, and every test would still pass.
 */
class OpenMeteoWeatherFeedIT {

    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2026, 10, 6, 7, 45);
    private static final String MARINE_PATH = "/v1/marine";
    private static final String FORECAST_PATH = "/v1/forecast";

    @RegisterExtension
    static WireMockExtension openMeteo = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private OpenMeteoWeatherFeed feed;

    @BeforeEach
    void pointTheAdapterAtWireMock() {
        feed = new OpenMeteoWeatherFeed(HttpClient.newHttpClient(),
                openMeteo.baseUrl() + MARINE_PATH, openMeteo.baseUrl() + FORECAST_PATH,
                OpenMeteoWeatherFeed.LATITUDE, OpenMeteoWeatherFeed.LONGITUDE);
    }

    @Test
    void shouldReadTheWavesAndTheGustsAtTheDepartureHourWhenTheDayIsCalm() {
        openMeteo.stubFor(waveHeights().willReturn(recorded(200, "calm-marine.json")));
        openMeteo.stubFor(windGusts().willReturn(recorded(200, "calm-forecast.json")));

        Forecast forecast = feed.forecastAt(DEPARTURE);

        assertThat(forecast).isEqualTo(new Forecast(0.41, 11.2));
    }

    @Test
    void shouldReadTheWavesAndTheGustsAtTheDepartureHourWhenThereIsAStorm() {
        openMeteo.stubFor(waveHeights().willReturn(recorded(200, "storm-marine.json")));
        openMeteo.stubFor(windGusts().willReturn(recorded(200, "storm-forecast.json")));

        Forecast forecast = feed.forecastAt(DEPARTURE);

        assertThat(forecast).isEqualTo(new Forecast(3.24, 76.2));
    }

    @Test
    void shouldAskForTheDayOfTheDepartureInMaltaTimeWhenAForecastIsNeeded() {
        openMeteo.stubFor(waveHeights().willReturn(recorded(200, "calm-marine.json")));
        openMeteo.stubFor(windGusts().willReturn(recorded(200, "calm-forecast.json")));

        feed.forecastAt(DEPARTURE);

        openMeteo.verify(1, requestFor(MARINE_PATH, "wave_height"));
        openMeteo.verify(1, requestFor(FORECAST_PATH, "wind_gusts_10m"));
    }

    @Test
    void shouldRefuseWhenOpenMeteoAnswersWithAServerError() {
        openMeteo.stubFor(waveHeights().willReturn(recorded(500, "server-error.json")));
        openMeteo.stubFor(windGusts().willReturn(recorded(200, "calm-forecast.json")));

        assertThatExceptionOfType(WeatherUnavailableException.class)
                .isThrownBy(() -> feed.forecastAt(DEPARTURE))
                .withMessageContaining("500");
    }

    @Test
    void shouldRefuseWhenTheAnswerIsNotTheJsonItExpects() {
        openMeteo.stubFor(waveHeights().willReturn(recorded(200, "calm-marine.json")));
        openMeteo.stubFor(windGusts().willReturn(recorded(200, "malformed-body.json")));

        assertThatExceptionOfType(WeatherUnavailableException.class)
                .isThrownBy(() -> feed.forecastAt(DEPARTURE));
    }

    @Test
    void shouldRefuseWhenTheConnectionIsDroppedHalfWay() {
        openMeteo.stubFor(waveHeights().willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        openMeteo.stubFor(windGusts().willReturn(recorded(200, "calm-forecast.json")));

        assertThatExceptionOfType(WeatherUnavailableException.class)
                .isThrownBy(() -> feed.forecastAt(DEPARTURE));
    }

    private static MappingBuilder waveHeights() {
        return requestMatching(MARINE_PATH, "wave_height");
    }

    private static MappingBuilder windGusts() {
        return requestMatching(FORECAST_PATH, "wind_gusts_10m");
    }

    /** The request the adapter should make for one measure on the day of {@link #DEPARTURE}. */
    private static MappingBuilder requestMatching(String path, String measure) {
        return get(urlPathEqualTo(path))
                .withQueryParam("latitude", equalTo(String.valueOf(OpenMeteoWeatherFeed.LATITUDE)))
                .withQueryParam("longitude", equalTo(String.valueOf(OpenMeteoWeatherFeed.LONGITUDE)))
                .withQueryParam("hourly", equalTo(measure))
                .withQueryParam("timezone", equalTo("Europe/Malta"))
                .withQueryParam("start_date", equalTo("2026-10-06"))
                .withQueryParam("end_date", equalTo("2026-10-06"));
    }

    private static RequestPatternBuilder requestFor(String path, String measure) {
        return getRequestedFor(urlPathEqualTo(path))
                .withQueryParam("hourly", equalTo(measure))
                .withQueryParam("timezone", equalTo("Europe/Malta"))
                .withQueryParam("start_date", equalTo("2026-10-06"))
                .withQueryParam("end_date", equalTo("2026-10-06"));
    }

    private static ResponseDefinitionBuilder recorded(int status, String name) {
        return aResponse()
                .withStatus(status)
                .withHeader("Content-Type", "application/json")
                .withBody(recording(name));
    }

    private static String recording(String name) {
        try (InputStream source = OpenMeteoWeatherFeedIT.class.getResourceAsStream("/wiremock/" + name)) {
            if (source == null) {
                throw new IllegalStateException("no recording called " + name);
            }
            return new String(source.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new IllegalStateException("could not read the recording " + name, failure);
        }
    }
}
