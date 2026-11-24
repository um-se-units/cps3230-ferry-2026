# Week 8: testing through the browser

Week 7 tested the API over HTTP. A customer never sees the API: they see
three pages in a browser, and the pages' JavaScript calls the API for them.
This week you drive those pages from tests, with Selenium WebDriver
controlling a real Chrome that has no window.

Two things decide whether a browser test is worth keeping. One is how it
finds things on the page, its **locators**: a locator that depends on how the
page happens to be laid out breaks whenever the layout changes, even when
nothing a customer cares about has. The other is how it **waits**: the pages
change after they have loaded, as answers come back from the API, and a test
that looks too early sees a page that is not finished.

## What arrives this week

| File | What it is |
|---|---|
| `src/main/resources/public/search-legacy.html` | The search page the terminal kiosks run. It searches as `index.html` does, but nothing on it has an `id` or a `data-testid`, and it shows its results a moment after the API has answered |
| `practicals/week-08.md` | This sheet |

The README says that every element you need to reach from a test has an `id`
and a `data-testid`. That holds for the three pages it lists. The kiosk page
is the exception, and it is the one production file you change this week:
in task 4 you give it identifiers.

```bash
git pull
mvn verify
```

## What you need

- **Google Chrome**, the ordinary installation. Selenium has been on the build
  since week 1, and the first time a test starts Chrome, Selenium Manager (part
  of Selenium) downloads the driver that matches your Chrome. That one time,
  it needs the network.
- **The `integration` profile.** A browser test starts the application and a
  browser, so it is an integration test: give each class a name ending in
  `IT`, put it under `src/test/java/mt/edu/um/cps3230/ferry/browser`, and run
  it with `mvn verify -Pintegration`.

## Chrome, the application and a page

Start Chrome once for each test class, without a window, and close it at the
end:

```java
private static WebDriver browser;

@BeforeAll
static void openTheBrowser() {
    ChromeOptions options = new ChromeOptions();
    options.addArguments("--headless=new", "--window-size=1280,1024");
    browser = new ChromeDriver(options);
}

@AfterAll
static void closeTheBrowser() {
    browser.quit();
}
```

To watch what a test does, leave out `--headless=new` while you work on it.

Start the application before each test as your `BookingApiIT` from week 7
does: the real JDBC adapters on a database of its own, a fixed clock, numbered
references, `Routes(...).toJavalin()` started on port `0`. Save the sailings
the test needs, on a date of your choosing, before the browser looks. Then
open a page:

```java
browser.get("http://localhost:" + app.port() + "/index.html");
```

**Dates.** Chrome draws a date input itself, in your computer's own date
format, so the keys a test would type into it depend on the computer the test
runs on. Set the value directly instead, and send the events that typing
would have sent; this is the only place on this sheet where a test reaches
past what a person could do:

```java
static void setDate(WebDriver browser, WebElement input, LocalDate date) {
    ((JavascriptExecutor) browser).executeScript(
            "arguments[0].value = arguments[1];"
                    + "arguments[0].dispatchEvent(new Event('input', {bubbles: true}));"
                    + "arguments[0].dispatchEvent(new Event('change', {bubbles: true}));",
            input, date.toString());
}
```

## Locators

Selenium finds elements with `browser.findElement(By...)`, or
`findElements` for all that match. Some ways of saying which element you mean,
from the kind that survives most changes to the kind that survives fewest:

| Locator | Depends on |
|---|---|
| `By.id("search-button")` | an identifier the page keeps for as long as the element means the same thing |
| `By.cssSelector("[data-testid='row-book-link']")` | an attribute that is there only for tests |
| `By.linkText("Book this sailing")`, or XPath on text | the words the page shows |
| `By.cssSelector("form button")`, `By.xpath("//tbody/tr[2]/td[5]/button")` | the page's structure: which element sits where |

A choice from a `<select>` goes through `new Select(element).selectByValue(...)`.

## Waiting

`findElement` looks once, at that moment. If what you want is not there yet,
it throws `NoSuchElementException`; `findElements` returns an empty list. A
test can wait in three ways:

| | How | What goes wrong |
|---|---|---|
| Sleep | `Thread.sleep(2000)` | always waits the full time, and still fails on a slower day |
| Implicit wait | `browser.manage().timeouts().implicitlyWait(...)` | every `findElement` waits until the element exists, but nothing waits for a text to change, and `findElements` waits the full time to tell you there are none |
| Explicit wait | `new WebDriverWait(browser, Duration.ofSeconds(5)).until(...)` | nothing, as long as you wait for the right thing |

An explicit wait checks its condition again and again, and stops as soon as it
holds, or fails when the time is up. `ExpectedConditions` has the common ones:

```java
new WebDriverWait(browser, Duration.ofSeconds(5))
        .until(ExpectedConditions.textToBePresentInElementLocated(
                By.id("results-summary"), "sailings found"));
```

Use explicit waits only, and do not turn on an implicit wait as well:
together they can wait far longer than either says.

## Tasks

### 1. The search page

Write `SearchPageIT`, for `index.html`. Use only `id`s and `data-testid`s.
Check at least:

