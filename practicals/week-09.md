# Week 9: browser tests in a pipeline

Last week your browser tests ran on your own computer, when you asked for
them, and you could take `--headless=new` away and watch. This week they run
on every push, on a computer that GitHub starts for the purpose and throws
away when the job ends. Nobody watches it, it has no screen, and it is not set
up the way yours is.

That changes three things. A test can no longer lean on anything that only
your computer has. When a test fails, all you will ever know about the failure
is what the run kept, so the run has to keep enough. And a test that fails
only some of the time stops being a nuisance for one person and becomes a red
build for everyone who pushes.

## What arrives this week

| File | What it is |
|---|---|
| `ci-template.yml` | A GitHub Actions workflow, for you to copy into a repository of your own |
| `src/test/java/mt/edu/um/cps3230/ferry/support/ScreenshotOnFailure.java` | A JUnit extension that saves a picture of the page when a browser test fails |
| `src/test/java/mt/edu/um/cps3230/ferry/support/ScreenshotOnFailureTest.java` | Its unit tests, which `mvn verify` runs with the rest from now on |
| `src/test/java/mt/edu/um/cps3230/ferry/support/package-info.java` | One line saying what the package is for |
| `practicals/week-09.md` | This sheet |

```bash
git pull
mvn verify
```

## What you need

- **A GitHub account.** You have written GitHub Actions workflows before, so
  this sheet reads one with you and does not start from the beginning.
- **Your browser tests from week 8**, green on your own computer with
  `mvn verify -Pintegration`. If some are not, see to that first: a pipeline
  has nothing to add about a test that already fails at home.

## Reading the template

`ci-template.yml` is one job. Read it before you use it.

| Part | What it does |
|---|---|
| `on: push` | starts a run for every push, to any branch |
| `workflow_dispatch` | puts a "Run workflow" button on the Actions page, to start a run by hand |
| `runs-on: ubuntu-latest` | asks GitHub for a Linux computer, a runner, that exists for this job only |
| `actions/checkout` | fetches the commit that was pushed |
| `actions/setup-java` with `cache: maven` | installs JDK 21, and keeps the downloaded dependencies from one run for the next |
| `mvn -B -ntp verify -Pintegration` | what you run yourself: `-B` asks no questions, `-ntp` leaves the download progress out of the log |
| `actions/upload-artifact` with `if: always()` | keeps the Surefire and Failsafe reports, whether the build passed or failed |
| `actions/upload-artifact` with `if: failure()` | keeps `target/screenshots/`, when the build failed |

A step without an `if` is skipped once an earlier step has failed. The two
steps that keep things say when they run, because the time you most want them
is after a failure.

## Tasks

### 1. A repository of your own

Your work so far lives in your clone. Its `origin` is the course's
repository, which you can read and cannot push to. Create an empty,
**private** repository on GitHub, with no README, licence or `.gitignore` in
it, add it as a second remote, and push your work there:

```bash
git remote add mine https://github.com/YOUR-NAME/cps3230-ferry.git
git push mine main
```

Leave `origin` as it is. `git pull` goes on bringing each week from the
course's repository, and `git push mine main` sends your work to yours. Keep
the repository private: it holds your answers to every sheet so far.

If your work is already in a GitHub repository of your own, use that one.

### 2. The pipeline

Copy `ci-template.yml` to `.github/workflows/ci.yml` (two folders you will
have to make), commit it and push:

```bash
mkdir -p .github/workflows
cp ci-template.yml .github/workflows/ci.yml
git add .github/workflows/ci.yml
git commit -m "Run the build on every push"
git push mine main
```

If the push is refused with a message about the `workflow` scope, the access
token you push with may not change workflows: make one that has the
`workflow` scope, or push over SSH.

Open the Actions page of your repository and watch the run. If it is red,
that is your first finding of the week. Read the log before you change
anything, and work out what the runner lacks that your computer has.

Then answer, from the log and the run's page:

- Which lines of the log show your browser tests running? How many tests did
  Failsafe count, and is that the number you get on your own computer?
- Nothing in the workflow installs Chrome. Add a step to `ci.yml`, before the
  build, that runs `google-chrome --version`, and push. Which Chrome does the
  runner have, and which do you have? Selenium's version has been fixed in
  `pom.xml` since week 1 and Chrome's is fixed nowhere. What does that mean
  for a test that passes today?
- The second run of the pipeline has less to do than the first. Which step's
  log says why?
- Compare how long the browser tests take on the runner and on your computer.
  Which of your waits has the least to spare?
- Last week's look back asked what in your tests depends on the computer they
  run on. Which of the things you listed turned out to matter?
- Download the `test-reports` artifact from the run's page. What is in it
  that the log does not show?

### 3. Something to look at when a test fails

A failure on the runner leaves a message and a stack trace. The page the test
was looking at is gone with the runner. `ScreenshotOnFailure` keeps a picture
of it. Read the class, which is short, and its tests. Then register it in each
of your browser test classes, next to the field that holds the browser:

```java
@RegisterExtension
ScreenshotOnFailure screenshots = new ScreenshotOnFailure(() -> browser);
```

The field must not be `private`, or JUnit does not see it. Commit that and
push `main`: nothing has failed, so the run stays green and keeps no picture.

Now break a test on purpose, on a branch, so that `main` stays green:

