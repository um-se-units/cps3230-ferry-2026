# Week 7: integration testing

Every test so far has run the domain on its own, with a fake standing in for
each thing it talks to: the database, the payment provider, the weather
service. A fake behaves the way its author believes the real thing behaves,
and a unit test can only ever confirm that belief. This week you test the
places where the application meets the real things: the SQL in the two JDBC
adapters, the JSON API over HTTP, and the Open-Meteo adapter over HTTP,
against a stand-in server that you program from inside the test.

Such tests need more setting up than a unit test and run more slowly, so the
build keeps them apart. They are named differently and run in a phase of
their own, after the jar is built.

## What arrives this week

| File | What it is |
|---|---|
| `practicals/week-07.md` | This sheet |
| `pom.xml` | One addition, to the `check-week-07` profile, so that this week's self check runs your integration tests by itself |

```bash
git pull
mvn verify
```

If you have edited `pom.xml` yourself, `git pull` merges the addition into
your copy; it touches only the `check-week-07` profile.

## What you already have

Everything you test this week has been in the repository since week 1.

| What | Where |
|---|---|
| `JdbcSailingRepository`, `JdbcBookingRepository` | `adapters/jdbc`: plain JDBC, the SQL in each class |
| `Database` | `adapters/jdbc`: opens an H2 database and puts `schema.sql` in it |
| `Routes` | `web`: the JSON API, built on Javalin; `Main` shows how it is wired |
| `OpenMeteoWeatherFeed` | `adapters/weather`: reads the waves and the wind gusts from Open-Meteo |
| Recorded Open-Meteo answers | `src/test/resources/wiremock`, described in the `README.md` there |
| REST Assured | sends HTTP requests from a test and checks the answers |
| WireMock | an HTTP server a test programs: which requests to expect, what to answer |
| Testcontainers | starts a database in Docker for a test; only with the `postgres` profile |

The README's section "The API" lists every request the application answers.

## Unit tests and integration tests in the build

| | Unit tests | Integration tests |
|---|---|---|
| Class names | end in `Test` | end in `IT` |
| Run by | Surefire, in the `test` phase | Failsafe, in the `integration-test` phase, after `package` |
| Run with | `mvn verify` | `mvn verify -Pintegration` |

```bash
mvn verify -Pintegration
```

Failsafe runs your integration tests against the packaged jar,
`target/ferry.jar`, not against the loose classes. When one fails, Failsafe
does not stop the build there: it records the failure, lets the
`post-integration-test` phase run, and fails the build in its `verify` goal.

- Why would a build want `post-integration-test` to run even after a test has
  failed? What might a project start before its integration tests that it has
  to stop afterwards?
- `mvn test` never runs a class whose name ends in `IT`. Why is that useful
  while you work on the domain?

## Where your tests go

Put each integration test in the same package as the class it tests, under
`src/test/java`, with a name ending in `IT`:

| Class under test | Your test |
|---|---|
| `adapters/jdbc/JdbcBookingRepository` | `adapters/jdbc/JdbcBookingRepositoryIT` |
| `adapters/jdbc/JdbcSailingRepository` | `adapters/jdbc/JdbcSailingRepositoryIT` |
| `web/Routes`, through HTTP | `web/BookingApiIT` |
| `adapters/weather/OpenMeteoWeatherFeed` | `adapters/weather/OpenMeteoWeatherFeedIT` |

Name each test `should...When...`, as before.

## Tasks

### 1. The database

An H2 database in memory starts empty and needs no installing. Give each test
one of its own:

```java
DataSource database = Database.inMemory("bookings-" + UUID.randomUUID());
Database.applySchema(database);
JdbcSailingRepository sailings = new JdbcSailingRepository(database);
JdbcBookingRepository bookings = new JdbcBookingRepository(database);
```

A booking refers to its sailing, so save the sailing first.

Write `JdbcBookingRepositoryIT` and `JdbcSailingRepositoryIT`. Between them,
check at least:

1. **What goes in comes out.** Save a sailing, and a booking with every part
   filled in: two passengers, one of them a Gozo resident, a vehicle, a
   payment reference. Read each back and compare it with what you saved, as a
   whole. Then a booking with no vehicle and no payment.
2. **Saving again replaces.** A booking moves through its lifecycle by being
   saved again with a new status. Save a reservation, then its confirmed
   version, then its cancelled one, and read back what is stored: the status,
   the payment reference, and each passenger once.
3. **The search.** `search` returns the sailings leaving one terminal on one
   date. Put sailings on two dates and from both terminals in the database,
   and check which ones come back.
4. **What takes up places.** The search counts what is booked on each sailing,
   in SQL. Read the Javadoc of `SailingRepository.search` and the two `COUNT`
   queries in `JdbcSailingRepository`, then check each case they decide: a
   reservation being held, a paid booking reserved long ago, a cancelled
   booking, a reservation made before `reservationsHeldSince`, and a booking
   on another sailing that day. Count the vehicles as well as the passengers.