- searching a day from Ċirkewwa lists that day's sailings from Ċirkewwa, in
  order of departure, and from Mġarr only Mġarr's;
- the summary says how many sailings were found;
- a booking saved before the search shows in the places left on its sailing;
- a sailing with no place left says `Full`, with no link to book it;
- following a sailing's link opens `book.html?sailing=` with that sailing's id.

Rows carry the sailing's id in `data-sailing-id`, which lets a test pick out
the row of one sailing without counting.

Then answer:

- Take out the wait in one test and read the rows straight after pressing
  Search. Run it several times. What happens, and why might it not happen
  every time?
- Which `ExpectedCondition` did you wait on? Why would waiting for the results
  table to be visible not do?

### 2. Booking through the pages

Write `BookingPagesIT`, for `book.html` and `booking.html`. Open
`book.html?sailing=` with a sailing's id; the page starts with one passenger
row, whose fields have the ids `passenger-name-0` and `passenger-dob-0`.
Check at least:

- the price shows `€4.65` once one adult's date of birth is in, and goes up
  by the vehicle fare when the vehicle box is ticked;
- holding the places shows the payment section with the booking's reference,
  and paying takes the browser to `booking.html`, where the booking is
  `CONFIRMED`;
- a card ending in `0000` keeps the browser on `book.html` and says why;
- on `booking.html?ref=`, for a booking saved before the test, pressing
  Cancel shows it `CANCELLED`.

Then answer:

- The price box shows `€0.00` from the moment the page loads. What does that
  mean for what your test waits on?
- Which of your checks in this task would your week 7 API tests have caught if
  they went wrong? Name one that only a browser test can catch.
- Write this sequence as a test: type the passenger's name and stay in the
  name field, set the date of birth, wait for `€4.65`, tick the vehicle box,
  and check for `€20.35`. Run it ten times. What happens? Read which events
  `book.html` asks for a price on, in `app.js`, and what leaving the name
  field does. Is the fault in the test or in the page, and what would a
  person using the page see? Change your test so that it passes every time,
  without a sleep, and leave `app.js` as it is.

### 3. The kiosk page as it is

Open the kiosk page in your own browser first: run `java -jar target/ferry.jar`,
go to <http://localhost:8080/search-legacy.html>, and search. Then write
`KioskSearchPositionalIT` against the page exactly as it arrived, without
changing it:

1. Find the date input, the direction, the Search button, the rows, and the
   Book button of one sailing, using only what the page offers: element names,
   positions, and text. Write each locator down.
2. Search, and count the rows straight after pressing Search. What do you
   find?
3. Make the test pass with `Thread.sleep`. What is the shortest sleep that
   passes every time on your computer? How long does the test take now?
4. Replace the sleep with an explicit wait. What do you wait for, and how long
   does the test take now?
5. Press the Book button of the 12:00 sailing and check where the browser
   goes. How did your locator choose the row?

### 4. Giving the kiosk page identifiers

Change `search-legacy.html` so that a test can reach everything it needs by
`id` or `data-testid`. Use the same names `index.html` uses, for the elements
and for the cells of each row, and give each row its sailing's id in
`data-sailing-id`, so that one set of locators works on both pages. The rows
are made by the script at the bottom of the page, so their attributes are set
there. Change nothing about what the page does or shows, the moment's delay
included.

Then write `KioskSearchPageIT`: the same checks as task 3, through the
identifiers, with explicit waits. Keep `KioskSearchPositionalIT` as it is, for
task 5.

### 5. Comparing locators

Make each of these changes to `search-legacy.html` in turn. After each, run
both kiosk test classes, note which tests fail, and undo the change before the
next.

| | Change |
|---|---|
| a | Add a `Duration` column between `Route` and `Passenger places left`, in the heading and in each row |
| b | Put a `Clear` button before the Search button |
| c | Rename the Search button to `Find sailings` |
| d | Wrap the table in a `<div>` |
| e | Show the sailings latest first |

Fill in a table with a row for each change and a column for each test class.

- Which changes broke tests in `KioskSearchPositionalIT`? Which broke tests in
  `KioskSearchPageIT`?
- For each test that failed: did the page stop doing something a customer
  needs, or did only its layout change? A good test fails in the first case
  and not in the second.
- Change e is different from the others. Why?
- Did any test pass for the wrong reason? Look at what each test clicked
  under change b.

Commit `search-legacy.html` with your identifiers, and none of the five
changes.

### 6. Look back

- Compare how long `mvn verify -Pintegration` takes now with how long it took
  in week 7. Which of your tests would you run on every change, and which less
  often?
- When a browser test fails, what does it tell you that a failing API test
  would not? What does it not tell you?
- Next week your tests run on GitHub Actions, on a computer with no screen,
  set up by someone else. What in your tests depends on the computer they run
  on?

## Self check

There is no self check this week. What you compare in task 5 depends on the
locators you chose in task 3, so there is no single right table. Bring your
table and your answers to task 5 to the practical session. Before then, make
sure `mvn verify -Pintegration` is green with all of your browser tests in it.
