# Life plan for Android: brief for Claude Code

30 Dec 2026 · @kokos

## How to use this brief

This part is for you. Everything after it is written for Claude Code.

1. Install [Android Studio](https://developer.android.com/studio) on your computer and open it once, so that it downloads the Android SDK.
2. Make an empty folder and save this brief in it as `BRIEF.md`. Save its three pictures there too, as look-1.png, look-2.png and look-3.png, because the export leaves them out. For the text, click ⋯ beside this doc’s name, then Export, then Markdown.
3. Start Claude Code in that folder and type: `Read BRIEF.md and build the app. Follow the build order and do every check before you move on.`
4. Turn on USB debugging on your phone and connect it by cable, so that Claude Code can install the app and look at it.
5. Move your plan over. Open the web version on your phone and choose More, then `Save backup file`. If your phone can’t save it, use Copy as text instead; the new app also reads the clipboard. In the new app choose More, then `Restore`.

Install over the cable rather than by opening the APK on the phone. From January 2027 Google starts [checking who made an app](https://developer.android.com/blog/posts/android-developer-verification-2027) before Android installs it, and this one won’t be registered. Installing [with adb](https://android-developers.googleblog.com/2026/06/android-developer-verification.html), which is what the cable does, still works. Opening the file will need [a setting with a 24-hour wait](https://support.google.com/android/answer/17588095) once the check reaches your phone.

The app keeps the plan on the phone and doesn’t sync with the web version. After step 5, use one of them, not both.

## What to build

Build **Life plan**, a native Android app for one person with a five-year plan. Goals sit on a timeline. Each goal splits into sub-goals and each sub-goal into tasks, and progress adds up from the tasks. A mental map shows the same plan as a tree.

The app is done when a signed release APK installs on a phone, works with no network, restores the backup described under Data and passes every check under Build order.

| Topic | Decision |
| --- | --- |
| Language and UI | Kotlin and Jetpack Compose, one activity, one module |
| Application ID | `app.lifeplan` |
| Android versions | `minSdk` 26; compile and target the newest stable SDK |
| Storage | Room for the plan and DataStore for settings, with Android’s automatic backup left on so that a new phone gets the plan back |
| Other libraries | kotlinx.serialization for the backup and WorkManager for the reminder, nothing else |
| Timeline and map | Drawn by the app itself on a Compose `Canvas`, with no chart or mind map library |
| Network | None: no internet permission, account, analytics or ads |
| Text | English, with dates as `28 February` and numbers as `12,000` |
| Screens | A phone held upright first; also usable sideways and with the largest font size |

Look up the current stable versions of Gradle, the Android Gradle Plugin, Kotlin, the Compose BOM, Room and WorkManager before writing the build files. Don’t write version numbers from memory.

## The look

Everything is a line on black, and the part that is done is yellow. The pictures in this brief show that with made-up progress on 10 March 2028. If `look-1.png`, `look-2.png` and `look-3.png` are in the folder, open them before you start. They are drawn at 390 by 844 dp.

![Three black phone screens with grey and yellow lines: the timeline with five goals, the map with four parts of life around 42%, and the goal Sell motor heads at 38%](images/image-0adf4941134578cf.png)

look-1.png: the timeline, the map and a goal.

### Colours

| Name | Value | Used for |
| --- | --- | --- |
| Black | `#000000` | Every background, also behind the status and navigation bars |
| Iron | `#333333` | Year and month lines, dividers and the line under a field |
| Steel | `#757575` | Lines and circles for work that isn’t done yet |
| Ash | `#A8A8A8` | Smaller text, finished tasks and choices that aren’t chosen |
| Light | `#EDEDED` | Main text and everything overdue |
| Yellow | `#FFD400` | Work that is done, today’s line, what is chosen and one main button per screen |

Use no other colour, tint, gradient or shadow. The app looks the same in the phone’s light and dark mode and ignores Android’s dynamic colours. Never say something with colour alone: a finished task also has a tick, and an overdue one says so in words.

### Type

Use Barlow in two weights, [Medium](https://raw.githubusercontent.com/google/fonts/main/ofl/barlow/Barlow-Medium.ttf) and [Bold](https://raw.githubusercontent.com/google/fonts/main/ofl/barlow/Barlow-Bold.ttf). Bundle both files with the app, together with their [licence](https://raw.githubusercontent.com/google/fonts/main/ofl/barlow/OFL.txt).

| Size | Weight | Used for |
| --- | --- | --- |
| 84 sp | Bold | The percentage on a goal |
| 40 sp | Bold | The percentage in the middle of the map |
| 30 sp | Bold | Screen titles |
| 18 sp | Bold | Goals, sub-goals, parts of life and headings; medium for text typed into a field |
| 16 sp | Medium | Task names, the line under a title and choices; bold for buttons and the chosen choice |
| 14 sp | Medium | Dates, field labels, the bottom bar and names on the timeline |

Write in sentence case, never in capitals. Give percentages digits of equal width (`tnum`).

### Shapes

- Lines have square ends. They are 6 dp thick for a goal on its own screen and for parts of life on the map, 5 dp on the timeline, 4 dp for goals on the map, 3 dp for sub-goals and 2 dp for tasks.
- A circle is always a task. A yellow block with square corners is always a button. Anything else that can be pressed is a word.
- There are only four icons: plus, tick, back and close.
- Separate things with space. Use a 1 dp iron line only where a screen scrolls under something and between the parts of More. Use no cards, boxes or rounded corners.
- Leave 20 dp free at the left and right. Whatever can be pressed reacts in an area of at least 48 by 48 dp, even where it looks smaller.

### Motion

Things move only in answer to a tap: a line fills or the map unfolds in 300 ms. Screens switch without an animation, and nothing moves if the phone’s animations are off. Ticking a task gives one light vibration.

### App icon

The icon is an L, drawn on black as one of the app’s own lines. On Android’s 108 by 108 icon grid it is `M42 32V60Q42 72 54 72` in yellow, then `M54 72H74` in steel, both 10 wide with square ends. The themed icon is the same L in one colour.

## Screens

A bottom bar leads to Timeline, Map, Tasks and More, with a yellow block with a plus in the middle. The chosen word is light and bold with a yellow line above it, and the others are ash. If tasks are overdue, their number follows the word Tasks. The plus opens the form for a new task. On a goal it starts in that goal, and on the map it adds to the chosen branch.

![Three black phone screens: the timeline zoomed to three months, the map with the tasks of Working prototype unfolded and a panel below, and the task list with one overdue task](images/image-1bfe9d764718b05c.png)

look-2.png: the timeline zoomed to a quarter, the map with one branch unfolded, and the task list.

### Timeline

- The title says what matters now: `3 tasks overdue`, otherwise `2 tasks due this week`, otherwise `Nothing due this week`. The line under it names the first open task, and a tap on it opens that task’s goal.
- Time runs from left to right, and every goal is a row: its name and percentage, and under them its sub-goals as lines. Sub-goals that overlap in time go on separate lines, 11 dp apart, or 38 dp once names show. The others share one line, with a gap of 2 dp. A goal without sub-goals shows its own period as one line.
- Each line is steel for its whole period and yellow from the left for the finished share.
- Today is a yellow line from top to bottom, 2 dp thick, with the word Today above it. It runs behind the names, which have a black ground.
- Four words set the zoom: `All`, `Year`, `Quarter` and `Month`. `All` fits the whole plan into the width, always including today. The others show 12, 3 and 1 months and open with today 54 dp from the left edge. Pinching gives anything in between, and the app remembers the last zoom.
- More zoom shows more:

| Width of one month | The timeline shows |
| --- | --- |
| Under 25 dp | Years and lines |
| 25 dp and more | Also short month names, sub-goal names above their lines, and tasks as circles |
| 70 dp and more | Also task names, and month names in full |
| 200 dp and more | Also the days 5, 10, 15, 20 and 25 |

- A sub-goal’s name stays at the left edge while its line runs through it. Names never overlap: the next one goes a row lower.
- A task is a 12 dp circle on its due date: a steel ring if it is open, a yellow disc if it is done and a light disc if it is overdue. A `number` task shows its share as a yellow arc on the ring.
- When today is out of view, the word `Today` at the right end of the zoom row goes back to it.
- A tap on a row opens the goal, and a tap on a sub-goal opens it there unfolded. `Add a goal` follows the last row.
- An empty plan says `Your plan starts here` and offers `Add a goal` and `Restore a backup`.

### Map

- The percentage of the whole plan stands in the middle, with `My life` under it. Around it are the parts of life, and outside them the goals. Sub-goals and tasks unfold outwards.
- Every name sits on its own line, and that line is its progress bar: steel along its whole length, and yellow from the middle outwards for the finished share. Draw the path, then draw it again cut to length with `PathMeasure`.
- On a phone held upright, parts of life take the four corners in the order they were made. From the fifth on, each goes to the corner with the least in it. Their lines leave the middle upwards or downwards, bend and run to the side.
- The goals stack further out, above the part of life in the top corners and below it in the bottom ones. Each has its own line from it, 9 dp apart, so that no line covers another. With more than four goals in a corner, the goals move outwards to make room. In the top corners the name of a part of life hangs under its line, out of the way of those lines.
- From 640 dp of width, parts of life go to the left and right instead, always to the side with less in it, and everything unfolds sideways.
- Goal names wrap at 118 dp. Names on the left side are aligned to the right, towards the middle.
- A dot at the end of a line says that something is folded away there. At first, parts of life are unfolded and goals are folded. A goal without a part of life hangs on the middle itself.
- The first tap on a name unfolds and chooses it. The view moves until it and what is inside it fit above the panel, and all other branches go dark, with iron lines, finished or not, and steel names. A second tap folds it up, and a tap on empty space ends the choice.
- The panel shows the chosen name, its state in one line, a yellow button and one more word:

| Chosen | Yellow button | Second word |
| --- | --- | --- |
| `My life` | Add a part of life | None |
| Part of life | Add a goal | Edit |
| Goal | Add a sub-goal | Open |
| Sub-goal | Add a task | Edit |
| Task | Mark as done, or Log progress for a `number` task | Edit |

- Adding happens on the map. A field opens at the top with the keyboard, each Enter adds one item, and the field stays open for the next one. New items get the usual dates, and tasks get none.
- A tap on a task’s circle ticks it. Dragging moves the map and pinching zooms it, from 0.3 to 2.2 times. `Show all` appears at the top right once part of the map is out of view, and fits it all in again.

### Tasks

- The line under the title counts: `16 of 39 done`.
- Open tasks stand under these headings: Overdue, This week, one for each of the next six months, and No date.
- A row is a 24 dp circle and the name, with the date and the sub-goal under it: `30 June, First year`. For a `number` task that line starts with the amount: `€2,000 of €3,000, 31 March, €12,000 in 2028`.
- An overdue row has a light ring 3 dp thick, and its second line is light and bold: `Overdue since 31 October, Working prototype`.
- A tap on the circle ticks the task, or asks for an amount if it is a `number` task. A tap on the name opens the form.
- The list ends with `Show 12 later tasks`, grouped by year, and `Show 16 finished tasks`, latest first.

### Goal

- From top to bottom: back and `Edit`, the name, the part of life and period, the percentage, what the goal says about itself, and how many tasks are done. If all its tasks are amounts in one unit, that last line is a sum: `€14,000 of €36,000`. If the goal has a `why`, it follows the period.
- The goal’s line has a short light mark at the due share, if that is above 0.
- Each sub-goal has its name, percentage, period and own line. A tap unfolds its tasks, followed by `Add a task` and `Edit`. The first unfinished sub-goal starts unfolded.
- `Add a sub-goal` comes last.

### Adding and editing

One form fills the screen, with close at the top left and the yellow button at the top right: `Add` for something new, `Save` for a change. A new item can still be switched between Task, Sub-goal and Goal, and keeps the name typed so far.

![The form for a new task, the More screen, and the app icon: a yellow and grey letter L on black](images/image-602968aa8b91aa1c.png)

look-3.png: the form for a new task, the More screen and the app icon.

| Form | Fields |
| --- | --- |
| Goal | Name, Part of life (suggesting those that exist), Start and End as month and year, Why it matters |
| Sub-goal | Name, Goal, Start, End, Weight from 1 to 5 |
| Task | Name, Sub-goal (listed by goal), How to track it, Due date |
| Part of life | Name |

- How to track it is `Tick it off` or `Reach a number`. The second adds Target and Unit, and Reached so far when editing.
- Under Weight stands `A sub-goal with weight 2 counts twice as much as one with weight 1.` Under Due date stand `Tomorrow`, `In a week`, `End of month` and `No date`.
- A mistake is explained under its field after a tap on the button: `Give it a name`, `Enter a number above 0` or `The end is before the start`.
- When editing, the last line is `Delete this task`, or whatever it is. It deletes at once.
- Logging progress asks for the amount to add. A minus takes some off, and `All that's left: €1,000` fills in the rest.

### More

- **Take back a change** names the last change, such as `ticked “Waterproof test”`, and offers `Undo it`. It isn’t there when nothing can be taken back.
- **Reminders** are one notification a day at a chosen time, 9:00 at first, and only if something is overdue, due today or due tomorrow. It lists the names, and a tap on it opens Tasks. They start switched off. Ask for Android’s permission when they are switched on, not before. A few minutes’ delay is fine, so use WorkManager and no exact alarm.
- **Back up and restore** saves `life-plan-backup-2026-12-30.json` wherever the person chooses. `Restore` takes a file or the text on the clipboard.
- **Start over** deletes the whole plan. It asks once and says how much will go.

## Data

The plan is made of four kinds of item. Each has an `id` (2 to 40 letters or digits), a `title` (trimmed, never empty, at most 160 characters) and `made`, its creation time in milliseconds, which breaks ties when sorting. A UUID without its dashes makes a good id for a new item.

| Kind | Other fields |
| --- | --- |
| `area`, a part of life | `hue` from 0 to 7; its title is unique and at most 40 characters |
| `goal` | `area` (the title of its part of life, or empty), `why` (optional, at most 1,000 characters), `start` and `end` as `YYYY-MM` |
| `sub`, a sub-goal | `goal` (an id), `start`, `end`, `weight` from 1 to 5 |
| `task` | `sub` (an id), `due` and `doneOn` as `YYYY-MM-DD` or empty, `type` |

A task of type `once` also has `done`, true or false. A task of type `number` has `target` (above 0), `value` and `unit` (at most 12 characters, such as `€` or `km`).

The web version gives each part of life a colour, stored as `hue`. This app shows no such colours, but it keeps `hue` and writes it back, so that a backup still works there. A new part of life gets the lowest `hue` not yet taken, or 0.

### The backup file

The app saves and restores the same JSON file as the web version. Keep this example in the test resources as `sample-backup.json`; the checks under Rules use it.

```json
{"app":"life-plan-tracker","version":2,"saved":"2026-12-30","items":{
"a1":{"kind":"area","title":"Study","hue":0,"made":1},
"g1":{"kind":"goal","title":"Finish the bachelor","area":"Study","why":"","start":"2027-01","end":"2027-07","made":2},
"g2":{"kind":"goal","title":"Save for the boat","area":"Money","why":"","start":"2027-01","end":"2027-12","made":3},
"s1":{"kind":"sub","goal":"g1","title":"Thesis software","start":"2027-01","end":"2027-06","weight":2,"made":4},
"s2":{"kind":"sub","goal":"g1","title":"Exams","start":"2027-01","end":"2027-07","weight":1,"made":5},
"s3":{"kind":"sub","goal":"g2","title":"Savings in 2027","start":"2027-01","end":"2027-12","weight":1,"made":6},
"t1":{"kind":"task","sub":"s1","title":"Hold position in calm water","type":"once","done":true,"due":"2027-02-28","doneOn":"2027-02-20","made":7},
"t2":{"kind":"task","sub":"s1","title":"Hold position in wind","type":"once","done":false,"due":"2027-04-30","doneOn":"","made":8},
"t3":{"kind":"task","sub":"s1","title":"Write the results chapter","type":"once","done":false,"due":"2027-06-10","doneOn":"","made":9},
"t4":{"kind":"task","sub":"s2","title":"Winter exams","type":"once","done":true,"due":"2027-01-31","doneOn":"2027-01-28","made":10},
"t5":{"kind":"task","sub":"s2","title":"Thesis defence","type":"once","done":false,"due":"2027-06-30","doneOn":"","made":11},
"t6":{"kind":"task","sub":"s2","title":"Order the printed copy","type":"once","done":false,"due":"","doneOn":"","made":12},
"t7":{"kind":"task","sub":"s3","title":"January to March","type":"number","target":3000,"value":3000,"unit":"€","due":"2027-03-31","doneOn":"2027-03-30","made":13},
"t8":{"kind":"task","sub":"s3","title":"April to June","type":"number","target":3000,"value":500,"unit":"€","due":"2027-06-30","doneOn":"","made":14}}}
```

When restoring a file:

- Create missing parts of life from the goals' `area` texts, each as old as its earliest goal. The example has no item for `Money`, and a file may hold no `area` items at all.
- Skip items with an unknown `kind` or no title, sub-goals whose goal is missing and tasks whose sub-goal is missing.
- Turn an invalid date into an empty one, pull a number that is out of range back into it, and use `start` if `end` comes before it.
- Say what was found, such as `This backup has 2 goals, 3 sub-goals and 8 tasks. It replaces the plan you have now.` Replace the plan only after a tap on `Replace my plan`.
- If nothing in the file is usable, say `That isn't a backup from this app.`

## Rules

Keep these rules in plain Kotlin files with no Android code in them, and pass today’s date in as a parameter, so that unit tests can check them on any day.

### Progress

- **Task:** 0 or 1 for `once`. For `number` it is `value / target`, kept between 0 and 1.
- **Sub-goal:** the average of its tasks. If all its tasks are `number` tasks with the same unit, it is the sum of the values divided by the sum of the targets instead. With no tasks it is 0.
- **Goal:** the average of its sub-goals, weighted by `weight`.
- **Part of life, and the whole plan:** the plain average of the goals in it.
- **Due share:** the same sums, but a task counts as finished if its due date is before today and as 0 if not. It says how much should be done by now.
- **Percentages** are rounded to whole numbers. Anything above 0 shows at least 1%, and anything below 100% shows at most 99%.

### What a goal says about itself

Use the first line that fits:

1. It has no tasks: `Add tasks to start tracking`
2. Its progress is 100%: `Goal reached`
3. Its progress is below the due share: `Behind: 56% was due by today`
4. It starts in a later month and its progress is 0: `Starts in January 2029`
5. Its progress is above the due share: `Ahead: 50% was due by today`
6. Otherwise: `On track: 50% was due by today`

In 5 and 6, a due share of 0 reads `nothing is due yet` after the colon. Treat differences below 0.000001 as equal.

### Dates and order

- A task is overdue if its due date is before today and it isn’t finished. A task due today is not overdue.
- “This week” means today and the six days after it.
- Write a date as `today`, `tomorrow` or `28 February`, and add the year when it is more than ten months away. The line under the Timeline title uses short months, such as `28 Feb`.
- Write a period as `2027`, `2027 to 2029`, `January 2027`, `January to July 2027` or `October 2029 to June 2030`.
- A new goal or sub-goal starts this month, or next month from the 25th on. A goal ends eleven months later, and a sub-goal ends with its goal.
- On the timeline, a goal always covers its sub-goals, even if its own dates are shorter.
- Parts of life keep the order they were made in. Sort goals and sub-goals by start, then end, then `made`. Sort tasks by due date, those without one last, then by `made`.

### Changing and deleting

- Ticking a task sets `doneOn` to today, and unticking it clears that date. A `number` task is finished when `value` reaches `target`.
- Moving the start of a goal or sub-goal moves its end by as many months, unless the end was changed too. The form then offers `Move everything inside it by the same amount`, switched on. That moves the sub-goals and the due dates of unfinished tasks, and the 31st becomes the last day of a shorter month.
- Deleting a goal deletes its sub-goals and tasks, and deleting a sub-goal deletes its tasks. A part of life can only be deleted once it has no goals.
- Never show a message that something was done, saved or deleted, and never ask “Are you sure?”. The only two exceptions are deleting the whole plan and restoring over a plan.
- Every change can be taken back on the More screen, the latest one first. Keep the last 50 changes, also after the app was closed.

### What the sample must give

| With `sample-backup.json` and today set to | 30 December 2026 | 5 June 2027 |
| --- | --- | --- |
| Timeline title | Nothing due this week | 1 task overdue |
| Line under it | Next: Hold position in wind, by 30 Apr | Start with: Hold position in wind, due 30 Apr |
| Finish the bachelor | 33%, Ahead: nothing is due yet | 33%, Behind: 56% was due by today |
| Save for the boat | 58%, Ahead: nothing is due yet | 58%, Ahead: 50% was due by today |
| My life | 46% | 46% |
| Headings on Tasks | April 2027, June 2027, No date | Overdue, This week, June, No date |

## Build order

Work in this order. After each step build the app, install it on the phone or an emulator, take a screenshot (`adb shell screencap -p /sdcard/shot.png`, then `adb pull /sdcard/shot.png`) and compare it with The look. Go on only when the check passes.

1. **Project.** Set up the project, colours, font, icon and four empty screens with the bottom bar. Check: the app opens in black and the four words lead to four screens.
2. **Rules and data.** Write the rules, the Room tables and the backup. Check: unit tests give every value under What the sample must give, and saving after a restore gives the same items back.
3. **Tasks, goals and forms.** Taking back changes belongs to this step. Check: add, change, move and delete a goal, then take it all back, and the plan is what it was.
4. **Timeline.** Check: all four zooms and pinching, with the sample and with an empty plan.
5. **Map.** Check: unfold, add by typing, tick, drag and pinch. Then fill it with 8 parts of life and 30 goals and unfold everything: no name covers another, and dragging stays smooth.
6. **Reminders.** Check: with a task due today, set the time to two minutes from now and close the app. One notification arrives.
7. **Release.** Build the signed APK, install it and go through the list at the end of this section.

The build tools change quickly. On 30 December 2026, version 9.6.0 of the Android Gradle Plugin [needs Gradle 9.9.3 and JDK 17 and supports API level 37](https://developer.android.com/build/releases/agp-9-6-0-release-notes). Since version 9.0 it [compiles Kotlin by itself](https://developer.android.com/build/releases/agp-9-0-0-release-notes), so leave out the `org.jetbrains.kotlin.android` plugin.

### The signing key

Make the key with `keytool`, and keep it and its password outside the project folder. Tell the user where both are and ask them to keep a copy. An update signed with another key can’t be installed over the app, and removing the app deletes the plan.

### Before handing it over

- [ ] The app works in flight mode from its first start.
- [ ] After restoring the user’s own backup, every percentage is the same as in the web version.
- [ ] With the largest font and display size, nothing is cut off or out of reach.
- [ ] TalkBack reads a goal as its name, percentage and state, and a task as its name, date and whether it is done.
- [ ] Turning the phone or leaving the app halfway through a form keeps what was typed.
- [ ] The code holds no colour besides the six, and the finished APK doesn’t ask for the internet.
- [ ] Installing a second build with `adb install -r` keeps the plan.

Then tell the user where the APK is and how to install the next version.

## Left out of this version

Repeating tasks, links between goals, a home screen widget, syncing with the web version, calendar files, looking at the plan on another date, colours for parts of life and a light mode. Don’t build these, and don’t prepare for them.