```bash
git switch -c broken
```

In one test of `BookingPagesIT`, expect `€5.65` where the page shows `€4.65`.
Run `mvn verify -Pintegration` and find the picture in `target/screenshots/`.
Commit, and push the branch with `git push mine broken`. When the run has
gone red, download its `screenshots` artifact.

- What does the picture tell you that the failure message does not? What does
  the message tell you that the picture does not?
- The picture shows what fits in the browser's window, which your tests set
  to 1280 by 1024. Open `book.html` in your own browser. What on the page
  would the picture not show?
- JUnit calls the extension straight after the test method, before any
  `@AfterEach` method. Your classes open Chrome in `@BeforeAll`. What would the
  picture show if it were taken after `@AfterEach` instead? And in a class
  that opened Chrome in `@BeforeEach` and closed it in `@AfterEach`?
- The extension is given `() -> browser`, not `browser`. If its constructor
  took a `WebDriver` instead, what would it be given in a class that opens
  Chrome in `@BeforeEach`? Read what the extension does when it has no browser
  to ask, and say where you would see that it had happened.
- The upload step says `if: failure()`. When would `if: always()` be the
  better choice for screenshots, and what would it cost?

Go back to `main` with `git switch main`. The broken test stays on its
branch, and so does the red run, which the self check asks for.

### 4. A test that fails only some of the time

In task 2 of week 8 you wrote this sequence as a test: type the passenger's
name and stay in the name field, set the date of birth, wait for `€4.65`, tick
the vehicle box, and check for `€20.35`. It failed on some runs and passed on
others, and you changed it until it passed every time. This task puts the
first version back, because a pipeline is where such a test does its damage.

Work on a branch again, `git switch -c stale-price`, and merge it into `main`
at the end of the task.

1. **See it.** Write `StalePriceIT`, a browser test class with that one
   sequence in it and the screenshot extension registered. Put
   `@RepeatedTest(10)` where `@Test` would go, so that one build tries it ten
   times. Run it by itself:

   ```bash
   mvn verify -Pintegration -Dit.test=StalePriceIT
   ```

   How many of the ten fail? Run it again: is it the same number? Push the
   branch. How many fail on the runner? Give one reason why the two computers
   might differ.

2. **Look at it.** Open the picture of a failed repetition, yours or the
   runner's. Which two things on the page contradict each other? Is the fault
   in the test or in the page? How far would the failure message alone have
   taken you?

3. **Run it again until it passes.** Failsafe can run a failed test again:

   ```bash
   mvn verify -Pintegration -Dit.test=StalePriceIT -Dfailsafe.rerunFailingTestsCount=2
   ```

   What does the summary call a repetition that failed and then passed? Raise
   the number. Does the build go green, on most runs at least? Many pipelines
   are kept green in exactly this way. What does a green run of this one no
   longer tell you? What would a customer say about it?

4. **Put it in quarantine.** The test is right and the page is wrong, and
   `app.js` is still not yours to change. So the test stays as it is, but it
   must not fail a push that has nothing to do with it. Put this on the class:

   ```java
   @EnabledIfSystemProperty(named = "ferry.quarantine", matches = "true")
   ```

   What does `mvn verify -Pintegration` report for `StalePriceIT` now? Then
   give the test a job of its own in `ci.yml`, after the `build` job and at the
   same depth:

   ```yaml
     quarantine:
       name: Tests in quarantine
       runs-on: ubuntu-latest
       continue-on-error: true
       steps:
         # checkout and setup-java, as in the build job
         - name: Run the test in quarantine
           run: mvn -B -ntp verify -Pintegration -Dferry.quarantine=true -Dit.test=StalePriceIT
         # keep target/screenshots/ when this fails, under a name of its own
   ```

   Push, merge the branch into `main`, and push `main`. What does the run's
   page show for each job, and for the run as a whole?

Then compare the pipeline in its three states: red some of the time (step 1),
green by running again (step 3), green with a quarantine (step 4).

- In each state, what does a green run promise about `book.html`?
- In each state, who finds out about the fault in the page, and how?
- A quarantine is easy to fill and easy to forget. What should end a test's
  stay in it? What on the run's page reminds you that it is there?
- You cannot fix `app.js`, but you can report the fault to whoever can. Write
  the report: what to do, what happens, what should happen, how often. Which
  file from your pipeline would you attach?

### 5. Look back

- Your pipeline runs every test on every push. Which of them would you run
  less often, on a `schedule` say, and how would you find out that one of
  those had started to fail?
- A screenshot is one thing a run can keep. For a failure you cannot repeat
  on your own computer, what else would you want kept? Name two things and
  say where each would come from.
- Next week you review a change that somebody else has made. What would you
  want their pipeline to have shown you before you read a line of it?

## Self check

There is nothing to run with `-Pcheck` this week. The self check is the
pipeline in your own repository:

- the latest run on `main` is green;
- its `build` job ran every one of your browser tests, and its Failsafe
  summary shows `StalePriceIT` as skipped;
- its `quarantine` job ran the ten repetitions, and kept a picture if any of
  them failed;
- the run for your `broken` branch is red, and has a `screenshots` artifact
  with the picture of the test you broke.

Have your repository's Actions page open at the practical session, with your
counts from task 4 and your report on the page.