Then answer:

- What does `JdbcBookingRepository.save` do with a booking for a sailing that
  is not in the database? Which line of `schema.sql` decides it? Write the
  test.
- `Database.inMemory` keeps a database for as long as the JVM runs, and two
  calls with the same name reach the same database. What would go wrong if
  every test used `Database.inMemory("ferry")`? Would every run of the class
  go wrong in the same way?
- `InMemorySailingRepository` answers the same `search` in Java. Pick one of
  your tests from point 4. Could a mistake in the SQL it checks ever show up
  in a unit test that uses the fake?

### 2. The API over HTTP

Write `BookingApiIT`, which starts the whole application and talks to it over
HTTP. Read `Main` first: it builds every adapter, hands them to the services,
and the services to `Routes`. Build the application the same way in your
test, with four differences, so that every answer is known in advance:

| `Main` uses | Your test uses |
|---|---|
| the system clock | `Clock.fixed(...)`, in `MaltaTime.ZONE` |
| random references | numbered ones, such as `FF-0001` |
| a database that lives as long as the application | `Database.inMemory` with a name of its own, as in task 1 |
| notifications written to a file | `InMemoryNotificationGateway` |

Keep the real JDBC adapters: they are part of what this test is for. For the
weather, use `FixedWeatherFeed` until task 3 shows you WireMock.

Start the application before each test and stop it after:

```java
app = new Routes(bookingService, search, sailings, cancellations, prices).toJavalin();
app.start(0);
RestAssured.port = app.port();
```

```java
app.stop();
RestAssured.reset();
```

A request and its checks, with REST Assured:

```java
given().contentType("application/json").body(oneAdult)
        .when().post("/api/bookings")
        .then().statusCode(201)
        .body("status", equalTo("RESERVED"))
        .body("priceCents", equalTo(465));
```

`given` comes from `io.restassured.RestAssured`, and `equalTo` from
`org.hamcrest.Matchers`, both as static imports.

Check at least:

- **Status codes**, as the README promises them: `201` for a booking made,
  `200` for the rest that works, `400` with `{"errors": [...]}` for a request
  the application refuses, and `404` for a booking reference or a sailing id
  it does not know.
- **Times**: every time in an answer is ISO 8601 in Malta local time, with its
  offset. Check the whole string, offset included: a sailing at 07:45 on
  6 October 2026 is `2026-10-06T07:45:00+02:00`.
- **The database in between**: a booking made with one request is read back
  with another, every part of it; a confirmed booking stays confirmed when
  it is read back.
- **Places**: holding a booking takes places off its sailing, and cancelling
  it gives them back. `GET /api/sailings/{id}` reports both.

Then answer:

- Why does the test start the application on port `0` rather than on 8080?
- Post a body that is not JSON at all. What status and body come back, and
  which part of `Routes` produced them?
- Your API test and your tests from task 1 both check places being given
  back. Which of them would tell you more about where a mistake is?

### 3. Open-Meteo, without Open-Meteo

A test that called the real Open-Meteo would fail whenever the service was
down or slow, and could never ask for a storm. WireMock plays the service
instead. Register it in the test class, so that it starts on a free port and
forgets its stubs between tests, and point the adapter at it:

```java
@RegisterExtension
static WireMockExtension openMeteo = WireMockExtension.newInstance()
        .options(wireMockConfig().dynamicPort())
        .build();
```

```java
feed = new OpenMeteoWeatherFeed(HttpClient.newHttpClient(),
        openMeteo.baseUrl() + "/v1/marine", openMeteo.baseUrl() + "/v1/forecast",
        OpenMeteoWeatherFeed.LATITUDE, OpenMeteoWeatherFeed.LONGITUDE);
```

Then tell WireMock what to answer:

```java
openMeteo.stubFor(get(urlPathEqualTo("/v1/marine"))
        .willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody(recording("calm-marine.json"))));
```

`get`, `urlPathEqualTo`, `aResponse` and the rest come from
`com.github.tomakehurst.wiremock.client.WireMock`, and `wireMockConfig` from
`com.github.tomakehurst.wiremock.core.WireMockConfiguration`, as static
imports. `recording` is yours to write: it reads
`/wiremock/calm-marine.json` from the test class path, with
`getResourceAsStream`, as a string. The recordings were made on 6 October 2026.

Write `OpenMeteoWeatherFeedIT`:

1. **Calm and storm.** Ask for the forecast for a 07:45 departure on the day
   of the recordings, once with the calm pair and once with the storm pair.
   First find, in the recordings, which hour's readings the adapter should
   use for 07:45, and what they are. Then check the whole forecast.
2. **The request.** The stub above answers any request to its path, whatever
   it asks for. Make your stubs match the whole request the adapter should
   make, with `withQueryParam`: the latitude, the longitude, the measure, the
   time zone and the day. A request that does not match then gets WireMock's
   `404`, and your test fails. You can also check afterwards what was asked
   for, with `openMeteo.verify(...)`.
3. **Failures.** Open-Meteo answering `500` (`server-error.json`), an answer
   that is not the JSON the adapter expects (`malformed-body.json`), and a
   connection dropped half way (`aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)`).
   What does the adapter do in each case? Check it.
4. **End to end.** In `BookingApiIT`, swap `FixedWeatherFeed` for
   `OpenMeteoWeatherFeed` pointed at WireMock, as above. Hold a booking on a
   sailing that day, give WireMock the storm recordings, and send
   `POST /api/admin/sailings/{id}/weather-check`. What happens to the booking?
   Then the same with the calm recordings.

Then answer:

- With a stub that matches only the path, which mistakes in the adapter's
  request could your tests never notice?
- Open-Meteo answers in whichever time zone it is asked for, and in GMT when
  it is asked for none. If the adapter forgot to ask for `Europe/Malta`, which
  reading would a 07:45 departure on 6 October get?
- Give one stub a fixed delay of a few seconds, with `withFixedDelay`. How
  long does the adapter wait for an answer? What would that mean for the
  weather check if Open-Meteo stopped answering?
- Repeat the end to end test with WireMock answering `500` to both requests.
  What status and body does the weather check answer? Compare them with what
  the README says about failed requests. Write down what you would change and
  why; leave `Routes` as it is.

### 4. PostgreSQL (optional, needs Docker)

`schema.sql` promises to run unchanged on PostgreSQL. The `postgres` profile
puts Testcontainers and the PostgreSQL driver on the test class path, and
Testcontainers starts PostgreSQL in Docker for your tests:

```bash
mvn verify -Pintegration,postgres
```

Without the profile those libraries are missing, so a test that imported them
would stop the ordinary build from compiling. A Testcontainers JDBC URL avoids
that: it starts the container the first time something connects to it, and
needs nothing from Testcontainers at compile time.

```java
String url = "jdbc:tc:postgresql:17-alpine:///ferry?TC_DAEMON=true";
Connection connection = DriverManager.getConnection(url);
```

- The adapters want a `javax.sql.DataSource`, and `Database` only makes H2
  ones. Write a small `DataSource` of your own whose `getConnection()` returns
  `DriverManager.getConnection(url)`; the methods your tests never call can
  throw `UnsupportedOperationException`.
- Skip the class when the profile is off: in a `@BeforeAll`, use
  `assumeTrue` on whether `org.testcontainers.jdbc.ContainerDatabaseDriver`
  can be loaded.
- Run a few of your task 1 tests against PostgreSQL. `TC_DAEMON=true` keeps
  one container for the whole run, so rows saved by one test are still there
  in the next. How do your tests deal with that?
- Does `schema.sql` keep its promise?

### 5. Look back

- Which of the mistakes your integration tests can catch would a unit test
  with fakes also have caught? Which would a fake hide, by being right where
  the adapter is wrong?
- Compare how long `mvn verify` and `mvn verify -Pintegration` take. Which of
  this week's tests would you run on every build, and which less often?
- The README says a refused request answers `400` and an unknown reference
  `404`. Which of your tests would fail if the API answered `400` for both?
  Would any unit test?

## Self check

```bash
mvn verify -Pcheck -Dweek=07
```

As in week 3, the self check does not test the application: it tests your
tests. It runs your unit tests, then Failsafe runs your integration tests
(every class under `src/test/java/mt/edu/um/cps3230/ferry` whose name ends in
`IT`), and then the reference suite runs them again:

1. Twice against the real classes. Every test has to pass both times. A test
   that fails the second time usually found rows left behind by the first, in
   a database another test also used.
2. Once against each of six copies of application classes, each copy with
   one fault planted in it: two in the JDBC adapters, two in the API, two in
   the Open-Meteo adapter. For each copy, at least one of your tests has to
   fail. A copy that gets through is reported with its class and the rule it
   gets wrong, though not with the fault itself:

```
[ERROR]   Week07ReferenceIT.shouldFailAgainstACopyWhenTheWrongBookingsTakeUpPlaces:76->assertCaught:105 none of your 32 integration tests failed against a copy of JdbcSailingRepository with a fault in which bookings take up places on a sailing. Add an integration test that this copy would fail.
```

You do not need `-Pintegration` as well: the self check runs Failsafe itself.
Your PostgreSQL tests from task 4 are skipped unless you add `-Ppostgres`, and
the self check does not need them.
