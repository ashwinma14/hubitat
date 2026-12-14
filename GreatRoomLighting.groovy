/**
 *  Great Room Lighting Controller
 *  
 *  A unified lighting automation for a great room (kitchen, dining, hallway, living room).
 *  Handles presence detection, ambient light levels, TV time, and manual overrides.
 *
 *  Author: Claude (for Ashwin)
 *  Date: 2026-02-12
 *  Version: 1.71 - a scene that switches a light off says so: TV time (and predawn's dining light) used a bare off()
 *                  that left the previous scene's level on record, so v1.69's verifyLit took the dark lights for a lost
 *                  turn-on and lit them again three times during a movie (2026-12-14 14:40). Every off and every TV
 *                  level now goes through the command record
 *  Version: 1.70 - the living-room ceiling dims to a warm glow: when it drops to half for an empty living room its color
 *                  goes to lrDimKelvin (2200 K, never cooler than the scene) in the same command as the level, and back
 *                  to the scene's color when somebody returns (by request, 2026-12-09; 0 = keep the scene's color)
 *  Version: 1.69 - the kitchen radar counts only while it is alive: on 2026-12-08 it lost power at 17:37 saying "occupied"
 *                  and that last word kept the room lit and the kitchen side undimmed all the next morning (the two-hour
 *                  radar trust is renewed by every walk past). Offline, or "occupied" with nothing heard for
 *                  kitchenRadarStaleMinutes (120), it is ignored and a notification goes out; a scene is checked after
 *                  its fade and re-sent to any light that did not come on (2026-12-03 16:02: the dining, hallway and
 *                  cans dimmers all missed the turn-on and the room sat half lit for 57 minutes); the ambient log line
 *                  says when the dark-room floor keeps the levels where they are
 *  Version: 1.68 - the dusk lamps' color arc ends at amber, not orange-red
 *  Version: 1.67 - dusk lamps follow the dusk: brightness rises from 1% as the outdoor light falls, and the color drifts
 *                  from 2700 K through amber to orange-red by the cutoff; a lamp touched by hand is left for the evening
 *  Version: 1.66 - dusk lamps: lamps in another room (the nursery's giraffe lamp) go on once per evening between sunset
 *                  and a cutoff while somebody is downstairs; never in an empty house, never twice, never switched off
 *  Version: 1.65 - the dawn curve takes at least dawnMinMinutes (10): on a weekend predawn ends after first light, and the
 *                  curve started at 84% in one 3-second step; it steps every minute while daylight leads the clock
 *  Version: 1.64 - the door from the garage into the house lights an empty, dark downstairs the moment it opens
 *  Version: 1.63 - dawn curve: after predawn every light moves from its predawn level to its scene level, and the color
 *                  from the predawn value to the scene's, together; the clock completes it in morningRampMinutes and
 *                  outdoor light can run ahead (complete at dawnFullLux); it never steps back. Before, the predawn end was
 *                  a step to 30% of the day scene (dining on at 50%, color 2200 -> 2700 K) and then a clock-only ramp
 *  Version: 1.62 - the presence radars (kitchen FP1E, living-room mmWave) hold the room only while a motion sensor has
 *                  fired within radarTrustMinutes (120): on 2026-11-13 the kitchen radar reported somebody from 22:08 to
 *                  04:30 with nobody there and kept the wind-down lights on all night; motion after staleSceneMinutes
 *                  (30) of none re-checks the scene, so coming down at 04:30 gets predawn, not last night's wind-down
 *  Version: 1.61 - color temperature follows the scene on the ceiling, both bookcase lamps and the pendant (it was the
 *                  ceiling only, at fixed values); the day scene goes from 4000 K in daylight to 2700 K as it gets dark;
 *                  the garage door opening while the downstairs is empty and dark lights the room for the walk in
 *                  (6 s later, after Garage Door Blink's pendant signal; a departure passes the kitchen sensors first);
 *                  weekends (and an optional no-school switch) get their own, later predawn end without the sunrise
 *                  shortcut
 *  Version: 1.60 - decisions of 2026-11-11 on the audit list (1.59, a fade-report hardening, was prepared and not shipped):
 *                  a kitchen, dining or hallway light switched OFF by hand comes back when the kitchen side is next
 *                  entered after its dim time of quiet (it used to wait for a scene change or six hours);
 *                  a lamp lit by hand while no scene is up is left alone (it was switched off 10-20 minutes later when
 *                  the room read bright, and at 40-99 lux it brought the whole room on): "the lights are on" now means
 *                  the automation's own scene, for the turn-on bar, the bright turn-off, the debounce and the fade-in;
 *                  removed: Google Sheets logging (33 calls, the logging sensor, the webhook), the cloud-cover rule with
 *                  its weather device and two thresholds, the Evening-mode branches (nothing sets that mode);
 *                  the LED colour command is not sent to a ZEN2x (one-colour LED)
 *  Version: 1.58 - an app update (Done) keeps a dimmed kitchen zone dimmed instead of bringing it back to full for five
 *                  minutes: the scenes already kept the dim through a re-apply, only the restart forgot it
 *  Version: 1.57 - audit pass (2026-11-09): one function says which scene the mode and the clock call for (the restart
 *                  path, the scene change and the living-room zone level each had their own copy, and the restart copy
 *                  sent Evening mode to the day scene); TV time survives an app update (the flag was reset while the
 *                  switch stayed on); a reading that falls back under the daylight level on a lit room cancels the
 *                  turn-off and nothing else (it used to log "confirming before turning on" and re-apply the scene ten
 *                  minutes later); removed the refresh()-on-every-motion path (no sensor here has that command), an
 *                  unused function, an unused state flag and five settings of inputs that no longer exist
 *  Version: 1.56 - single-threaded: the app's executions run one at a time, so a light's report of the command we just
 *                  sent is handled against the state that recorded the command (2026-11-09 08:04: the house emptied, the
 *                  room turned off, and the "off" reports were read as hand presses, leaving five lights held off until
 *                  the next scene change; the only command that got through at 08:23 was the living-room color
 *                  temperature, which on Hue also turns the light on). The color-temperature command now respects a
 *                  manual override on the living-room lights as the level command already did.
 *  Version: 1.55 - "lights on" for the kitchen sensor's reading means any of the room's lights, not only the dining
 *                  and cans (the pendant at 100% put the sensor at 54 lux and the app read it as daylight)
 *  Version: 1.54 - party mode: a brightness turn-off leaves hand-set lights alone (only an empty house turns them off),
 *                  and the off-verification never re-sends off to a light somebody has switched on since
 *  Version: 1.53 - party mode takes a day and a time window (13:00-18:00 on 11-08); at the end time hand-set lights go
 *                  back to the automation
 *  Version: 1.52 - party mode (a setting with an end date): a light somebody set by hand stays that way until the room
 *                  turns off for an empty house; scene changes, mode changes, wind-down, TV time, app restarts, the
 *                  time limit and the three-presses rule leave it alone
 *  Version: 1.51 - the room checks that it really went off: 15 s after turning everything off, anything still reporting
 *                  "on" gets off() again, up to three times, then a warning (2026-11-05: the dining switch dropped its
 *                  off() at 00:15 and burned at 30% until predawn)
 *  Version: 1.50 - the daylight bar is 100 lux, not 150, and the bookcase's kitchen ceiling is its own setting (60): the
 *                  living-room sensor may only turn the room on while the kitchen reads under 60 with the lights off, so
 *                  a room that turned off at 100 (about 70 without the lights) cannot be turned straight back on by the
 *                  bookcase (2026-11-01: a dull overcast day, 109 lux with the lights on, lit all day under the 150 bar)
 *  Version: 1.49 - exits end the living-room hold: motion on the stairs or the front door opening after the living
 *                  room last moved means that person left, no grace (the 20 s "same movement" grace swallowed a walk to
 *                  the stairs, 2026-10-29 06:48); the mmWave anchor is dated when the mmWave went active, not 45 s later
 *  Version: 1.48 - zone watchdog: when every sensor in the motion zone has been quiet for 7 minutes and the zone device
 *                  still says active, the presence timeout runs without it (2026-10-29: all six sensors quiet from 05:50,
 *                  the Motion Zone app never timed out, the room stayed lit until 06:47 with the Athom alive; v1.45 only
 *                  covered a silent Athom); the watchdog is fed by every member's inactive event and cancelled by any active one
 *  Version: 1.47 - predawn ends at the EARLIER of the clock time and sunrise-20 (it was the later: on 2026-10-28, sunrise
 *                  07:47, the gentle predawn levels ran until 07:27 and the ramp until 07:57 while the house was up and
 *                  cooking); the stuck-zone fallback ignores a zone that turned active in the last 90 s (its handler is
 *                  just behind the sensor's; the scene was being applied twice)
 *  Version: 1.46 - the mmWave gets a vote against the dead-end hold: once it has read empty for 20 minutes with no
 *                  living-room motion, the hold drops and the normal timeout ends the room (2026-10-25: the house left
 *                  at 08:39 by a door no sensor covers and the inference kept the lights until the 90-minute backstop
 *                  at 10:12 while the mmWave said empty throughout); a blip restarts the 20 minutes
 *  Version: 1.45 - a dead Athom no longer keeps the room lit all night (2026-10-23: its link to the hub died at 13:10
 *                  with motion stuck active, the motion zone it belongs to never went inactive, so the presence timeout
 *                  never started and the wind-down scene burned until 04:33): the app re-opens the Athom's connection
 *                  itself when it goes silent (that alone brought it back), starts the presence timeout without the
 *                  zone when the silent Athom is the only sensor holding it, and takes a live sensor firing as the
 *                  zone edge it never got, so the room still comes back on
 *  Version: 1.44 - no more on/off loop on a bright, flickering day (2026-10-23): the bookcase sensor's reading only
 *                  counts while the lights are off (the room's own light adds ~40 points to it); the kitchen sensor has
 *                  to read daylight (150 lux) before a lit room may turn off; the bookcase cannot turn the room on while
 *                  the kitchen is at daylight; the 3-minute dusk debounce applies only in the last 90 minutes before
 *                  sunset, the 10-minute one otherwise (one bad reading lives up to 5 minutes)
 *  Version: 1.43 - the kitchen cans are a dimmer now (Zooz ZEN77 replaced the ZEN71 on 2026-10-14): they take a level
 *                  per scene, scale with the factor, fade with the room, dim with the kitchen zone and hold up with the
 *                  rest; an on/off switch in that slot still joins at the cans factor like before
 *  Version: 1.42 - manual changes, as the house asked (survey 2026-10-13): a press put back within 10 s is nothing;
 *                  three presses in 30 s is play, the light is put back after 20 s; a brighter press during the morning
 *                  ramp is a floor the ramp continues from; Hue-app and dashboard changes count as manual (not our own
 *                  commands or their echoes); the cans switch LED turns red while under manual control; cap 6 h
 *  Version: 1.41 - manual overrides are per light: a physical press takes that light out of the automation until the
 *                  next scene change or 180 minutes; the rest of the room carries on (a tap on the kitchen cans at
 *                  06:48 used to freeze everything, so the morning ramp never ran and the room stayed at predawn levels)
 *  Version: 1.40 - a covered or failed outdoor sensor no longer keeps the room lit all day: under 50 lux outdoors with
 *                  the sun up is treated as a sensor fault, Night mode is overruled while the indoor sensors read
 *                  bright, and a warning names the sensor (2026-10-11: covered at 13:57, Night mode for 23 hours)
 *  Version: 1.39 - daylight turn-off works again: the bookcase sensor reports a percentage that pegs at 100, so its
 *                  off-threshold is capped at 100 (80 + 30 = 110 was unreachable and it voted "dark" all day while the
 *                  lights were on); a 10-minute recheck catches a lit room that reads bright when no lux transition
 *                  fired; the mmWave must stay active 45 s before it anchors the dead-end inference (its 17-second
 *                  blips were extending the living-room hold)
 *  Version: 1.38 - mornings use the day scene's levels: Night mode lasts until outdoor light reaches 300 lux, so
 *                  the morning ramp used to climb toward the evening's mood levels (pendant 30%, hallway 80%)
 *                  instead of the day's (pendant 100%, hallway 99%); from predawn end until noon the day scene applies
 *  Version: 1.37 - two zones: the living room is a dead end, so it counts as occupied until something outside it
 *                  moves after it last did (sitting still no longer times the house out); the kitchen/dining/hallway
 *                  zone dims to a low level after a few quiet minutes while the room is on and restores on motion
 *  Version: 1.36 - mornings dim as gradually as dusks brighten: the ambient factor steps down one band at a time,
 *                  the hold-up only applies while the factor is rising, a mode change on a lit room fades over the
 *                  ambient fade, and the kitchen cans wait for a 75% factor instead of the dark-room floor
 *  Version: 1.35 - living-room PIR as a second opinion for zone dimming: the ceiling never dims while the PIR
 *                  has seen motion in the last few minutes, and PIR motion re-brightens a ceiling the mmWave dimmed
 *  Version: 1.34 - kitchen cans also come on whenever the room itself measured dark (not only once outdoor
 *                  lux is under the cans threshold), and they join at the end of the room's fade-in
 *  Version: 1.33 - second indoor lux sensor (kitchen Hue, true lux): the room counts as dark when either sensor
 *                  says so, because the bookcase ZSE40 caps at 100% and then goes silent for hours; the dark-room
 *                  factor floor now applies to every daytime turn-on; dusk debounce threshold 1000 lux
 *  Version: 1.32 - dusk tuning from the first live evening: a dark-room turn-on starts at 55% (not 35%),
 *                  main lights never dip on the Evening/Night mode change while dusk is still ramping,
 *                  dining steps 50/75/100 with the factor, shorter dark-room debounce once outdoor lux is under 800
 *  Version: 1.31 - adaptive brightness: scene levels scale with outdoor lux, fades on every change,
 *                  sunrise-relative predawn with a morning ramp, kitchen cans only when dark, daytime debounce
 *  Version: 1.30 - Athom staleness guard with dead-sensor alerts, evening wind-down scene
 */

definition(
    name: "Great Room Lighting Controller",
    namespace: "jungalow",
    author: "Claude",
    description: "Unified lighting automation for the great room based on presence, mode, and TV time",
    category: "Lighting",
    iconUrl: "",
    iconX2Url: "",
    // One execution at a time. The manual-change detection reads state (turningOff, commanded levels, the last
    // automation action) that the execution sending the commands only saves when it ends; without this, the lights'
    // own reports ran their handlers against the state from before the commands (2026-11-09 08:04: the room turned off
    // for an empty house and its seven "off" reports were taken for hand presses, so the next scene skipped five lights).
    // Concurrent handlers also overwrote each other's writes to the override and press maps.
    singleThreaded: true
)

preferences {
    page(name: "mainPage")
}

def appVersion() { return "1.71" }

def mainPage() {
    dynamicPage(name: "mainPage", title: "Great Room Lighting Controller", install: true, uninstall: true) {
        
        section("<b>Devices</b>") {
            input "motionZone", "capability.motionSensor", title: "Motion Zone", required: true
            input "livingRoomPresence", "capability.motionSensor", title: "Living Room Presence Sensor (Athom - for zone dimming)", required: false
            input "lrMotionSensor", "capability.motionSensor", title: "Living room motion sensor (PIR second opinion: the ceiling never dims while it has seen motion recently, and its motion re-brightens a dimmed ceiling)", required: false
            input "kitchenZoneSensors", "capability.motionSensor", title: "Kitchen/dining/hallway motion sensors (everything outside the living room; the kitchen presence sensor above counts too)", multiple: true, required: false
            input "kitchenPresence", "capability.motionSensor", title: "Kitchen Presence Sensor (FP1E - for true presence)", required: false
            input "exitSensors", "capability.motionSensor", title: "Exit sensors (the stairs): motion here after the living room last moved means somebody left it, with no grace period", required: false, multiple: true
            input "exitDoors", "capability.contactSensor", title: "Exit doors (the front door): opening after the living room last moved means somebody left it", required: false, multiple: true
            input "garageEntryDoor", "capability.contactSensor", title: "Door from the garage into the house: opening it while the downstairs is empty and dark lights the room at once", required: false
            input "garageDoor", "capability.garageDoorControl", title: "Garage door: opening it while the downstairs is empty and dark lights the room for the walk in", required: false
            input "indoorLuxSensor", "capability.illuminanceMeasurement", title: "Indoor Lux Sensor (for dark room detection)", required: false
            input "indoorLuxSensor2", "capability.illuminanceMeasurement", title: "Second indoor lux sensor (true-lux sensor such as the kitchen Hue motion sensor; the room counts as dark when EITHER sensor says so)", required: false
            input "outdoorLuxSensor", "capability.illuminanceMeasurement", title: "Outdoor Lux Sensor (adaptive brightness, daytime debounce)", required: false
            input "diningSwitch", "capability.switch", title: "Dining Switch", required: true
            input "hallwaySwitch", "capability.switchLevel", title: "Hallway Switch", required: true
            input "kitchenCans", "capability.switch", title: "Kitchen Cans (a dimmer follows the scene levels below; an on/off switch joins above the cans factor)", required: true
            input "kitchenPendant", "capability.switchLevel", title: "Kitchen Pendant", required: true
            input "bookcaseGOLamp", "capability.switchLevel", title: "Bookcase GO Lamp", required: true
            input "bookcaseColorLamp", "capability.switchLevel", title: "Bookcase Color Lamp", required: true
            input "lrHueLights", "capability.switchLevel", title: "LR Hue Lights", required: true
            input "activatorSwitch", "capability.switch", title: "Activator Switch", required: false
        }
        
        section("<b>Mode Settings</b>") {
            paragraph "The lights turn on in Night mode, or whenever the indoor sensors read dark."
            paragraph "Configure your Mode Manager to change modes based on outdoor lux sensor thresholds."
            input "indoorLuxThreshold", "number", title: "Living-room sensor (percentage): turn on when below this with the lights off; with them on it only ever says dark, never bright", defaultValue: 50, required: true, width: 4
            input "indoorLuxThreshold2", "number", title: "Kitchen sensor (lux): turn on when below", defaultValue: 40, required: true, width: 4
            input "indoorBrightLux2", "number", title: "Kitchen sensor (lux): daylight level - the room may turn off once it reads this with the lights on (the lights themselves add about 30 lux at this sensor)", defaultValue: 100, required: true, width: 4
            input "bookcaseKitchenCeiling", "number", title: "Kitchen sensor (lux): the living-room sensor may turn the room on only while the kitchen reads below this with the lights off. Keep it at least 30 under the daylight level, or the room loops on and off (2026-10-23)", defaultValue: 60, required: true, width: 4
            input "presenceTimeout", "number", title: "Minutes before presence times out", defaultValue: 8, required: true
            input "manualOverrideMinutes", "number", title: "A switch press takes that one light out of the automation until the next scene change (predawn end, wind-down, mode change, TV time, everyone leaving) or this many minutes, whichever is first (0 = scene changes only). A kitchen, dining or hallway light switched OFF by hand comes back sooner: the next time somebody enters the kitchen side after it has been quiet for the dim time below. A press put back within 10 s counts for nothing; three presses in 30 s is play and the light is put back; a brighter press during the morning ramp becomes a floor the ramp continues from.", defaultValue: 360, required: true
            input "appChangesAreManual", "bool", title: "Changes from the Hue app, a dashboard or another app count as manual too (anything that is not this app's own command)", defaultValue: true
            input "partyMode", "bool", title: "Party mode: a light somebody set by hand stays that way until the room turns off for an empty house. Scene changes, mode changes, wind-down, the time limit and the three-presses rule all leave it alone", defaultValue: false, submitOnChange: true
            if (partyMode) {
                input "partyDate", "text", title: "Party day (MM-DD; blank = every day while party mode is on)", required: false, width: 4
                input "partyFrom", "text", title: "From (HH:mm; blank = all day)", required: false, width: 4
                input "partyTo", "text", title: "To (HH:mm; blank = all day). When the party ends, hand-set lights go back to the automation", required: false, width: 4
            }
            input "overrideLedColor", "enum", title: "Switch LED color while a light is under manual control (Zooz switches on the Advanced driver: a ZEN7x changes color, a ZEN2x keeps its LED lit)", options: ["Red", "Green", "White", "Blue"], defaultValue: "Red", width: 4
            input "normalLedColor", "enum", title: "That switch's normal LED color", options: ["Blue", "White", "Green", "Red"], defaultValue: "Blue", width: 4
            input "normalLedMode", "enum", title: "Its normal LED mode", options: ["Default", "Reverse", "Off", "On"], defaultValue: "Default", width: 4
            input "lightsOffDelay", "number", title: "Seconds delay before turning lights off", defaultValue: 10, required: true
            input "lrDimDelay", "number", title: "Seconds before LR ceiling dims after leaving the room", defaultValue: 60, required: true
            input "lrBrightHoldMinutes", "number", title: "Minimum minutes LR ceiling stays bright after brightening (anti-flicker)", defaultValue: 3, required: true
            input "lrDimVetoMinutes", "number", title: "Minutes since the LR motion sensor last saw motion before the ceiling may dim", defaultValue: 3, required: true
        }

        section("<b>Zones</b>") {
            paragraph "The living room is a dead end: once it has seen someone, it stays occupied until a sensor outside it fires after the living room last did. Sitting still never times the house out; walking out through the kitchen does, and so does the mmWave reading empty for a while with the PIR quiet. The kitchen/dining/hallway zone dims after a few quiet minutes while the room is on and comes straight back on motion."
            input "lrBackstopMinutes", "number", title: "Living room: give up the dead-end inference after this many minutes with no activity anywhere", defaultValue: 45, required: true, width: 6
            input "lrMmwaveEmptyMinutes", "number", title: "...or sooner, once the mmWave has read empty this many minutes with no living-room motion (0 = never)", defaultValue: 20, required: true, width: 6
            input "radarTrustMinutes", "number", title: "Presence radars (kitchen FP1E, living-room mmWave) keep the room on only while a motion sensor has fired within this many minutes (2026-11-13: the kitchen radar reported somebody for 6 h 22 min with nobody there and held the room on all night)", defaultValue: 120, required: true, width: 6
            input "staleSceneMinutes", "number", title: "Motion after this many minutes without any motion re-checks the scene (coming down at 04:30 to a room still on last night's wind-down)", defaultValue: 30, required: true, width: 6
            input "zoneWatchdogMinutes", "number", title: "Zone watchdog: if every sensor in the motion zone has been quiet this many minutes and the zone still says active, start the presence timeout without it (the zone's own timeout is 5 min)", defaultValue: 7, required: true, width: 6
            input "lrExitGraceSeconds", "number", title: "Kitchen-zone activity within this many seconds after living-room activity counts as the same movement", defaultValue: 20, required: true, width: 6
            input "lrMmwaveAnchorSeconds", "number", title: "The living-room mmWave must stay active this many seconds before it counts as living-room motion (its shorter blips are noise; the PIR counts at once)", defaultValue: 45, required: true, width: 6
            input "kzDimMinutes", "number", title: "Kitchen zone dims after this many quiet minutes", defaultValue: 5, required: true, width: 4
            input "kzDimPercent", "number", title: "Dimmed hallway and pendant: percent of their scene level", defaultValue: 30, required: true, width: 4
            input "kzDiningDim", "number", title: "Dimmed dining level", defaultValue: 30, required: true, width: 4
        }
        
        section("<b>TV Time</b>") {
            input "tvTimeSwitch", "capability.switch", title: "TV Time Switch", required: false, description: "Virtual switch to trigger TV Time mode"
        }
        
        section("<b>Scene Settings - Day Mode</b>") {
            input "dayHallwayLevel", "number", title: "Hallway brightness (0-100)", defaultValue: 99
            input "dayKitchenPendantLevel", "number", title: "Kitchen Pendant brightness", defaultValue: 100
            input "dayBookcaseLevel", "number", title: "Bookcase lamps brightness", defaultValue: 50
            input "dayHueLevel", "number", title: "LR Hue lights brightness", defaultValue: 100
            input "dayCansLevel", "number", title: "Kitchen cans brightness (dimmer)", defaultValue: 100
        }
        
        section("<b>Scene Settings - Night Mode</b>") {
            input "nightHallwayLevel", "number", title: "Hallway brightness (0-100)", defaultValue: 80
            input "nightKitchenPendantLevel", "number", title: "Kitchen Pendant brightness", defaultValue: 30
            input "nightBookcaseLevel", "number", title: "Bookcase lamps brightness", defaultValue: 15
            input "nightHueLevel", "number", title: "LR Hue lights brightness", defaultValue: 80
            input "nightCansLevel", "number", title: "Kitchen cans brightness (dimmer)", defaultValue: 60
        }
        
        section("<b>Scene Settings - Predawn (gentle wake)</b>") {
            input "predawnEnd", "text", title: "School days: predawn ends at (HH:mm, 24h; or earlier, near sunrise - see Adaptive Brightness)", defaultValue: "06:15", required: true
            input "predawnEndWeekend", "text", title: "Weekends: predawn ends at (HH:mm, 24h; no sunrise shortcut, blank = same as school days)", defaultValue: "07:30", required: false
            input "noSchoolSwitch", "capability.switch", title: "Optional switch that is on for a weekday without school (a holiday): that morning runs on weekend time", required: false
            input "predawnHallwayLevel", "number", title: "Hallway brightness", defaultValue: 20
            input "predawnKitchenPendantLevel", "number", title: "Kitchen Pendant brightness", defaultValue: 10
            input "predawnBookcaseLevel", "number", title: "Bookcase lamps brightness", defaultValue: 10
            input "predawnHueLevel", "number", title: "LR Hue lights brightness", defaultValue: 30
            input "predawnCansLevel", "number", title: "Kitchen cans brightness (dimmer; 0 = off)", defaultValue: 0
        }

        section("<b>Scene Settings - Wind-down (evening)</b>") {
            input "windDownStart", "text", title: "Wind-down starts at (HH:mm, 24h)", defaultValue: "21:30", required: true
            input "windDownDiningLevel", "number", title: "Dining brightness", defaultValue: 30
            input "windDownHallwayLevel", "number", title: "Hallway brightness", defaultValue: 40
            input "windDownKitchenPendantLevel", "number", title: "Kitchen Pendant brightness", defaultValue: 15
            input "windDownBookcaseLevel", "number", title: "Bookcase lamps brightness", defaultValue: 10
            input "windDownHueLevel", "number", title: "LR Hue lights brightness", defaultValue: 50
            input "windDownCansLevel", "number", title: "Kitchen cans brightness (dimmer; 0 = off)", defaultValue: 0
        }

        section("<b>Color temperature</b>") {
            paragraph "The living-room ceiling, both bookcase lamps and the kitchen pendant follow the scene's color temperature (the Zooz dimmers have none). The day scene runs from the bright-day value down to the night value as it gets darker outside, in the same steps as the brightness."
            input "ctEnabled", "bool", title: "Set color temperature with each scene", defaultValue: true
            input "dayKelvin", "number", title: "Day, bright outside (K)", defaultValue: 4000, width: 3
            input "nightKelvin", "number", title: "Night, and the day scene once dark outside (K)", defaultValue: 2700, width: 3
            input "windDownKelvin", "number", title: "Wind-down (K)", defaultValue: 2400, width: 3
            input "predawnKelvin", "number", title: "Predawn (K)", defaultValue: 2200, width: 3
            input "lrDimKelvin", "number", title: "Living-room ceiling while dimmed for an empty living room (K; a warm glow, never cooler than the scene; 0 = keep the scene's color)", defaultValue: 2200, width: 12
        }

        section("<b>Scene Settings - TV Time</b>") {
            input "tvBookcaseLevel", "number", title: "Bookcase lamps brightness", defaultValue: 15
            input "tvOtherLightsOff", "bool", title: "Turn off other lights?", defaultValue: true
        }
        
        section("<b>Adaptive Brightness</b>") {
            paragraph "Scene levels are scaled by outdoor light so the room comes up gradually at dusk and in the morning: 35% of the scene levels while it is still bright outside, then 55%, 75% and 100% as it gets darker. Every change fades."
            input "adaptiveEnabled", "bool", title: "Enable adaptive brightness", defaultValue: true, submitOnChange: true
            input "adaptiveLux55", "number", title: "Outdoor lux below which levels run at 55%", defaultValue: 400, required: true, width: 4
            input "adaptiveLux75", "number", title: "Outdoor lux below which levels run at 75%", defaultValue: 150, required: true, width: 4
            input "adaptiveLux100", "number", title: "Outdoor lux below which levels run at 100%", defaultValue: 50, required: true, width: 4
            input "cansFactor", "number", title: "Kitchen cans stay off below this factor (0 = a dimmer always follows the room; an on/off switch joins at this factor)", defaultValue: 0, required: true, width: 6
            input "ambientStepMinutes", "number", title: "Minimum minutes between ambient steps", defaultValue: 10, required: true, width: 6
            input "turnOnFadeSeconds", "number", title: "Fade-in when the room turns on (seconds)", defaultValue: 60, required: true, width: 4
            input "ambientFadeSeconds", "number", title: "Fade for ambient steps (seconds)", defaultValue: 45, required: true, width: 4
            input "sceneFadeSeconds", "number", title: "Fade for scene changes (seconds)", defaultValue: 3, required: true, width: 4
            input "predawnSunriseOffset", "number", title: "Predawn ends this many minutes before sunrise when that comes earlier than the predawn end time above (it never runs later than that time)", defaultValue: 20, required: true, width: 6
            input "morningRampMinutes", "number", title: "Dawn curve: minutes from the predawn levels to the full scene once predawn ends, at the latest (brightness and color move together)", defaultValue: 30, required: true, width: 6
            input "dawnMinMinutes", "number", title: "Dawn curve: never faster than this many minutes, even when it is already light outside as predawn ends (weekends)", defaultValue: 10, required: true, width: 6
            input "dawnFullLux", "number", title: "Dawn curve: outdoor lux at which it is complete whatever the clock says, so a clear morning runs ahead of the clock (0 = clock only)", defaultValue: 50, required: true, width: 6
            input "daytimeOnDebounceMinutes", "number", title: "Daytime with bright outdoors: the dark-room condition must hold this many minutes before the lights turn on", defaultValue: 10, required: true, width: 4
            input "duskLuxThreshold", "number", title: "...but once outdoor lux is below this, use the shorter dusk debounce", defaultValue: 1000, required: true, width: 4
            input "duskDebounceMinutes", "number", title: "Dusk debounce (minutes)", defaultValue: 3, required: true, width: 4
            input "darkRoomMinFactor", "number", title: "When the room turned on because it measured dark, never run below this factor (%) until it turns off", defaultValue: 55, required: true
            paragraph "Dining runs 50% / 75% / 100% as the factor reaches 55 / 75 / 100; the cans (a dimmer since 2026-10-14) scale with the factor like the pendants. While the factor is rising (dusk, morning ramp) the living room, hallway and dining never step down; when it is falling (a brightening morning) it steps down one band at a time, at most one step per the interval above."
            paragraph adaptiveStatus()
        }

        section("<b>Dusk lamps (another room)</b>") {
            paragraph "Lamps outside the great room, such as a child's bedroom lamp, that should be on when it gets dark and somebody is home. Once per evening, while somebody is downstairs, they come up gradually as it gets dark outside and their color drifts warmer until the cutoff. Nothing here switches them off, an empty house never switches them on, and a lamp switched off or changed by hand is left alone for the rest of that evening."
            input "duskLamps", "capability.switchLevel", title: "Lamps to switch on at dusk", required: false, multiple: true
            input "duskLampStartLux", "number", title: "They start to glow when outdoor light falls below (lux), and reach full brightness at 10 lux", defaultValue: 400, width: 4
            input "duskLampLeadMinutes", "number", title: "...but no earlier than this many minutes before sunset", defaultValue: 60, width: 4
            input "duskLampOffset", "number", title: "Clock fallback: start this many minutes after sunset whatever the sensor says (full 20 minutes later)", defaultValue: 0, width: 4
            input "duskLampLevel", "number", title: "Full brightness", defaultValue: 100, width: 4
            input "duskLampKelvin", "number", title: "Starting white (K); from there the color only gets warmer, to amber at the cutoff", defaultValue: 2700, width: 4
            input "duskLampCutoff", "text", title: "Nothing starts after, and the color arc ends at (HH:mm, 24h)", defaultValue: "20:00", width: 4
        }

        section("<b>Sensor Health</b>") {
            input "athomStaleMinutes", "number", title: "Treat Athom as dead after no events for (minutes)", defaultValue: 30, required: true
            input "kitchenRadarStaleMinutes", "number", title: "Kitchen radar: ignore an 'occupied' it has not confirmed or changed for this many minutes (it reports activity while somebody is there; 0 = only when the hub marks it offline)", defaultValue: 120, required: true
            input "notifyDevices", "capability.notification", title: "Notify these devices on sensor failure/recovery", multiple: true, required: false
        }

        section("<b>Logging</b>") {
            input "logEnable", "bool", title: "Enable debug logging", defaultValue: true
            input "logEnableMinutes", "number", title: "Disable debug logging after (minutes, 0=never)", defaultValue: 30
        }
        
        section("<b>App Control</b>") {
            input "appPaused", "bool", title: "Pause automation", defaultValue: false, description: "When paused, app will not control lights"
        }
    }
}



// ==================== LIFECYCLE ====================

def installed() {
    log.info "Great Room Lighting Controller installed"
    initialize()
}

def updated() {
    log.info "Great Room Lighting Controller updated"
    unsubscribe()
    unschedule()
    initialize()
}

def initialize() {
    // Validate required devices
    if (!motionZone) {
        log.error "Motion zone not configured"
        return
    }
    
    log.info "Devices configured:"
    log.info "  Motion Zone: ${motionZone?.displayName}"
    log.info "  Living Room Presence: ${livingRoomPresence?.displayName ?: 'not configured'}"
    log.info "  Living Room Motion (PIR): ${lrMotionSensor?.displayName ?: 'not configured'}"
    log.info "  Kitchen Zone Sensors: ${kitchenZoneSensors ? kitchenZoneSensors*.displayName.join(', ') : 'not configured'}"
    log.info "  Kitchen Presence: ${kitchenPresence?.displayName ?: 'not configured'}"
    log.info "  Indoor Lux Sensor: ${indoorLuxSensor?.displayName ?: 'not configured'}"
    log.info "  Indoor Lux Sensor 2: ${indoorLuxSensor2?.displayName ?: 'not configured'}"
    log.info "  Outdoor Lux Sensor: ${outdoorLuxSensor?.displayName ?: 'not configured'}"
    log.info "  Dining: ${diningSwitch?.displayName}"
    log.info "  Hallway: ${hallwaySwitch?.displayName}"
    log.info "  Kitchen Cans: ${kitchenCans?.displayName}"
    log.info "  Kitchen Pendant: ${kitchenPendant?.displayName}"
    log.info "  Bookcase GO: ${bookcaseGOLamp?.displayName}"
    log.info "  Bookcase Color: ${bookcaseColorLamp?.displayName}"
    log.info "  LR Hue: ${lrHueLights?.displayName}"
    log.info "  Activator: ${activatorSwitch?.displayName}"
    log.info "  TV Time Switch: ${tvTimeSwitch?.displayName}"
    
    // Subscribe to motion zone
    subscribe(motionZone, "motion", motionHandler)
    
    // Subscribe to living room presence for zone-based dimming
    if (livingRoomPresence) {
        subscribe(livingRoomPresence, "mmwave", livingRoomPresenceHandler)
        // Also subscribe to mmwave for true presence detection
        subscribe(livingRoomPresence, "mmwave", truePresenceHandler)
        // Its motion attribute (mmWave or PIR) is what the zone app watches: feed the zone watchdog from it too
        subscribe(livingRoomPresence, "motion.active", zoneMemberActiveHandler)
        subscribe(livingRoomPresence, "motion.inactive", zoneMemberQuietHandler)
        subscribe(livingRoomPresence, "pir.active", pirActiveHandler)
    }
    
    // Living-room PIR: second opinion for the zone dim
    if (lrMotionSensor) {
        subscribe(lrMotionSensor, "motion.active", lrMotionHandler)
        subscribe(lrMotionSensor, "motion.active", pirActiveHandler)
        subscribe(lrMotionSensor, "motion.inactive", lrMotionInactiveHandler)
        if (lrMotionSensor.currentMotion == "active") state.lastLrMotionAt = now()
    }

    // Kitchen zone: activity bookkeeping for the dead-end inference, and the quiet-time dim
    if (kitchenZoneSensors) {
        subscribe(kitchenZoneSensors, "motion.active", kzActiveHandler)
        subscribe(kitchenZoneSensors, "motion.active", pirActiveHandler)
        subscribe(kitchenZoneSensors, "motion.inactive", kzInactiveHandler)
    }
    if (kitchenPresence) {
        subscribe(kitchenPresence, "roomState.occupied", kzActiveHandler)
        subscribe(kitchenPresence, "roomState.unoccupied", kzInactiveHandler)
    }
    // Exits: the stairs and the front door end the living-room hold outright (2026-10-29: a walk up the stairs 6 s after
    // the last living-room motion fell inside the 20 s "same movement" grace and the hold ran on)
    if (exitSensors) subscribe(exitSensors, "motion.active", exitHandler)
    if (exitDoors) subscribe(exitDoors, "contact.open", exitHandler)
    if (garageDoor) subscribe(garageDoor, "door", garageDoorHandler)
    if (garageEntryDoor) subscribe(garageEntryDoor, "contact.open", garageEntryHandler)
    // A dimmed kitchen zone stays dimmed across a restart, like the factor and the morning ramp below: an app update
    // never steps the lights (every Done press used to bring a quiet kitchen back to full for five minutes)
    state.kzDimmed = (state.kzDimmed == true && roomIsOn() && !kzActive())
    state.kzQuietSince = kzActive() ? null : (state.kzQuietSince ?: now())
    if (kzActive()) state.kzLastMotionAt = now()
    else if (kitchenZoneSensors && !state.kzDimmed) runIn(((kzDimMinutes ?: 5) as Integer) * 60, "kzDimCheck")

    if (state.duskLamp && state.duskLampDay == new Date().format("yyyy-MM-dd", location.timeZone)) runIn(60, "duskLampStep", [overwrite: true])
    if (state.lastPirAt == null) state.lastPirAt = now()
    armRadarTrust()

    // Subscribe to kitchen presence for true presence detection
    if (kitchenPresence) {
        subscribe(kitchenPresence, "roomState", truePresenceHandler)
    }
    
    // Subscribe to indoor lux sensor for dark room detection
    if (indoorLuxSensor) {
        subscribe(indoorLuxSensor, "illuminance", indoorLuxHandler)
    }
    if (indoorLuxSensor2) {
        subscribe(indoorLuxSensor2, "illuminance", indoorLuxHandler)
    }
    
    // Subscribe to outdoor lux: it drives the adaptive brightness bands
    if (outdoorLuxSensor) {
        subscribe(outdoorLuxSensor, "illuminance", outdoorLuxHandler)
    }
    
    // Subscribe to TV Time switch
    if (tvTimeSwitch) {
        subscribe(tvTimeSwitch, "switch", tvTimeSwitchHandler)
    }
    
    // Subscribe to mode changes - this now drives lightNeeded
    subscribe(location, "mode", modeHandler)
    
    // Subscribe to manual switch changes for override detection
    [diningSwitch, hallwaySwitch, kitchenCans, kitchenPendant, bookcaseGOLamp, bookcaseColorLamp, lrHueLights].findAll { it }.each { dev ->
        subscribe(dev, "switch", manualSwitchHandler)
        if (dev.hasAttribute("level")) subscribe(dev, "level", manualSwitchHandler)
    }
    state.presses = [:]
    state.rampFloor = state.morningRamp ? (state.rampFloor ?: [:]) : null
    removeRetiredSettings()
    
    // Initialize state
    state.presenceActive = (motionZone.currentMotion == "active")
    clearOverrides("app restarted")   // also puts the switch LEDs back
    // TV time survives an app update: the switch is the truth, not a flag every restart used to wipe
    state.tvTimeActive = (tvTimeSwitch?.currentSwitch == "on")
    state.lastAutomationAction = now()
    state.pendingPresenceOff = false
    state.pendingBrightOff = false
    state.turningOff = false
    state.lastLrBrightenTime = 0
    
    // Set lightNeeded based on current mode and indoor lux
    state.lightNeeded = isLightNeeded()
    
    // Schedule 3am TV Time auto-reset
    schedule("0 0 3 * * ?", resetTvTime)

    // Predawn ends at the earlier of the configured time and (sunrise - offset); re-armed just after midnight
    schedule("0 1 0 * * ?", armPredawnEnd)
    armPredawnEnd()
    schedule("0 2 0 * * ?", armPartyEnd)
    armPartyEnd()

    // Adaptive brightness bookkeeping
    // Start from the current band when the room is off; a lit room keeps its committed factor so an app update
    // never steps the lights (the one-band, rate-limited logic moves them)
    if (!roomIsOn() || state.ambientFactor == null) {
        state.ambientFactor = rawAmbientFactor()
        state.ambientChangedAt = now()
    }
    // Keep a morning ramp that is still running across an app update; otherwise a deploy mid-ramp jumps the room to 100%
    if (state.morningRamp && rampFactor() < 100) {
        runIn(dawnStepSeconds(), "morningRampStep")
    } else {
        state.morningRamp = null
    }
    state.pendingDarkOn = false
    state.currentScene = state.currentScene ?: "off"
    runEvery10Minutes(ambientRecheck)

    // Re-evaluate lighting when the wind-down window opens
    def wdParts = (windDownStart ?: "21:30").split(":")
    schedule("0 ${wdParts[1] as Integer} ${wdParts[0] as Integer} * * ?", windDownStarted)

    // Watch the Athom for silent failures
    if (livingRoomPresence) {
        state.athomStaleAlerted = false
        state.athomReconnectTried = false
        runEvery15Minutes(checkSensorHealth)
    }

    // Auto-disable logging after specified time
    if (logEnable && logEnableMinutes && logEnableMinutes > 0) {
        runIn(logEnableMinutes * 60, disableLogging)
    }
    
    logDebug "Initialized. Presence: ${state.presenceActive}, Mode: ${location.mode}, lightNeeded: ${state.lightNeeded}"
    
    // Delay initial evaluation slightly
    runIn(5, delayedInitialEvaluation)
}

def delayedInitialEvaluation() {
    log.info "Initialization complete. State: presence=${state.presenceActive}, lightNeeded=${state.lightNeeded}, mode=${location.mode}, paused=${appPaused}"

    // Check if paused
    if (appPaused) {
        log.info "App is paused - not taking any action"
        return
    }
    
    // If conditions say lights should be ON, turn them on
    if (state.presenceActive && state.lightNeeded && !state.tvTimeActive) {
        log.info "Conditions warrant lights on - applying scene"
        applySceneForNow()
    } else if (roomIsOn() && !state.presenceActive && !state.tvTimeActive) {
        // The zone is already quiet and the room is lit: the update cancelled the running presence timeout, so restart it
        // (otherwise the room stays lit until the next motion event, 2026-10-06)
        state.presenceActive = true
        state.pendingPresenceOff = true
        Integer mins = (presenceTimeout ?: 8) as Integer
        log.info "Room is lit but the motion zone is quiet - presence timeout restarted (${mins} minutes)"
        runIn(mins * 60, presenceTimedOut)
    } else {
        log.info "Waiting for events (motion, mode changes, etc.) to take action..."
        brightRoomSafetyNet()
    }
}

def disableLogging() {
    log.info "Debug logging auto-disabled after ${logEnableMinutes} minutes"
    app.updateSetting("logEnable", false)
}

// ==================== LIGHT NEEDED LOGIC ====================

def isLightNeeded() {
    // Light is needed in Night mode (the outdoor sensor says dusk), or when the indoor sensors read dark.
    // (A cloud-cover rule used to sit here as a third reason. It could only matter in Day mode between about 200 and 700
    // outdoor lux, where the indoor sensors already decide; removed in v1.60 with the weather device.)
    def modeNeedsLight = (location.mode == "Night")

    // Two indoor sensors vote. The kitchen Hue sensor reads real lux: dark below its threshold, and once the lights are on
    // it has to read real daylight (the bright level) before the room may turn off, so the pendants' own light cannot
    // end the night. The bookcase ZSE40 reads a capped percentage that the living-room lights push up by ~40 points,
    // so with the lights on it only counts when it still reads dark; it never gets to say "bright".
    // The living room may be dark while the kitchen is lit, so its vote turns the room on, unless the kitchen already
    // reads above its own ceiling: that is what stopped the 2026-10-23 loop (off at 450 lux, on again at 59%, off, on...).
    // The ceiling sits under the daylight level by more than the lights add at the kitchen sensor, so a room that just
    // turned off for daylight cannot be turned straight back on by the bookcase (2026-11-01: 109 lux with the lights on,
    // ~79 without, dull but lit; the old 150 bar kept the room on all day).
    // "The lights are on" means the automation has a scene up, whichever of its lights are lit (2026-11-08: only the
    // pendant was on, at 100%, the sensor read 54 lux, and counting just the dining and cans took that for daylight).
    // A lamp somebody switched on by hand in a room that is off does not count: it used to move the turn-on bar from
    // 40 to 100 lux, and ten minutes later the whole room came on around it.
    boolean lit = sceneIsLit()
    boolean kitchenDark = sensorDark(indoorLuxSensor2, indoorLuxThreshold2 ?: 40, lit)
    boolean bookcaseDark = sensorDark(indoorLuxSensor, indoorLuxThreshold ?: 50, lit)
    boolean indoorNeedsLight = kitchenDark || (bookcaseDark && !kitchenAboveCeiling())

    // A covered or failed outdoor sensor reads "night" all day and drags the mode with it (2026-10-11: 11,229 lux at
    // 13:56, 31 lux a minute later, and Night mode for the next 23 hours). While the sun is up and the room reads bright,
    // the sensor is overruled: the indoor sensors decide.
    if (outdoorSensorImplausible() && modeNeedsLight && !indoorNeedsLight) {
        modeNeedsLight = false
        warnOutdoorSensor(outdoorLuxSensor?.currentIlluminance)
    }

    logDebug "isLightNeeded: mode=${location.mode} (${modeNeedsLight}), indoor ${indoorReadings()} sceneLit=${lit} (${indoorNeedsLight})"

    return modeNeedsLight || indoorNeedsLight
}

/** Below 50 lux outdoors an hour or more after sunrise and before sunset is not weather; it is a covered sensor, a dead one, or one knocked to face the ground. */
boolean outdoorSensorImplausible() {
    def lux = outdoorLuxSensor?.currentIlluminance
    if (lux == null || (lux as BigDecimal) >= 50) return false
    try {
        long t = now()
        return t > location.sunrise.time + 3600000L && t < location.sunset.time - 3600000L
    } catch (e) {
        return false
    }
}

/** One warning an hour while the outdoor sensor is being overruled. */
void warnOutdoorSensor(outdoorLux) {
    long last = (state.outdoorFaultWarnedAt ?: 0L) as Long
    if (now() - last < 3600000L) return
    state.outdoorFaultWarnedAt = now()
    log.warn "Outdoor sensor reads ${outdoorLux} lux with the sun up - it is covered, faulty or pointing at the ground. Ignoring the mode it set; the indoor sensors (${indoorReadings()}) say the room is bright. Check the sensor."
}

/**
 * One indoor sensor's vote. A lux sensor: dark below its on-threshold with the lights off, and still dark below the
 * bright level with them on (hysteresis wide enough that the pendants cannot talk the room off). A percentage sensor
 * (the Zooz ZSE40) pegs at 100 and gains ~40 points from the room's own lights, so with the lights on its reading
 * only counts when it is still below the on-threshold; a high reading with the lights on means nothing.
 */
boolean sensorDark(dev, Number onThreshold, boolean lightsOn) {
    def lux = dev?.currentIlluminance
    if (lux == null) return false
    BigDecimal on = (onThreshold ?: 0) as BigDecimal
    if (percentSensor(dev) || !lightsOn) return (lux as BigDecimal) < on
    return (lux as BigDecimal) < ((indoorBrightLux2 ?: 100) as BigDecimal)
}

/** The kitchen sensor reads above the bookcase ceiling: the living-room sensor alone may not turn the room on. */
boolean kitchenAboveCeiling() {
    def lux = indoorLuxSensor2?.currentIlluminance
    return lux != null && (lux as BigDecimal) >= ((bookcaseKitchenCeiling ?: 60) as BigDecimal)
}

boolean percentSensor(dev) {
    try {
        return "${dev?.currentState('illuminance')?.unit}" == "%"
    } catch (e) {
        return false
    }
}

/** True when either indoor sensor reads below its turn-on threshold right now (no hysteresis). */
boolean roomMeasuredDark() {
    return sensorDark(indoorLuxSensor2, indoorLuxThreshold2 ?: 40, false) ||
           (sensorDark(indoorLuxSensor, indoorLuxThreshold ?: 50, false) && !kitchenAboveCeiling())
}

String indoorReadings() {
    String a = indoorLuxSensor ? "${indoorLuxSensor.displayName} ${indoorLuxSensor.currentIlluminance}/${indoorLuxThreshold ?: 50}" : "no sensor"
    String b = indoorLuxSensor2 ? ", ${indoorLuxSensor2.displayName} ${indoorLuxSensor2.currentIlluminance}/${indoorLuxThreshold2 ?: 40}-${indoorBrightLux2 ?: 100} (bookcase ceiling ${bookcaseKitchenCeiling ?: 60})" : ""
    return a + b
}

/**
 * Settings left behind by inputs that no longer exist (v1.2x chromecast TV detection, the lux-gated cans, the first
 * party-mode end date; since v1.60 the Sheets webhook with its logging sensor and the cloud-cover rule with its weather
 * device). Some still held a device reference. Removing them changes nothing the code reads.
 */
void removeRetiredSettings() {
    ["cansLuxThreshold", "chromecast", "chromecastIdleDelay", "chromecastPlayDelay", "partyEndDate",
     "webhookUrl", "luxSensor", "weatherDevice", "cloudyThreshold", "cloudyLuxThreshold"].each { String old ->
        if (settings[old] == null) return
        try {
            app.removeSetting(old)
            log.info "Removed retired setting '${old}'"
        } catch (e) {
            log.warn "Could not remove retired setting '${old}': ${e.message}"
        }
    }
    state.remove("manualOverride")   // written since v1.41, never read
    state.remove("lastLoggedLux")    // Sheets logging, removed in v1.60
}

def getDiningLevelForAmbient() {
    // Simple two-level dimming for Edison bulbs (poor dimming granularity)
    // Dark = full brightness, some daylight = dimmed
    def outdoorLux = outdoorLuxSensor?.currentIlluminance ?: 0
    
    def level = (outdoorLux < 100) ? 100 : 50
    
    logDebug "Dining ambient level: outdoorLux=${outdoorLux} -> ${level}%"
    return level
}

/** Morning: past today's predawn end and before noon. Night mode lasts until the outdoor sensor reads 300 lux, which can be mid-morning in winter, so the mode alone cannot tell morning from evening. */
boolean isMorning() {
    def cal = java.util.Calendar.getInstance(location.timeZone)
    Integer nowMins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    return nowMins >= predawnEndMinutes() && nowMins < 12 * 60
}

def isPredawn() {
    // True before today's predawn end (the configured time, or sunrise minus the offset if that is earlier), hub-local time
    def cal = java.util.Calendar.getInstance(location.timeZone)
    def nowMins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    return nowMins < predawnEndMinutes()
}

Integer predawnEndMinutes() {
    // Weekend (or no-school) mornings: their own, later time, and no sunrise shortcut - the point is a slower start
    if (weekendMorning()) {
        Integer w = hhmmMinutes(predawnEndWeekend)
        if (w != null) return w
    }
    def parts = (predawnEnd ?: "06:15").split(":")
    Integer configured = (parts[0] as Integer) * 60 + (parts[1] as Integer)
    if (adaptiveEnabled == false) return configured
    try {
        def cal = java.util.Calendar.getInstance(location.timeZone)
        cal.setTime(location.sunrise)
        Integer sunriseMins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        // The earlier of the two: a late-autumn sunrise (07:47 on 2026-10-28) used to keep the gentle predawn levels going
        // until 07:27 and the ramp until 07:57, long after the house was up and cooking. The clock time is the ceiling.
        return Math.min(configured, sunriseMins - ((predawnSunriseOffset ?: 20) as Integer))
    } catch (e) {
        logDebug "Sunrise lookup failed (${e.message}); using configured predawn end"
        return configured
    }
}

/** Saturday, Sunday, or a weekday the no-school switch marks as a holiday. */
boolean weekendMorning() {
    def cal = java.util.Calendar.getInstance(location.timeZone)
    Integer dow = cal.get(java.util.Calendar.DAY_OF_WEEK)
    if (dow == java.util.Calendar.SATURDAY || dow == java.util.Calendar.SUNDAY) return true
    return noSchoolSwitch?.currentValue("switch") == "on"
}

def armPredawnEnd() {
    unschedule("predawnEnded")
    Integer endMins = predawnEndMinutes()
    def cal = java.util.Calendar.getInstance(location.timeZone)
    Integer nowMins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    if (nowMins < endMins) {
        def t = java.util.Calendar.getInstance(location.timeZone)
        t.set(java.util.Calendar.HOUR_OF_DAY, (endMins / 60) as Integer)
        t.set(java.util.Calendar.MINUTE, endMins % 60)
        t.set(java.util.Calendar.SECOND, 0)
        runOnce(t.getTime(), "predawnEnded")
        logDebug "Predawn ends today at ${String.format('%02d:%02d', (endMins / 60) as Integer, endMins % 60)}"
    }
}

def predawnEnded() {
    // Predawn window just closed - come up gradually (morning ramp) rather than jumping to the full scene
    clearOverrides("predawn ended")
    if (adaptiveEnabled != false) {
        state.morningRamp = [start: now(), minutes: (morningRampMinutes ?: 30) as Integer]
        log.info "Predawn ended - dawn curve to the full scene over ${morningRampMinutes ?: 30} minutes at most (sooner if it gets light outside)"
        runIn(dawnStepSeconds(), "morningRampStep")
    }
    if (state.presenceActive && !state.tvTimeActive) {
        evaluateLighting("predawn window ended")
    }
}

def morningRampStep() {
    if (!state.morningRamp) return
    Integer rf = rampFactor()
    if (rf >= 100) {
        state.morningRamp = null
        state.rampFloor = null
        log.info "Dawn curve complete"
    } else {
        runIn(dawnStepSeconds(), "morningRampStep")
    }
    if (state.presenceActive && state.lightNeeded && !state.tvTimeActive && state.currentScene in ["day", "night"]) {
        reapplyCurrentScene("dawn curve ${((dawnProgress() * 100) as Integer)}%", (ambientFadeSeconds ?: 45) as Integer)
    }
}

def isWindDown() {
    // True at/after the configured wind-down start time (default 21:30), hub-local time
    def parts = (windDownStart ?: "21:30").split(":")
    def startMins = (parts[0] as Integer) * 60 + (parts[1] as Integer)
    def cal = java.util.Calendar.getInstance(location.timeZone)
    def nowMins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    return nowMins >= startMins
}

def windDownStarted() {
    // Wind-down window just opened - ease the lights down if someone is around
    clearOverrides("wind-down started")
    if (state.presenceActive && !state.tvTimeActive) {
        evaluateLighting("wind-down started")
    }
}

def isAthomStale() {
    // True when the Athom has not sent ANY event recently - its readings can't be trusted.
    // The sensor floods illuminance events when alive, so silence means it's dead/throttled.
    // A driver that says it is offline (or stuck connecting) is stale too, whatever its last event's age: a reconnect
    // attempt on an unplugged sensor produces networkStatus events, and those must not read as a recovery.
    if (!livingRoomPresence) return false
    try {
        if (livingRoomPresence.currentValue("networkStatus") in ["offline", "connecting"]) return true
        def last = livingRoomPresence.getLastActivity()
        if (last == null) return true
        def staleMs = (athomStaleMinutes ?: 30) * 60 * 1000
        return (now() - last.time) > staleMs
    } catch (e) {
        logDebug "isAthomStale check failed: ${e.message}"
        return false
    }
}

/** When the kitchen radar last said anything about the room (its state or activity changing), epoch ms; 0 if unknown. */
long kitchenRadarHeardAt() {
    long t = 0L
    ["roomState", "roomActivity"].each { a ->
        try {
            def d = kitchenPresence?.currentState(a)?.date
            if (d != null) t = Math.max(t, d.time as long)
        } catch (e) { }
    }
    return t
}

/**
 * The kitchen radar's word counts only while the sensor is alive (v1.69). Dead means the hub marks it offline, or it
 * says "occupied" and has neither repeated nor changed anything for kitchenRadarStaleMinutes: with somebody in range it
 * reports activity all the time, so a long-unchanged "occupied" is the last word of a sensor that lost power or its
 * network (2026-12-08 17:37; the driver even went back to "online" after a hub restart the next morning).
 */
boolean kitchenRadarAlive() {
    if (!kitchenPresence) return false
    try {
        if (kitchenPresence.currentValue("healthStatus") == "offline") return false
        Integer mins = (kitchenRadarStaleMinutes == null ? 120 : kitchenRadarStaleMinutes) as Integer
        if (mins <= 0 || kitchenPresence.currentValue("roomState") != "occupied") return true
        long heard = kitchenRadarHeardAt()
        return heard == 0L || now() - heard <= mins * 60000L
    } catch (e) {
        logDebug "kitchenRadarAlive check failed: ${e.message}"
        return true
    }
}

boolean kitchenRadarOccupied() {
    return kitchenPresence?.currentValue("roomState") == "occupied" && kitchenRadarAlive()
}

/** Tell somebody once when the kitchen radar dies, and once when it is back. */
void checkKitchenRadarHealth() {
    if (!kitchenPresence) return
    boolean alive = kitchenRadarAlive()
    if (!alive && !state.kitchenRadarAlerted) {
        state.kitchenRadarAlerted = true
        boolean offline = kitchenPresence.currentValue("healthStatus") == "offline"
        long heard = kitchenRadarHeardAt()
        String since = heard ? new Date(heard).format("EEE HH:mm", location.timeZone) : "unknown"
        String what = offline ? "is offline" : "has said 'occupied' without a word since ${since}"
        log.warn "${kitchenPresence.displayName} ${what} - not counting it for presence until it reports again. Check its power."
        notifyAll("Great Room: the kitchen presence sensor ${what}. It is being ignored until it reports again - check that it is plugged in.")
    } else if (alive && state.kitchenRadarAlerted) {
        state.kitchenRadarAlerted = false
        log.info "${kitchenPresence.displayName} is reporting again - counting it for presence"
        notifyAll("Great Room: the kitchen presence sensor is reporting again.")
    }
}

def checkSensorHealth() {
    checkKitchenRadarHealth()
    if (!livingRoomPresence) return
    boolean stale = isAthomStale()
    Integer mins = (athomStaleMinutes ?: 30) as Integer
    if (stale) {
        // Its stuck "active" must not hold the house hostage while it is silent
        unstickMotionZone()
        if (!state.athomStaleAlerted && !state.athomReconnectTried) {
            // First sign of silence: the ESPHome link dies with the driver still saying "online" (2026-10-23, 13:10 to
            // 04:45). Re-opening it is enough to bring the sensor back, so try that and look again before raising the alarm.
            state.athomReconnectTried = true
            if (reconnectAthom(mins)) { runIn(120, "athomRecheck"); return }
        }
        if (!state.athomStaleAlerted) {
            state.athomStaleAlerted = true
            log.warn "Athom presence sensor is stale - no events for over ${mins} minutes and re-opening its connection did not help. Power cycle it."
            notifyAll("Great Room: Athom presence sensor looks dead (no events for ${mins}+ min; re-opening its connection from the hub did not help). Power cycle it.")
        } else {
            reconnectAthom(mins, true)   // keeps trying each check; it costs nothing and catches a power cycle the moment it happens
        }
    } else {
        boolean wasAlerted = state.athomStaleAlerted
        if (state.athomReconnectTried && !wasAlerted) log.info "Athom presence sensor is reporting again after the hub re-opened its connection"
        state.athomReconnectTried = false
        if (wasAlerted) {
            state.athomStaleAlerted = false
            log.info "Athom presence sensor recovered - events flowing again"
            notifyAll("Great Room: Athom presence sensor is reporting again.")
        }
    }
}

def athomRecheck() { checkSensorHealth() }

/** Re-open the Athom's ESPHome connection (the driver's initialize). Returns false when the driver cannot. */
boolean reconnectAthom(Integer mins, boolean quiet = false) {
    if (!livingRoomPresence?.hasCommand("initialize")) return false
    String msg = "Athom presence sensor silent for ${mins}+ min (driver says ${livingRoomPresence.currentValue('networkStatus') ?: 'unknown'}) - re-opening its connection"
    if (quiet) logDebug msg else log.info msg
    livingRoomPresence.initialize()
    return true
}

/**
 * The motion zone is a Hubitat Motion Zone app that counts the Athom as a plain motion sensor. When the Athom dies
 * with motion stuck active, the zone never goes inactive, so the presence timeout never starts and the room never
 * turns off (2026-10-23: the wind-down scene burned from 21:30 to 04:33). While the Athom is silent, the zone's
 * "active" is trusted only if a live sensor agrees; otherwise the presence timeout runs without the zone, and
 * presenceTimedOut already ignores a stale Athom.
 */
void unstickMotionZone() {
    if (motionZone?.currentMotion != "active") return
    if (livingRoomPresence?.currentMotion != "active") return     // the zone is held by something else, it will clear
    if (!state.presenceActive || state.pendingPresenceOff) return
    if (anyLiveSensorActive()) return
    Integer mins = (presenceTimeout ?: 8) as Integer
    log.info "Motion zone is active, but the only active sensor in it is the silent Athom - starting the ${mins}-minute presence timeout without the zone"
    state.pendingPresenceOff = true
    runIn(mins * 60, presenceTimedOut)
}

/** Any motion sensor the app watches other than the Athom. */
boolean anyLiveSensorActive() {
    if (kitchenZoneSensors?.any { it.currentMotion == "active" }) return true
    if (kitchenRadarOccupied() && radarTrusted()) return true
    return lrMotionSensor?.currentMotion == "active"
}

/**
 * The zone device is stuck active (a dead member holds it) and the app has already timed the house out: a live sensor
 * firing is the zone edge the app will never get, so it counts as one. Nothing happens while the zone is working.
 */
void liveSensorWhileZoneStuck(evt) {
    if (state.presenceActive) return
    def zs = motionZone?.currentState("motion")
    if (zs?.value != "active") return
    // The zone's own event is dispatched alongside the sensor's, so a zone that turned active moments ago is not stuck:
    // its handler is simply still on its way (2026-10-28: the scene was applied twice at 05:41 and 06:47). A zone that has
    // been active for minutes while the app thinks the house is empty is the real thing.
    if (zs.date == null || now() - zs.date.time < 90000L) return
    log.info "${evt.displayName} ${evt.value} while the motion zone is stuck active - counting it as the zone turning active"
    zoneActive()
}

def notifyAll(String msg) {
    try {
        notifyDevices?.each { it.deviceNotification(msg) }
    } catch (e) {
        log.warn "Notification failed: ${e.message}"
    }
}

def isTruePresenceDetected() {
    // Check mmWave/radar presence attributes (not just PIR motion)
    // These detect sitting still, unlike motion sensors
    
    def athomPresent = false
    def fp1ePresent = false
    
    // Check Athom mmwave attribute (ignored when the sensor has gone silent)
    if (livingRoomPresence) {
        if (isAthomStale()) {
            logDebug "Athom stale - ignoring its mmwave reading"
        } else {
            def mmwave = livingRoomPresence.currentValue("mmwave")
            athomPresent = (mmwave == "active")
            logDebug "Athom mmwave: ${mmwave} -> ${athomPresent ? 'present' : 'not present'}"
        }
    }
    
    // Check FP1E roomState attribute
    if (kitchenPresence) {
        def roomState = kitchenPresence.currentValue("roomState")
        fp1ePresent = kitchenRadarOccupied()
        logDebug "FP1E roomState: ${roomState}${roomState == 'occupied' && !fp1ePresent ? ' (sensor silent or offline - ignored)' : ''} -> ${fp1ePresent ? 'present' : 'not present'}"
    }
    
    def result = athomPresent || fp1ePresent
    if (result && !radarTrusted()) {
        log.info "Presence radars say somebody is here (athom=${athomPresent}, fp1e=${fp1ePresent}), but no motion sensor has fired in ${radarTrustMinutes ?: 120} min - not counting them"
        return false
    }
    logDebug "True presence detected: ${result} (athom=${athomPresent}, fp1e=${fp1ePresent})"
    return result
}

// ==================== EVENT HANDLERS ====================

def motionHandler(evt) {
    logDebug "Motion event: ${evt.device.displayName} = ${evt.value}"

    if (evt.value == "active") {
        zoneActive()
    } else {
        // Motion zone went inactive - start timeout
        if (state.presenceActive && !state.pendingPresenceOff) {
            state.pendingPresenceOff = true
            def timeoutSeconds = (presenceTimeout ?: 8) * 60
            logDebug "Motion zone inactive - starting ${presenceTimeout} minute timeout"
            runIn(timeoutSeconds, presenceTimedOut)
        }
    }
}

/** The motion zone turned active (or a live sensor stood in for it while the zone is stuck). */
void zoneActive() {
    // Cancel any pending presence timeout
    unschedule(presenceTimedOut)
    unschedule("zoneWatchdog")
    state.pendingPresenceOff = false

    def wasAlreadyPresent = state.presenceActive
    state.presenceActive = true

    // Someone arrived: decide the lighting. While they stay, the lux, mode and schedule handlers keep it current (the
    // sensors report by themselves; the old refresh()-on-every-motion path needed a command no sensor here has)
    if (!wasAlreadyPresent) {
        logDebug "Presence detected - someone is here"
        evaluateLighting("presence activated")
        duskLampCheck("somebody came downstairs")
    }
}

// ==================== DUSK LAMPS ====================

/** Today's sunset as epoch ms, or null. */
Long todaysSunsetMs() {
    try { return getSunriseAndSunset().sunset.time } catch (e) { }
    try { return location.sunset.time } catch (e) { }
    return null
}

/**
 * Lamps in another room (the nursery's giraffe lamp; until v1.66 a fixed 18:30 Hue routine that also ran in an empty
 * house). v1.67: they follow the dusk. Once per evening, while somebody is downstairs, a lamp comes up from 1% as the
 * outdoor light falls (duskLampStartLux down to 10 lux; the clock completes it 20 minutes after sunset + offset, and it
 * never takes less than 5 minutes), then its color drifts warmer until the cutoff: 2700 K to 2000 K, then into amber
 * on a color bulb (not on to red). Nothing new starts after the cutoff and nothing here switches a lamp off. A lamp somebody
 * switched off or re-set by hand is left alone for the rest of that evening: movement downstairs must never relight a
 * sleeping child's room.
 */
void duskLampCheck(String why) {
    if (!duskLamps || appPaused) return
    String today = new Date().format("yyyy-MM-dd", location.timeZone)
    if (state.duskLampDay == today) return
    if (!state.presenceActive) return
    Long sunset = todaysSunsetMs()
    if (sunset == null) return
    long clockStart = sunset + ((duskLampOffset ?: 0) as Long) * 60000L
    long windowStart = sunset - ((duskLampLeadMinutes != null ? duskLampLeadMinutes : 60) as Long) * 60000L
    if (now() < windowStart) return
    BigDecimal startLux = (duskLampStartLux != null ? duskLampStartLux : 400) as BigDecimal
    def lux = outdoorLuxSensor?.currentIlluminance
    boolean darkEnough = startLux > 0 && lux != null && (lux as BigDecimal) < startLux
    if (now() < clockStart && !darkEnough) return
    if (duskMinutesNow() >= duskCutoffMinutes()) return
    state.duskLampDay = today
    state.duskLamp = [start: now(), clockStart: clockStart, best: 0.0, last: [:], done: []]
    log.info "Dusk lamps starting (${why}; outdoor ${lux} lux, sunset ${new Date(sunset).format('HH:mm', location.timeZone)}): ${duskLamps*.displayName.join(', ')}"
    duskLampStep()
}

Integer duskCutoffMinutes() {
    Integer c = hhmmMinutes(duskLampCutoff ?: "20:00")
    return c != null ? c : 20 * 60
}

Integer duskMinutesNow() {
    def cal = java.util.Calendar.getInstance(location.timeZone)
    return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
}

/** Brightness progress 0..1: outdoor light or the clock, whichever is further; never back; at least 5 minutes from the start. */
BigDecimal duskBrightness(Map d) {
    BigDecimal startLux = (duskLampStartLux != null ? duskLampStartLux : 400) as BigDecimal
    BigDecimal endLux = 10.0
    def lux = outdoorLuxSensor?.currentIlluminance
    BigDecimal light = (startLux > endLux && lux != null) ? (startLux - (lux as BigDecimal)) / (startLux - endLux) : 0.0
    BigDecimal clock = (now() - (d.clockStart as Long)) / (20 * 60000.0)
    BigDecimal prog = [light, clock, (d.best ?: 0.0) as BigDecimal].max()
    BigDecimal cap = (now() - (d.start as Long)) / (5 * 60000.0)
    if (prog > cap) prog = cap
    return prog < 0.0 ? 0.0 : (prog > 1.0 ? 1.0 : prog)
}

/** Color progress 0..1: from the start of the evening's run to the cutoff. */
BigDecimal duskWarmth(Map d) {
    def cal = java.util.Calendar.getInstance(location.timeZone)
    Integer c = duskCutoffMinutes()
    cal.set(java.util.Calendar.HOUR_OF_DAY, (c / 60) as Integer); cal.set(java.util.Calendar.MINUTE, c % 60); cal.set(java.util.Calendar.SECOND, 0)
    long end = cal.timeInMillis
    long start = d.start as Long
    if (end <= start) return 1.0
    BigDecimal q = (now() - start) / ((end - start) as BigDecimal)
    return q < 0.0 ? 0.0 : (q > 1.0 ? 1.0 : q)
}

def duskLampStep() {
    Map d = state.duskLamp as Map
    if (!d || !duskLamps || appPaused) return
    BigDecimal prog = duskBrightness(d)
    if (prog > ((d.best ?: 0.0) as BigDecimal)) d.best = prog
    BigDecimal q = duskWarmth(d)
    Integer target = (duskLampLevel ?: 100) as Integer
    Integer level = Math.max(1, Math.round((target * prog) as double) as Integer)
    Integer kStart = (duskLampKelvin ?: 2700) as Integer
    Map last = (d.last ?: [:]) as Map
    List done = (d.done ?: []) as List
    duskLamps.each { dev ->
        String id = dev.id.toString()
        if (id in done) return
        Integer was = last[id] as Integer
        if (was != null) {
            // Ours to move only while it is as we left it: off, or a level we did not set, is somebody's choice
            Integer cur = (dev.currentValue("level") ?: 0) as Integer
            if (dev.currentSwitch != "on" || Math.abs(cur - was) > 4) {
                done << id
                log.info "${dev.displayName} was ${dev.currentSwitch != 'on' ? 'switched off' : 'set to ' + cur + '%'} by hand - left alone for the rest of the evening"
                return
            }
        } else if (dev.currentSwitch == "on") {
            done << id       // already on when the evening's run began: theirs
            return
        }
        try {
            if (q < 0.5 || !dev.hasCommand("setColor")) {
                Integer k = (kStart - ((kStart - 2000) * Math.min(1.0, q * 2))) as Integer
                k = Math.max(2000, ((Math.round(k / 50.0) as Integer) * 50))
                if (dev.hasCommand("setColorTemperature")) dev.setColorTemperature(k, level, 100)
                else dev.setLevel(level, 100)
            } else {
                // from the candle white into amber (hue 9 to 7, about 32 to 25 degrees), deepening; it stops well short
                // of red (v1.68, by request: the first arc ran on to hue 4, orange-red)
                BigDecimal r = (q - 0.5) * 2
                dev.setColor([hue: Math.round((9 - 2 * r) as double) as Integer, saturation: Math.round((75 + 15 * r) as double) as Integer, level: level])
            }
            last[id] = level
        } catch (e) {
            log.warn "${dev.displayName}: dusk lamp command failed (${e.message})"
        }
    }
    d.last = last; d.done = done
    state.duskLamp = d
    boolean live = duskLamps.any { !(it.id.toString() in done) }
    if (live && duskMinutesNow() < duskCutoffMinutes() && q < 1.0) runIn(120, "duskLampStep", [overwrite: true])
    else logDebug "Dusk lamps: finished for the evening"
}

def presenceTimedOut() {
    logDebug "Presence timeout reached - checking true presence"
    
    // Check if someone is still present via mmWave/radar
    if (isTruePresenceDetected()) {
        logDebug "True presence still detected - keeping lights on"
        state.pendingPresenceOff = false
        // Re-check in 2 minutes
        runIn(120, presenceTimedOut)
        return
    }

    // Dead-end inference: the living room last saw someone and nothing outside it has moved since, so they are still there
    if (lrSticky()) {
        long quietMin = (now() - ((state.lastLrMotionAt ?: 0L) as Long)) / 60000L
        long mmEmpty = mmwaveEmptyMinutes()
        String mmText = mmEmpty < 0 ? "mmWave not reading empty" : "mmWave empty ${mmEmpty} min of ${lrMmwaveEmptyMinutes ?: 20}"
        log.info "Presence timeout, but the living room is a dead end and nothing outside it has moved since it was last occupied (${quietMin} min ago) - keeping the lights (${mmText}; backstop ${lrBackstopMinutes ?: 45} min)"
        state.pendingPresenceOff = false
        runIn(300, presenceTimedOut)
        return
    }
    

    long mmEmpty = mmwaveEmptyMinutes()
    long lrQuiet = state.lastLrMotionAt ? (now() - (state.lastLrMotionAt as Long)) / 60000L : -1L
    log.info "Presence timeout - nobody detected (mmWave ${mmEmpty < 0 ? 'not reading empty' : 'empty ' + mmEmpty + ' min'}, living room quiet ${lrQuiet} min) - turning off"
    state.presenceActive = false
    state.pendingPresenceOff = false
    clearOverrides("everyone left")
    evaluateLighting("presence timeout")
}

def truePresenceHandler(evt) {
    logDebug "True presence event: ${evt.device.displayName} ${evt.name} = ${evt.value}"
    
    // If presence detected and we have a pending timeout, cancel it
    if ((evt.value == "active" || evt.value == "occupied") && state.pendingPresenceOff) {
        logDebug "True presence detected - canceling pending timeout"
        unschedule(presenceTimedOut)
        state.pendingPresenceOff = false
    }
}

def indoorLuxHandler(evt) {
    def lux = (evt.value as BigDecimal).intValue()
    boolean second = indoorLuxSensor2 && ("${evt.deviceId}" == "${indoorLuxSensor2.id}")
    def threshold = second ? (indoorLuxThreshold2 ?: 40) : (indoorLuxThreshold ?: 50)
    String who = evt.displayName
    
    logDebug "Indoor lux changed: ${who} ${lux} (threshold: ${threshold})"
    
    // If presence is active, check if lighting needs to change
    if (state.presenceActive && !state.tvTimeActive) {
        def wasLightNeeded = state.lightNeeded
        state.lightNeeded = isLightNeeded()
        
        if (wasLightNeeded != state.lightNeeded) {
            if (state.lightNeeded) {
                // Got darker - cancel any pending off
                unschedule(turnOffDueToBright)
                state.pendingBrightOff = false
                if (sceneIsLit()) {
                    // A scene is already up: the reading only came back under the daylight level while the turn-off
                    // countdown ran, so there is nothing to turn on (2026-11-09 13:50: this logged "confirming for 10
                    // minutes before turning on" and re-applied the scene at 14:00 on a room that had never gone off)
                    log.info "Indoor readings back under the daylight level (${indoorReadings()}) - the lights stay on"
                } else if (daytimeDebounceApplies()) {
                    // Bright outside, dim inside: make the condition hold before lighting the whole room in daylight.
                    // A passing cloud at midday gets the long debounce; real dusk (outdoor already under duskLuxThreshold) the short one.
                    Integer mins = darkRoomDebounceMinutes()
                    if (!state.pendingDarkOn) {
                        state.pendingDarkOn = true
                        state.pendingDarkMins = mins
                        log.info "Room reads dark (${indoorReadings()}) in daylight (outdoor ${outdoorLuxSensor?.currentIlluminance} lux) - confirming for ${mins} minutes before turning on"
                        runIn(mins * 60, "confirmDarkRoom")
                    }
                } else {
                    log.info "Room reads dark (${indoorReadings()}) - turning on lights"
                    evaluateLighting("indoor lux changed to ${lux}")
                }
            } else {
                // Got brighter - cancel a pending daytime turn-on, delay 10 minutes before turning off
                if (state.pendingDarkOn) {
                    unschedule("confirmDarkRoom")
                    state.pendingDarkOn = false
                    log.info "Indoor readings back above threshold (${indoorReadings()}) - daytime turn-on cancelled"
                }
                if (!state.pendingBrightOff && sceneIsLit()) {
                    log.info "Indoor readings rose above threshold (${indoorReadings()}) - will turn off in 10 minutes if still bright"
                    state.pendingBrightOff = true
                    runIn(600, turnOffDueToBright)  // 10 minutes
                }
            }
        } else if (state.pendingBrightOff && state.lightNeeded) {
            // Lux dropped back below threshold while waiting - cancel pending off
            log.info "Indoor lux dropped below threshold - canceling pending off"
            unschedule(turnOffDueToBright)
            state.pendingBrightOff = false
        }
    }
}

def turnOffDueToBright() {
    state.pendingBrightOff = false

    // Verify still bright before turning off (both sensors, same hysteresis as the turn-on decision)
    state.lightNeeded = isLightNeeded()
    if (!state.lightNeeded && state.presenceActive && !state.tvTimeActive) {
        log.info "Still bright after 10 minutes (${indoorReadings()}) - turning off lights"
        evaluateLighting("bright for 10+ minutes")
    } else {
        log.info "Conditions changed - not turning off (${indoorReadings()})"
    }
}

def outdoorLuxHandler(evt) {
    def lux = evt.value.toInteger()

    if (adaptiveEnabled != false) {
        // Adaptive: a band change re-applies the whole scene (dining included) with a slow fade
        ambientStep("outdoor lux ${lux}")
        return
    }
    
    // Legacy path: only the dining level follows outdoor light
    def newDiningLevel = getDiningLevelForAmbient()
    def lastDiningLevel = state.lastDiningLevel ?: 100
    if (newDiningLevel != lastDiningLevel && state.presenceActive && state.lightNeeded && !state.tvTimeActive) {
        state.lastDiningLevel = newDiningLevel
        log.info "Outdoor lux ${lux} -> dining level ${newDiningLevel}%"
        if (!overridden(diningSwitch)) diningSwitch?.setLevel(newDiningLevel)
    }
}

def tvTimeSwitchHandler(evt) {
    logDebug "TV Time switch: ${evt.value}"
    
    if (evt.value == "on") {
        logDebug "Activating TV Time"
        state.tvTimeActive = true
        clearOverrides("TV time")
        evaluateLighting("TV Time activated")
    } else {
        logDebug "Deactivating TV Time"
        state.tvTimeActive = false
        evaluateLighting("TV Time deactivated")
    }
}

def resetTvTime() {
    // Auto-reset at 3am in case TV Time was left on
    if (state.tvTimeActive || tvTimeSwitch?.currentSwitch == "on") {
        log.info "3am auto-reset: turning off TV Time"
        state.tvTimeActive = false
        tvTimeSwitch?.off()
    }
}

def livingRoomPresenceHandler(evt) {
    logDebug "Living room presence: ${evt.value}"
    // The mmWave blips for a few seconds on nothing (a fan, a curtain); such a blip must not anchor the dead-end
    // inference or the PIR veto, so it counts as living-room motion only once it has stayed active for a while.
    // The bookcase PIR counts immediately (lrMotionHandler).
    if (evt.value == "active") {
        runIn(Math.max(5, (lrMmwaveAnchorSeconds ?: 45) as Integer), "lrMmwaveAnchor")
    } else {
        unschedule("lrMmwaveAnchor")
    }

    // Check if lights are actually on (not relying on state variables)
    def lightsOn = lrHueLights?.currentSwitch == "on"

    // If lights are on and not in override/TV mode, adjust zone levels
    if (lightsOn && !state.tvTimeActive) {

        if (evt.value == "active") {
            // Cancel any pending dim and immediately brighten (LR ceiling only)
            unschedule(applyLrDimmed)
            applyLrZoneLevel(true)
        } else {
            // Delay before dimming to avoid flicker
            logDebug "LR inactive - will dim in ${lrDimDelay ?: 60} seconds"
            runIn(lrDimDelay ?: 60, applyLrDimmed)
        }
    }
}

/** The mmWave has stayed active for lrMmwaveAnchorSeconds: that is real presence, not a blip. */
def lrMmwaveAnchor() {
    def st = livingRoomPresence?.currentState("mmwave")
    if (st?.value == "active") {
        // Dated when the mmWave went active, not when this anchor fired: the 45 s wait used to post-date the living room's
        // last motion past an exit seen in between (stairs at 06:47:53, anchor at 06:48:02 on 2026-10-29)
        state.lastLrMotionAt = st.date ? st.date.time : now()
        logDebug "mmWave active for ${lrMmwaveAnchorSeconds ?: 45}s - counts as living-room motion"
    }
}

/** Somebody went up the stairs or out the front door: whatever the living room last saw, that person left it. */
/**
 * Arriving through the garage after dark: the door opens while the downstairs is empty, so the room comes up before
 * anybody reaches a motion sensor. Leaving the same way passes the kitchen sensors first (presence is active, or the
 * kitchen side moved in the last few minutes), so a departure does nothing. With no motion afterwards the room goes
 * off again after the presence timeout.
 */
def garageDoorHandler(evt) {
    if (!(evt.value in ["opening", "open"])) return
    if (now() - ((state.garageArrivalAt ?: 0L) as Long) < 120000L) return     // "opening" then "open": one arrival
    if (appPaused || state.presenceActive || state.tvTimeActive) return
    long kzQuiet = now() - ((state.kzLastMotionAt ?: 0L) as Long)
    if (kzQuiet < 5 * 60000L) { logDebug "Garage ${evt.value}: the kitchen side moved ${(kzQuiet / 1000) as Long} s ago - a departure, not an arrival"; return }
    if (!isLightNeeded()) { logDebug "Garage ${evt.value}: light not needed - nothing to do"; return }
    state.garageArrivalAt = now()
    log.info "Garage door ${evt.value} with the downstairs empty and dark - lighting the room for the walk in"
    // After Garage Door Blink's 4 s signal on the pendant: the bridge puts the pendant back as it was when the signal
    // ends, and a scene sent in the middle of it could be undone
    runIn(6, "garageArrival")
}

/**
 * The door from the garage into the house (v1.64): the same arrival, at the moment somebody actually walks in. It also
 * covers coming in when the big door was already open, or after a long spell in the garage. A departure passes the
 * kitchen sensors first, as above.
 */
def garageEntryHandler(evt) {
    if (appPaused || state.presenceActive || state.tvTimeActive) return
    long kzQuiet = now() - ((state.kzLastMotionAt ?: 0L) as Long)
    if (kzQuiet < 5 * 60000L) { logDebug "${evt.displayName} open: the kitchen side moved ${(kzQuiet / 1000) as Long} s ago - a departure, not an arrival"; return }
    if (now() - ((state.garageArrivalAt ?: 0L) as Long) < 6000L) return     // the big door's arrival is about to run, after the pendant signal
    if (!isLightNeeded()) { logDebug "${evt.displayName} open: light not needed - nothing to do"; return }
    state.garageArrivalAt = now()
    unschedule("garageArrival")
    log.info "${evt.displayName} opened with the downstairs empty and dark - lighting the room"
    garageArrival()
}

def garageArrival() {
    if (appPaused || state.presenceActive || state.tvTimeActive) return    // motion got there first, or TV time
    zoneActive()
    if (motionZone?.currentValue("motion") != "active" && !state.pendingPresenceOff) {
        state.pendingPresenceOff = true
        runIn(((presenceTimeout ?: 8) as Integer) * 60, presenceTimedOut)
    }
}

def exitHandler(evt) {
    state.exitAt = now()
    logDebug "Exit seen: ${evt.displayName} ${evt.value}"
}

/** Living room occupied: the mmWave says active, the PIR saw motion within lrDimVetoMinutes, or the dead-end inference holds. */
boolean livingRoomOccupied() {
    boolean mm = (livingRoomPresence && !isAthomStale()) ? (livingRoomPresence.currentValue("mmwave") == "active") : true
    return mm || pirRecent() || lrSticky()
}

/**
 * Dead-end inference. The only way out of the living room passes the kitchen-zone sensors, so if the living room
 * fired more recently than anything outside it (allowing a short grace for the same movement tripping both),
 * the person is still in there, however still they sit. Expires after lrBackstopMinutes of silence everywhere.
 */
boolean lrSticky() {
    if (!kitchenZoneSensors && !kitchenPresence) return false
    long lr = (state.lastLrMotionAt ?: 0L) as Long
    if (lr == 0L) return false
    if (now() - lr > ((lrBackstopMinutes ?: 45) as Long) * 60000L) return false
    if (mmwaveSaysEmpty(lr)) return false
    if (((state.exitAt ?: 0L) as Long) > lr) return false     // the stairs or the front door saw them leave
    long kz = (state.kzLastMotionAt ?: 0L) as Long
    return lr + ((lrExitGraceSeconds ?: 20) as Long) * 1000L >= kz
}

/**
 * The mmWave gets a vote against the dead-end hold: alive, reading empty for lrMmwaveEmptyMinutes, and no living-room
 * motion of any kind in that time (PIR or anchored mmWave) means the room is empty. 2026-10-25: the house left at 08:39
 * by a door no sensor covers and the hold kept the lights until 10:12 while the mmWave said empty throughout.
 * A blip restarts the clock, so this only ever shortens a hold on a room the mmWave has not seen anyone in.
 */
boolean mmwaveSaysEmpty(long lastLrMotion) {
    if (!livingRoomPresence || isAthomStale()) return false
    Integer mins = (lrMmwaveEmptyMinutes ?: 20) as Integer
    if (mins <= 0) return false
    def st = livingRoomPresence.currentState("mmwave")
    if (st?.value != "inactive" || st.date == null) return false
    long quietMs = mins * 60000L
    if (lrMotionSensor?.currentMotion == "active") return false
    return (now() - st.date.time) >= quietMs && (now() - lastLrMotion) >= quietMs
}

/** How long the mmWave has read empty, in whole minutes, for log lines (-1 when it is not reading empty). */
long mmwaveEmptyMinutes() {
    def st = livingRoomPresence?.currentState("mmwave")
    if (st?.value != "inactive" || st.date == null) return -1L
    return (now() - st.date.time) / 60000L
}

// ==================== KITCHEN ZONE (everything outside the living room) ====================

boolean kzActive() {
    if (kitchenZoneSensors?.any { it.currentMotion == "active" }) return true
    return kitchenRadarOccupied()
}

def kzActiveHandler(evt) {
    Long quietSince = state.kzQuietSince as Long
    state.kzQuietSince = null
    state.kzLastMotionAt = now()
    unschedule("kzDimCheck")
    unschedule("zoneWatchdog")
    if (quietSince != null) releaseOffHolds(quietSince, "${evt.displayName} ${evt.value}")
    if (state.kzDimmed) kzRestore("${evt.displayName} ${evt.value}")
    liveSensorWhileZoneStuck(evt)
}

/**
 * An off press lasts until you have left the kitchen side and come back. Until v1.60 it lasted until the next scene
 * change or six hours: on 2026-11-09 a hallway switched off at 15:29 would have sat out the whole evening's comings and
 * goings. A kitchen-zone light that is held OFF by hand goes back to the automation when the zone is entered after
 * kzDimMinutes of quiet, counted from the press if that came later (a press made while standing still in a "quiet"
 * kitchen must not be undone by the next step). Levels set by hand, and the living-room lights, keep the old rule.
 */
void releaseOffHolds(long quietSince, String why) {
    if (partyActive()) return
    long needMs = ((kzDimMinutes ?: 5) as Long) * 60000L
    Map presses = (state.presses ?: [:]) as Map
    List back = []
    [diningSwitch, hallwaySwitch, kitchenCans, kitchenPendant].findAll { it }.each { dev ->
        if (!overridden(dev) || effectiveLevel(dev) != 0) return
        long pressAt = (((presses[dev.id.toString()] ?: [:]) as Map).at ?: 0L) as Long
        if (now() - Math.max(quietSince, pressAt) < needMs) return
        dropOverride(dev)
        back << dev
    }
    if (!back) return
    long mins = (now() - quietSince) / 60000L
    log.info "Kitchen zone entered again (${why}) after ${mins} quiet minutes - ${back*.displayName.join(', ')}, switched off by hand, ${back.size() == 1 ? 'is' : 'are'} back with the automation"
    // Bring them up with the scene that is running; with no scene up they simply join the next one
    if (!appPaused && state.presenceActive && state.lightNeeded && !state.tvTimeActive && (state.currentScene ?: "off") != "off") {
        state.lastAutomationAction = now()
        applySceneForNow()
    }
}

def kzInactiveHandler(evt) {
    if (kzActive()) return
    if (state.kzQuietSince == null) state.kzQuietSince = now()
    runIn(((kzDimMinutes ?: 5) as Integer) * 60, "kzDimCheck", [overwrite: true])
    // The zone's own inactive edge never comes while a silent Athom holds it; the kitchen going quiet is the next best cue
    if (isAthomStale()) unstickMotionZone()
    zoneMemberQuietHandler(evt)
}

// ==================== MOTION VS. RADAR ====================

/**
 * A motion sensor (a PIR: the kitchen-side sensors, the living-room bookcase sensor, the Athom's own PIR) fired. Radars
 * (the kitchen FP1E, the Athom's mmWave) see a person sitting still, but they also see things that are not people; a
 * PIR does not. Every PIR event renews the radars' trust, and the first one after a long quiet re-checks the scene.
 */
def pirActiveHandler(evt) {
    long prev = (state.lastPirAt ?: 0L) as Long
    state.lastPirAt = now()
    armRadarTrust()
    long quietMin = (now() - prev) / 60000L
    if (state.presenceActive && prev > 0L && quietMin >= ((staleSceneMinutes ?: 30) as Long) && !state.tvTimeActive) {
        log.info "${evt.displayName} motion after ${quietMin} minutes without any - re-checking the scene"
        evaluateLighting("motion after ${quietMin} quiet minutes")
    }
}

/** The radars count while a PIR has fired within radarTrustMinutes. */
boolean radarTrusted() {
    long mins = ((radarTrustMinutes != null ? radarTrustMinutes : 120) as Long)
    if (mins <= 0) return true
    return now() - ((state.lastPirAt ?: now()) as Long) < mins * 60000L
}

void armRadarTrust() {
    long mins = ((radarTrustMinutes != null ? radarTrustMinutes : 120) as Long)
    if (mins <= 0) return
    long left = mins * 60000L - (now() - ((state.lastPirAt ?: now()) as Long))
    long secs = (long) (left / 1000L) + 30L
    runIn((secs < 60L ? 60L : secs) as Integer, "radarTrustExpired", [overwrite: true])
}

/**
 * No motion sensor has fired for radarTrustMinutes while the room is on: whatever the radars see, start the presence
 * timeout. presenceTimedOut no longer counts them, so the room goes off unless something moves first.
 */
def radarTrustExpired() {
    if (radarTrusted()) { armRadarTrust(); return }
    if (!state.presenceActive || state.pendingPresenceOff) return
    long quiet = (now() - ((state.lastPirAt ?: 0L) as Long)) / 60000L
    Integer mins = (presenceTimeout ?: 8) as Integer
    log.warn "No motion sensor has fired in ${quiet} min; only the presence radars say somebody is here (kitchen ${kitchenPresence?.currentValue('roomState') ?: '-'}, living room mmWave ${livingRoomPresence?.currentValue('mmwave') ?: '-'}) - not trusting them, starting the ${mins}-minute presence timeout"
    state.pendingPresenceOff = true
    runIn(mins * 60, presenceTimedOut)
}

/** A zone member reported motion: the zone is not quiet, so the watchdog stands down. */
def zoneMemberActiveHandler(evt) {
    unschedule("zoneWatchdog")
    liveSensorWhileZoneStuck(evt)
}

/**
 * A zone member went quiet. If every member is quiet, the zone device should follow within its own activity timeout
 * (5 min); the watchdog gives it that plus a grace period and then stops waiting for it. 2026-10-29: every sensor was
 * quiet from 05:50 to 06:47 and the Motion Zone app never went inactive, so the room stayed lit for an hour with the
 * Athom alive and well (the v1.45 fallback only covered a silent Athom).
 */
def zoneMemberQuietHandler(evt) {
    if (anyZoneMemberActive()) return
    if (!state.presenceActive || state.pendingPresenceOff) return
    runIn(Math.max(60, ((zoneWatchdogMinutes ?: 7) as Integer) * 60), "zoneWatchdog", [overwrite: true])
}

def zoneWatchdog() {
    if (motionZone?.currentMotion != "active") return
    if (anyZoneMemberActive()) return
    if (!state.presenceActive || state.pendingPresenceOff) return
    Integer mins = (presenceTimeout ?: 8) as Integer
    log.warn "Motion zone still active ${zoneWatchdogMinutes ?: 7} min after every sensor in it went quiet - starting the ${mins}-minute presence timeout without it"
    state.pendingPresenceOff = true
    runIn(mins * 60, presenceTimedOut)
}

/** Any zone member reporting motion, counting the Athom only while it is alive. */
boolean anyZoneMemberActive() {
    if (anyLiveSensorActive()) return true
    return livingRoomPresence && !isAthomStale() && livingRoomPresence.currentMotion == "active" && radarTrusted()
}

def kzDimCheck() {
    if (state.kzDimmed || kzActive()) return
    if (!(state.currentScene in ["day", "night"]) || !roomIsOn()) return
    if (state.tvTimeActive) return
    Map full = state.kzFull as Map
    if (!full) return
    state.kzDimmed = true
    state.lastAutomationAction = now()
    Integer h = kzDimOf(full.hallway as Integer)
    Integer p = kzDimOf(full.pendant as Integer)
    Integer d = (kzDiningDim ?: 30) as Integer
    setLevelSmooth(hallwaySwitch, h, 5)
    setLevelSmooth(kitchenPendant, p, 5)
    setLevelSmooth(diningSwitch, d, 5)
    Integer c = kzCansDim(cansFromFull(full.cans))
    applyCansLevel(c, 5)
    log.info "Kitchen zone quiet for ${kzDimMinutes ?: 5} min - dimmed (hallway ${h}%, pendant ${p}%, dining ${d}%, cans ${cansText(c)}); living room ${livingRoomOccupied() ? 'occupied' : 'empty'}"
}

def kzRestore(String reason) {
    state.kzDimmed = false
    if (!(state.currentScene in ["day", "night"]) || !roomIsOn()) return
    if (state.tvTimeActive) return
    Map full = state.kzFull as Map
    if (!full) return
    state.lastAutomationAction = now()
    setLevelSmooth(hallwaySwitch, full.hallway as Integer, 5)
    setLevelSmooth(kitchenPendant, full.pendant as Integer, 5)
    setLevelSmooth(diningSwitch, full.dining as Integer, 5)
    Integer c = cansFromFull(full.cans)
    applyCansLevel(c, 5)
    log.info "Kitchen zone active (${reason}) - restored (hallway ${full.hallway}%, pendant ${full.pendant}%, dining ${full.dining}%, cans ${cansText(c)})"
}

/** The cans while the kitchen zone is quiet: a dimmer dims like the hallway, an on/off switch goes off. */
Integer kzCansDim(Integer full) {
    if (!full || full <= 0) return 0
    return cansDimmable() ? kzDimOf(full) : 0
}

/** kzFull.cans was a boolean before v1.43; read either shape. */
Integer cansFromFull(def v) {
    if (v == null) return 0
    if (v instanceof Boolean) return v ? 100 : 0
    return (v as Integer)
}

String cansText(Integer level) {
    if (!level || level <= 0) return "off"
    return cansDimmable() ? "${level}%" : "on"
}

Integer kzDimOf(Integer full) {
    Integer pct = Math.max(5, Math.min(100, (kzDimPercent ?: 30) as Integer))
    return Math.max(5, Math.round((full * pct) / 100.0d) as Integer)
}

boolean pirRecent() {
    if (!lrMotionSensor) return false
    if (lrMotionSensor.currentMotion == "active") return true
    return pirVetoRemainingMs() > 0
}

long pirVetoRemainingMs() {
    long vetoMs = ((lrDimVetoMinutes ?: 3) as Long) * 60000L
    return vetoMs - (now() - ((state.lastLrMotionAt ?: 0L) as Long))
}

/** The living-room PIR went quiet: with a silent Athom holding the zone, this is the only cue the zone would have had. */
def lrMotionInactiveHandler(evt) {
    if (isAthomStale()) unstickMotionZone()
    zoneMemberQuietHandler(evt)
}

def lrMotionHandler(evt) {
    state.lastLrMotionAt = now()
    unschedule("zoneWatchdog")
    liveSensorWhileZoneStuck(evt)
    // The mmWave said the room was empty but the PIR disagrees: bring the ceiling back, then let the normal dim check run again
    if (state.lrDimmed && lrHueLights?.currentSwitch == "on" && !state.tvTimeActive) {
        log.info "${evt.displayName} saw motion while the LR ceiling was dimmed (mmWave says ${livingRoomPresence?.currentValue('mmwave')}) - brightening"
        unschedule(applyLrDimmed)
        applyLrZoneLevel(true)
        runIn(lrDimDelay ?: 60, applyLrDimmed)
    }
}

def applyLrDimmed() {
    // Never dim on a dead sensor's last word - fail bright
    if (isAthomStale()) {
        logDebug "Athom stale - skipping LR dim (fail bright)"
        return
    }

    // Verify still inactive and conditions still apply
    def mmwaveState = livingRoomPresence?.currentValue("mmwave")
    def lightsOn = lrHueLights?.currentSwitch == "on"

    if (mmwaveState != "inactive" || !lightsOn || state.tvTimeActive) {
        return
    }

    // PIR veto: someone sitting still fools the mmWave but not a PIR that saw them move a minute ago
    if (pirRecent()) {
        Integer waitSec = Math.max(5, ((pirVetoRemainingMs() / 1000) as Integer) + 1)
        if (lrMotionSensor?.currentMotion == "active") waitSec = Math.max(waitSec, ((lrDimVetoMinutes ?: 3) as Integer) * 60)
        logDebug "LR dim deferred ${waitSec}s (${lrMotionSensor?.displayName} saw motion recently)"
        runIn(waitSec, applyLrDimmed)
        return
    }

    // Anti-flap: never dim inside the bright-hold window; re-check when it expires
    def holdMs = (lrBrightHoldMinutes ?: 3) * 60 * 1000
    def sinceBrighten = now() - ((state.lastLrBrightenTime ?: 0) as Long)
    if (sinceBrighten < holdMs) {
        def waitSec = (((holdMs - sinceBrighten) / 1000) as Integer) + 1
        logDebug "LR dim deferred ${waitSec}s (bright-hold active)"
        runIn(waitSec, applyLrDimmed)
        return
    }

    applyLrZoneLevel(false)
}

def applyLrZoneLevel(Boolean occupied) {
    // Zone dimming touches ONLY the LR ceiling - other lights keep their scene levels
    String kind = sceneForNow()
    def fullLevel = kind == "predawn" ? (predawnHueLevel ?: 30) : kind == "winddown" ? (windDownHueLevel ?: 50) : kind == "night" ? (nightHueLevel ?: 80) : (dayHueLevel ?: 100)
    def lrLevel = scaled(occupied ? fullLevel : ((fullLevel * 50 / 100) as Integer))
    if (kind == "day") {
        Integer preLr = (predawnHueLevel ?: 30) as Integer
        lrLevel = floored(lrHueLights, dawnBlend(occupied ? preLr : ((preLr * 50 / 100) as Integer), lrLevel as Integer))
    }
    if (occupied) {
        state.lastLrBrightenTime = now()
    }
    state.lrDimmed = !occupied
    if (lrHueLights?.currentLevel == lrLevel && lrHueLights?.currentSwitch == "on") {
        logDebug "LR zone level already ${lrLevel}% - skipping"
        return
    }
    state.lastAutomationAction = now()
    // Level and color in one command where the driver takes it (v1.70): dimmed is a warm glow, occupied is the scene's
    // color again. Two commands a moment apart have lost the second on this bridge before (2026-11-12 15:14).
    Integer sceneK = sceneKelvin(kind)
    Integer k = occupied ? sceneK : lrGlowKelvin(sceneK)
    boolean colored = false
    if (ctEnabled != false && (lrLevel as Integer) > 0 && lrHueLights?.hasCommand("setColorTemperature") && !overridden(lrHueLights)) {
        try {
            noteCommand(lrHueLights, lrLevel as Integer, 5)
            lrHueLights.setColorTemperature(k, lrLevel as Integer, 5)
            armVerifyLit(5)
            colored = true
        } catch (e) {
            logDebug "${lrHueLights.displayName}: setColorTemperature with level failed (${e.message}); level only"
        }
    }
    if (!colored) setLevelSmooth(lrHueLights, lrLevel, 5)
    rememberLevels([lr: lrLevel])
    logDebug "LR zone level -> ${lrLevel}% (${occupied ? 'occupied' : 'unoccupied'})${colored ? ', ' + k + ' K' : ''}"
}

def modeHandler(evt) {
    logDebug "Mode changed to: ${evt.value}"

    // Update lightNeeded based on new mode AND indoor lux
    def wasNeeded = state.lightNeeded
    state.lightNeeded = isLightNeeded()
    
    logDebug "Mode changed: lightNeeded was ${wasNeeded}, now ${state.lightNeeded}"
    
    if (evt.value == "Night" && state.pendingDarkOn) {
        unschedule("confirmDarkRoom")
        state.pendingDarkOn = false
    }

    // Always re-evaluate when mode changes (this is now our primary trigger)
    clearOverrides("mode changed to ${evt.value}")
    if (wasNeeded != state.lightNeeded || state.presenceActive) {
        state.modeChangeFade = roomIsOn()
        evaluateLighting("mode changed to ${evt.value}")
        state.modeChangeFade = false
    }
}

def manualSwitchHandler(evt) {
    def dev = evt.device
    boolean isPhysical = (evt.type == "physical" || evt.isPhysical())
    if (state.turningOff) { logDebug "Ignoring ${dev.displayName} ${evt.name}=${evt.value} while turning the room off"; return }
    Integer nowLevel = effectiveLevel(dev)
    Map cmd = commandedFor(dev)
    logDebug "Change: ${dev.displayName} ${evt.name}=${evt.value} (${isPhysical ? 'physical' : 'digital'}), now ${nowLevel}%, commanded ${cmd?.level}% until ${cmd?.until}"

    if (!isPhysical) {
        // Hue app, dashboard or another app: counts as manual only when it is clearly not our own command or its echo.
        // A light already under manual control, or pressed in the last 30 s, gets no commands from us, so anything
        // that happens to it is a person (that is how a second press that puts it back gets seen).
        if (appChangesAreManual == false || state.tvTimeActive) return
        if (!overridden(dev) && !recentPress(dev)) {
            long until = (cmd?.until ?: 0L) as Long
            if (now() < until || now() - ((state.lastAutomationAction ?: 0L) as Long) < 90000L) {
                logDebug "${dev.displayName}: our own command (or its echo) - ignored"
                return
            }
            if (cmd?.level == null) { logDebug "${dev.displayName}: no commanded level on record - ignored"; return }
            Integer expected = cmd.level as Integer
            boolean onOffChange = (expected == 0) != (nowLevel == 0)
            if (!onOffChange && Math.abs(nowLevel - expected) < 10) {
                logDebug "${dev.displayName}: ${nowLevel}% vs commanded ${expected}% - drift, ignored"
                return
            }
        }
        log.info "${dev.displayName} changed outside the automation (app or dashboard): ${nowLevel == 0 ? 'off' : nowLevel + '%'} vs commanded ${cmd?.level == null ? '?' : (cmd.level == 0 ? 'off' : cmd.level + '%')}"
    } else {
        log.info "Physical switch change detected: ${dev.displayName} ${evt.name} = ${evt.value}"
    }
    handleManualChange(dev, nowLevel, cmd?.level == null ? null : (cmd.level as Integer))
}

// ==================== MANUAL OVERRIDES (per device) ====================
// A physical press used to freeze the whole automation until the house emptied: a tap on the kitchen cans at 06:48
// stopped the morning ramp and the room stayed at predawn levels (2026-10-13). Now a press takes only that device out
// of the automation; the rest of the room carries on. The device returns at the next scene transition (predawn end,
// wind-down, a mode change, TV time, everyone leaving, room off) or after manualOverrideMinutes, whichever comes first.
// Since v1.60 a kitchen-zone light switched OFF by hand also returns when the zone is re-entered (releaseOffHolds).
// Survey 2026-10-13: a press put back within 10 s is nothing; three presses in 30 s is a child, put it back; a brighter
// press during the morning ramp is a floor the ramp continues from; the switch LED shows an override where it can.

/** One manual change on one light: decide whether it is nothing, play, a ramp floor, or an override. */
void handleManualChange(dev, Integer nowLevel, Integer expectedLevel) {
    String id = dev.id.toString()
    long t = now()
    Map presses = (state.presses ?: [:]) as Map
    Map p = (presses[id] ?: [:]) as Map
    List times = ((p.times ?: []) as List).collect { it as Long }.findAll { it > t - 30000L }
    // the switch and level events of one tap arrive together (and a hold reports as it goes): count them once
    boolean samePress = times && (t - times[-1]) < 3000L
    if (!samePress) times << t
    presses[id] = [times: times, at: t]
    state.presses = presses

    if (times.size() >= 3 && !partyActive()) {
        dropOverride(dev)
        unschedule("restoreAfterPlay")
        log.info "${dev.displayName}: ${times.size()} presses in 30 s - somebody is playing with it; no override, back to the scene in 20 s"
        runIn(20, "restoreAfterPlay")
        return
    }
    // Back where the automation put it (a tap undone, or an app change reverted): no override, whenever it happens
    if (expectedLevel != null && nowLevel == expectedLevel) {
        dropOverride(dev)
        log.info "${dev.displayName}: put back to what the automation set${times.size() > 1 ? ' within ' + (((t - times[0]) / 1000) as Integer) + ' s' : ''} - treated as nothing happened"
        return
    }
    Integer from = expectedLevel != null ? expectedLevel : nowLevel
    if (state.morningRamp && rampFactor() < 100 && nowLevel > from) {
        Map floors = (state.rampFloor ?: [:]) as Map
        floors[id] = nowLevel
        state.rampFloor = floors
        dropOverride(dev)
        log.info "${dev.displayName} set to ${nowLevel}% during the morning ramp - the ramp continues from there"
        return
    }
    addOverride(dev)
    if (partyActive()) log.info "${dev.displayName} is left alone until the room turns off (party mode); the rest of the room carries on"
    else log.info "${dev.displayName} is left alone until the next scene change (${manualOverrideMinutes ?: 360} min at most); the rest of the room carries on"
}

/**
 * Party mode: manual settings hold until the room turns off for an empty house, on the party day within the party hours.
 * 2026-11-07: a party weekend where the scene changes, wind-down and the six-hour limit must not undo the mood lighting.
 */
boolean partyActive() {
    if (!partyMode) return false
    String d = partyDate?.trim()
    if (d && d ==~ /^(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$/ && new Date().format("MM-dd", location.timeZone) != d) return false
    Integer from = hhmmMinutes(partyFrom), to = hhmmMinutes(partyTo)
    if (from == null || to == null) return true
    def cal = java.util.Calendar.getInstance(location.timeZone)
    Integer nowMins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    return from <= to ? (nowMins >= from && nowMins < to) : (nowMins >= from || nowMins < to)
}

/** "HH:mm" to minutes after midnight, or null when blank or malformed. */
Integer hhmmMinutes(String t) {
    def m = (t?.trim() ?: "") =~ /^([01]?\d|2[0-3]):([0-5]\d)$/
    return m.matches() ? (m.group(1) as Integer) * 60 + (m.group(2) as Integer) : null
}

/** At the party's end time (on the party day, or every day), hand-set lights go back to the automation. */
def armPartyEnd() {
    unschedule("partyEnded")
    if (!partyMode) return
    Integer to = hhmmMinutes(partyTo)
    if (to == null) return
    String d = partyDate?.trim()
    if (d && d ==~ /^(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$/ && new Date().format("MM-dd", location.timeZone) != d) return
    def cal = java.util.Calendar.getInstance(location.timeZone)
    Integer nowMins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    if (nowMins >= to) return
    def t = java.util.Calendar.getInstance(location.timeZone)
    t.set(java.util.Calendar.HOUR_OF_DAY, (to / 60) as Integer)
    t.set(java.util.Calendar.MINUTE, to % 60)
    t.set(java.util.Calendar.SECOND, 0)
    runOnce(t.getTime(), "partyEnded")
    logDebug "Party ends today at ${partyTo.trim()}"
}

def partyEnded() {
    log.info "Party over - hand-set lights go back to the automation"
    clearOverrides("party ended")
    if (state.presenceActive) evaluateLighting("party ended")
}

def restoreAfterPlay() {
    if (!state.presenceActive) return
    evaluateLighting("after play")
}

/** A manual change on this light within the last 30 s (the revert and play rules look back that far). */
boolean recentPress(dev) {
    Map p = ((state.presses ?: [:]) as Map)[dev.id.toString()] as Map
    return p?.at != null && now() - (p.at as Long) < 30000L
}

/** The light's level as a person sees it: 0 when off, else its level (100 for a plain switch). */
Integer effectiveLevel(dev) {
    if (!dev || dev.currentValue("switch") != "on") return 0
    def lvl = dev.hasAttribute("level") ? dev.currentValue("level") : null
    return lvl == null ? 100 : Math.max(1, (lvl as BigDecimal).intValue())
}

/** Remember what we told a light to do, and until when its echo may still arrive (fades run up to a minute). */
void noteCommand(dev, Integer level, Number fadeSeconds) {
    if (!dev) return
    Map c = (state.commanded ?: [:]) as Map
    c[dev.id.toString()] = [level: level, until: now() + (((fadeSeconds ?: 0) as Long) * 1000L) + 20000L]
    state.commanded = c
}

Map commandedFor(dev) {
    if (!dev) return null
    return ((state.commanded ?: [:]) as Map)[dev.id.toString()] as Map
}

void addOverride(dev) {
    if (!dev) return
    Map o = (state.overrides ?: [:]) as Map
    boolean fresh = !o.containsKey(dev.id.toString())
    Integer mins = (manualOverrideMinutes ?: 360) as Integer
    o[dev.id.toString()] = mins > 0 ? now() + mins * 60000L : 4102444800000L
    state.overrides = o
    if (fresh) showOverrideLed(dev, true)
}

void dropOverride(dev) {
    if (!dev) return
    Map o = (state.overrides ?: [:]) as Map
    if (o.remove(dev.id.toString()) != null) {
        state.overrides = o
        showOverrideLed(dev, false)
    }
}

/** True while this device is under a manual override; an expired one is dropped on the way through. */
boolean overridden(dev) {
    if (!dev) return false
    Map o = (state.overrides ?: [:]) as Map
    def until = o[dev.id.toString()]
    if (until == null) return false
    if ((until as Long) <= now() && !partyActive()) {
        dropOverride(dev)
        log.info "${dev.displayName}: manual override expired - back under automation"
        return false
    }
    return true
}

void clearOverrides(String reason) {
    Map o = (state.overrides ?: [:]) as Map
    if (o && partyActive() && !(reason in ["room turning off", "everyone left"])) {
        log.info "Party mode: manual settings kept through ${reason} (${overrideText()})"
        return
    }
    if (o) {
        log.info "Manual overrides cleared (${reason}): ${overrideText()}"
        overrideDevices().each { showOverrideLed(it, false) }
    }
    state.overrides = [:]
}

List overrideDevices() {
    Map o = (state.overrides ?: [:]) as Map
    def all = [diningSwitch, hallwaySwitch, kitchenPendant, kitchenCans, lrHueLights, bookcaseGOLamp, bookcaseColorLamp].findAll { it }
    return o.keySet().collect { id -> all.find { it.id.toString() == id } }.findAll { it }
}

String overrideText() {
    Map o = (state.overrides ?: [:]) as Map
    if (!o) return "none"
    def all = [diningSwitch, hallwaySwitch, kitchenPendant, kitchenCans, lrHueLights, bookcaseGOLamp, bookcaseColorLamp].findAll { it }
    return o.keySet().collect { id -> all.find { it.id.toString() == id }?.displayName ?: "device ${id}" }.join(", ")
}

/**
 * Switches whose driver exposes the Zooz LED (setLED / setLEDMode, i.e. the "Zooz ZEN ... Advanced" drivers) show an
 * override: a ZEN7x in colour, a ZEN2x by keeping its LED lit. Built-in drivers have neither command and show nothing.
 */
void showOverrideLed(dev, boolean on) {
    if (!dev || !dev.hasCommand("setLED") || !dev.hasCommand("setLEDMode")) return
    try {
        // A ZEN2x (the hallway's ZEN27) has a one-colour LED: its driver takes the mode and only warns about the colour
        boolean colour = !("${dev.getDataValue('deviceModel') ?: ''}" ==~ /ZEN2\d.*/)
        if (on) {
            dev.setLEDMode("On")
            if (colour) dev.setLED(overrideLedColor ?: "Red")
        } else {
            if (colour) dev.setLED(normalLedColor ?: "Blue")
            dev.setLEDMode(normalLedMode ?: "Default")
        }
    } catch (e) {
        logDebug "${dev.displayName}: LED command failed (${e.message})"
    }
}

/** Morning ramp floors: a light someone brightened mid-ramp never drops below that until the ramp completes. */
Integer floored(dev, Integer level) {
    if (!dev || !state.morningRamp) return level
    def f = ((state.rampFloor ?: [:]) as Map)[dev.id.toString()]
    return f == null ? level : Math.max(level, f as Integer)
}

// ==================== MAIN LOGIC ====================

def evaluateLighting(String reason) {
    // Check if app is paused
    if (appPaused) {
        logDebug "App is paused - skipping automation"
        return
    }
    
    // Recalculate lightNeeded with current sensor values
    state.lightNeeded = isLightNeeded()
    
    logDebug "Evaluating lighting (${reason})"
    logDebug "  State: presence=${state.presenceActive}, lightNeeded=${state.lightNeeded}, overrides=${overrideText()}, tvTime=${state.tvTimeActive}, mode=${location.mode}"
    
    // No one present? Turn everything off
    if (!state.presenceActive) {
        logDebug "No presence - scheduling lights off"
        runIn(lightsOffDelay ?: 10, turnAllLightsOff)
        return
    }
    
    // TV Time?
    if (state.tvTimeActive) {
        unschedule(turnAllLightsOff)  // Cancel pending off - we want lights on (TV scene)
        logDebug "TV Time active - applying TV scene"
        applyTvScene()
        return
    }
    
    // Light not needed (bright outside)?
    if (!state.lightNeeded) {
        // If we're waiting for hysteresis on bright-off, don't turn off yet
        if (state.pendingBrightOff) {
            logDebug "Light not needed but waiting for bright hysteresis - keeping lights on"
            return
        }
        if ((state.currentScene ?: "off") == "off") {
            // No scene is up, so anything that is on was lit by hand: it stays until its owner or an empty house turns it off
            logDebug "Light not needed and no scene is up - hand-lit lights are left alone"
            return
        }
        logDebug "Light not needed - turning lights off"
        turnAllLightsOff()  // Turn off immediately, don't schedule
        return
    }
    
    // Daytime debounce pending (bright outside, dim inside): keep waiting unless the room is already on
    if (state.pendingDarkOn && !sceneIsLit()) {
        logDebug "Dark-room debounce pending - not turning on yet"
        return
    }

    // We need lights - cancel any pending off
    unschedule(turnAllLightsOff)
    
    logDebug "Mode ${location.mode} - applying the ${sceneForNow()} scene"
    applySceneForNow()
}

/**
 * Which scene the mode and the clock call for. Night mode: predawn until the predawn end, then the day scene's levels
 * until noon (Night lasts until the outdoor sensor reads 300 lux, which is mid-morning in winter), wind-down from its
 * start time, the night scene otherwise. Any other mode: day (nothing on this hub sets Evening; its branch went in v1.60).
 * One place, so an app restart, a scene change and the living-room zone level cannot disagree.
 */
String sceneForNow() {
    if (location.mode == "Night") {
        if (isPredawn()) return "predawn"
        if (isWindDown()) return "winddown"
        return isMorning() ? "day" : "night"
    }
    return "day"
}

void applySceneForNow() {
    switch (sceneForNow()) {
        case "predawn": applyPredawnScene(); break
        case "winddown": applyWindDownScene(); break
        case "night": applyNightScene(); break
        default: applyDayScene()
    }
}

/** The automation has a scene up, as opposed to a lamp somebody switched on by hand in a room that is off. */
boolean sceneIsLit() {
    return (state.currentScene ?: "off") != "off" && roomIsOn()
}

// ==================== ADAPTIVE BRIGHTNESS ====================

/** Which scene-level band the outdoor light calls for: 35 / 55 / 75 / 100 percent of the scene's base levels. scale widens the edges for hysteresis. */
Integer bandFactor(Number lux, BigDecimal scale) {
    BigDecimal l55 = ((adaptiveLux55 ?: 400) as BigDecimal) * scale
    BigDecimal l75 = ((adaptiveLux75 ?: 150) as BigDecimal) * scale
    BigDecimal l100 = ((adaptiveLux100 ?: 50) as BigDecimal) * scale
    BigDecimal l = lux as BigDecimal
    if (l < l100) return 100
    if (l < l75) return 75
    if (l < l55) return 55
    return 35
}

/** The band for the current outdoor reading, no hysteresis or rate limit (used when the room turns on and for status). */
Integer rawAmbientFactor() {
    if (adaptiveEnabled == false) return 100
    def lux = outdoorLuxSensor?.currentIlluminance
    if (lux == null) return 100
    return bandFactor(lux, 1.0)
}

/**
 * Ambient factor with hysteresis and a rate limit, committed to state.
 * Darker outside: step up as soon as the reading crosses an edge. Brighter outside: step down only once the
 * reading is 40% past the edge, so dusk never flickers. At most one step per ambientStepMinutes.
 */
Integer ambientFactor(boolean commit = true) {
    if (adaptiveEnabled == false) return 100
    def lux = outdoorLuxSensor?.currentIlluminance
    if (lux == null) return 100
    Integer last = (state.ambientFactor ?: rawAmbientFactor()) as Integer
    Integer up = bandFactor(lux, 1.0)
    Integer down = bandFactor(lux, 1.4)
    Integer target = last
    if (up > last) target = up
    else if (down < last) target = Math.max(down, nextBandDown(last))   // brightening: one band per step, never a plunge
    if (target == last || !commit) return commit ? last : target
    long since = now() - ((state.ambientChangedAt ?: 0) as Long)
    long minMs = ((ambientStepMinutes ?: 10) as Long) * 60000L
    if (since < minMs) {
        runIn((((minMs - since) / 1000) as Integer) + 1, "ambientRecheck")
        return last
    }
    state.ambientFactor = target
    state.ambientChangedAt = now()
    Integer floor = (state.factorFloor ?: 0) as Integer
    log.info "Ambient factor ${last}% -> ${target}% (outdoor ${lux} lux)" + (floor > target ? "; the room itself measured dark, so the levels stay at ${floor}% until it turns off and only the color follows" : "")
    return target
}

/** The band just below the given factor (100 -> 75 -> 55 -> 35). */
Integer nextBandDown(Integer factor) {
    if (factor > 75) return 75
    if (factor > 55) return 55
    return 35
}

/**
 * Dawn curve (v1.63): how far the morning has come from the predawn levels (0) to the full scene (1). The clock carries
 * it from the predawn end over morningRampMinutes; outdoor light can run ahead of the clock (complete at dawnFullLux,
 * where the ambient bands take over); it never goes back, so a noisy dawn reading cannot dip the room. 1 when no curve
 * is running. Until v1.62 the morning was a step from the predawn levels to 30% of the day scene (the dining came on at
 * 50% and the color jumped from 2200 K to 2700 K at that minute), then a clock-only ramp of the factor.
 */
BigDecimal dawnProgress() {
    Map r = state.morningRamp as Map
    if (!r) return 1.0
    Integer mins = (r.minutes ?: 30) as Integer
    BigDecimal clock = mins <= 0 ? 1.0 : (now() - ((r.start ?: 0) as Long)) / (mins * 60000.0)
    BigDecimal light = 0.0
    BigDecimal fullLux = (dawnFullLux != null ? dawnFullLux : 50) as BigDecimal
    def lux = outdoorLuxSensor?.currentIlluminance
    if (fullLux > 0 && lux != null) light = (lux as BigDecimal) / fullLux
    BigDecimal best = (r.best ?: 0.0) as BigDecimal
    BigDecimal prog = [clock, light, best].max()
    // Speed limit (v1.65): however light it already is outside, the curve takes at least dawnMinMinutes from its start.
    // 2026-11-21, a Saturday: predawn ended at 07:30 with 42 lux outside and the room went to 84% in three seconds
    BigDecimal minMins = (dawnMinMinutes != null ? dawnMinMinutes : 10) as BigDecimal
    if (minMins > 0) {
        BigDecimal cap = (now() - ((r.start ?: 0) as Long)) / (minMins * 60000.0)
        if (prog > cap) prog = [cap, clock].max()
    }
    prog = prog < 0.0 ? 0.0 : (prog > 1.0 ? 1.0 : prog)
    if (prog > best + 0.005) { r.best = prog; state.morningRamp = r }
    return prog
}

/** Seconds to the next step of the dawn curve: every minute while daylight is pulling it ahead of the clock, else every three. */
Integer dawnStepSeconds() {
    Map r = state.morningRamp as Map
    if (!r) return 180
    Integer mins = (r.minutes ?: 30) as Integer
    BigDecimal clock = mins <= 0 ? 1.0 : (now() - ((r.start ?: 0) as Long)) / (mins * 60000.0)
    BigDecimal fullLux = (dawnFullLux != null ? dawnFullLux : 50) as BigDecimal
    def lux = outdoorLuxSensor?.currentIlluminance
    BigDecimal light = (fullLux > 0 && lux != null) ? (lux as BigDecimal) / fullLux : 0.0
    return light > clock + 0.02 ? 60 : 180
}

boolean dawnRunning() {
    return state.morningRamp != null && dawnProgress() < 1.0
}

/** A level on the dawn curve: from the predawn level to the scene's own. The scene's level when no curve is running. */
Integer dawnBlend(Number predawnLevel, Integer full) {
    if (!state.morningRamp) return full
    BigDecimal prog = dawnProgress()
    if (prog >= 1.0) return full
    BigDecimal pre = (predawnLevel ?: 0) as BigDecimal
    return Math.round((pre + (full - pre) * prog) as double) as Integer
}

/** The dining Edisons are off in predawn and dim poorly: they join a quarter of the way along, at 30% or more. */
Integer dawnDining(Integer full) {
    if (!state.morningRamp) return full
    BigDecimal prog = dawnProgress()
    if (prog >= 1.0) return full
    if (prog < 0.25) return 0
    return Math.min(full, Math.max(30, Math.round((full * prog) as double) as Integer))
}

/** The cans on the dawn curve: a dimmer blends from its predawn level; an on/off switch joins halfway. */
Integer dawnCans(Integer full) {
    if (!state.morningRamp) return full
    Integer pre = cansDimmable() ? ((predawnCansLevel ?: 0) as Integer) : 0
    if (cansDimmable()) return dawnBlend(pre, full)
    return dawnProgress() >= 0.5 ? full : 0
}

/** The dawn curve as the old ramp percentage (30 at the predawn end, 100 when complete or when none is running). */
Integer rampFactor() {
    if (!state.morningRamp) return 100
    return Math.min(100, (30 + 70 * dawnProgress()) as Integer)
}

/**
 * Ambient factor, raised to the dark-room floor while one is set (the room already measured dark). The dawn curve no
 * longer caps it: the scenes blend each light from its predawn level instead (dawnBlend).
 */
Integer effectiveFactor() {
    Integer ambient = ambientFactor()
    Integer floor = (state.factorFloor ?: 0) as Integer
    return Math.max(ambient, floor)
}

/** Dining Edisons dim poorly, so they step 50 / 75 / 100 with the factor instead of scaling continuously. */
Integer diningLevelFor(Integer factor) {
    if (factor >= 100) return 100
    if (factor >= 75) return 75
    return 50
}

/** While the factor is rising (dusk, morning ramp) a main light never steps down from its last commanded level. */
Integer holdUp(Integer target, String key, boolean hold) {
    if (!hold) return target
    Integer last = ((state.lastLevels ?: [:])[key] ?: 0) as Integer
    return Math.max(target, last)
}

def rememberLevels(Map levels) {
    Map current = (state.lastLevels ?: [:]) as Map
    levels.each { k, v -> current[k] = v }
    state.lastLevels = current
}

/** Scale a scene level by the effective factor, never below 10% (or the level itself when lower) and never above 100. */
Integer scaled(Number base) {
    Integer b = (base ?: 0) as Integer
    if (b <= 0) return 0
    Integer v = Math.round(((b * effectiveFactor()) / 100.0d) as double) as Integer
    return Math.min(100, Math.max(Math.min(10, b), v))
}

/** The cans join once the effective factor reaches cansFactor; 0 means always (a dimmer scales with the room instead). */
boolean cansWanted(Integer factor) {
    if (adaptiveEnabled == false) return true
    if (factor == null) return true
    return factor >= ((cansFactor ?: 0) as Integer)
}

boolean cansDimmable() {
    return kitchenCans?.hasCommand("setLevel")
}

/** A scene's cans level: the scaled base when the cans are wanted, else 0. An on/off switch reads any level above 0 as "on". */
Integer cansLevelFor(Integer factor, Number base) {
    if (!kitchenCans) return 0
    Integer b = (base ?: 0) as Integer
    if (b <= 0 || !cansWanted(factor)) return 0
    return cansDimmable() ? scaled(b) : 100
}

/** Put the cans at a level: a dimmer fades like the rest of the room; an on/off switch joins at the end of the fade. */
def applyCansLevel(Integer level, Integer fade) {
    if (!kitchenCans) return
    Integer lvl = Math.max(0, Math.min(100, (level ?: 0) as Integer))
    if (!cansDimmable()) { applyCans(lvl > 0, fade); return }
    if (lvl <= 0) { setCans(false); return }
    unschedule("cansOnDelayed")
    setLevelSmooth(kitchenCans, lvl, fade)
}

def setCans(boolean on) {
    if (!kitchenCans) return
    if (overridden(kitchenCans)) { logDebug "${kitchenCans.displayName}: manual override - left alone"; return }
    noteCommand(kitchenCans, on ? 100 : 0, 0)
    if (on && kitchenCans.currentSwitch != "on") kitchenCans.on()
    else if (!on) {
        unschedule("cansOnDelayed")
        if (kitchenCans.currentSwitch != "off") kitchenCans.off()
    }
}

/** Cans cannot fade, so while the rest of the room is fading in they join at the end of the fade instead of popping on first. */
def applyCans(boolean on, Integer fade) {
    if (!kitchenCans) return
    if (!on) { setCans(false); return }
    if (kitchenCans.currentSwitch == "on") return
    if ((fade ?: 0) <= 5) { setCans(true); return }
    runIn(fade, "cansOnDelayed")
}

def cansOnDelayed() {
    if (!(state.currentScene in ["day", "night"]) || !roomIsOn()) return
    if (state.tvTimeActive) return
    if (cansWanted((state.lastFactor ?: 100) as Integer)) setCans(true)
}

boolean roomIsOn() {
    return [hallwaySwitch, kitchenPendant, lrHueLights, diningSwitch].any { it?.currentSwitch == "on" }
}

/** Fade for a scene application: long fade-in when the room was off, short when changing an already-lit room. */
Integer sceneFade(Number override) {
    if (override != null) return override as Integer
    if (!sceneIsLit()) {
        // Fresh turn-on (no scene up; a hand-lit lamp does not make the room "on"): start from the current outdoor
        // reading, not a factor left over from last night
        state.ambientFactor = rawAmbientFactor()
        state.ambientChangedAt = now()
        return (turnOnFadeSeconds ?: 60) as Integer
    }
    if (state.modeChangeFade) {
        // A mode change re-applies a scene with different bases: take the slow fade, not the 3-second one
        state.modeChangeFade = false
        return (ambientFadeSeconds ?: 45) as Integer
    }
    return (sceneFadeSeconds ?: 3) as Integer
}

/** setLevel with a transition where the driver takes one (all the dimmers and Hue devices here do). */
def setLevelSmooth(dev, Number level, Number seconds) {
    if (!dev) return
    if (overridden(dev)) { logDebug "${dev.displayName}: manual override - left alone"; return }
    Integer lvl = Math.max(0, Math.min(100, (level ?: 0) as Integer))
    Integer sec = Math.max(0, (seconds ?: 0) as Integer)
    noteCommand(dev, lvl, sec)
    try {
        dev.setLevel(lvl, sec)
    } catch (e) {
        logDebug "${dev.displayName}: setLevel with duration failed (${e.message}); plain setLevel"
        dev.setLevel(lvl)
    }
    if (lvl > 0) armVerifyLit(sec)
}

/** Off, on the record: a bare off() leaves the last scene's level as "commanded" and verifyLit lights it again (v1.71). */
void switchOff(dev) {
    if (!dev) return
    noteCommand(dev, 0, 0)
    dev.off()
}

/** Look at the lights once this command's fade is over, unless a look is already on its way. */
void armVerifyLit(Integer fadeSeconds) {
    if (((state.verifyLitAt ?: 0L) as Long) > now()) return
    Integer wait = fadeSeconds + 22
    state.verifyLitAt = now() + wait * 1000L
    state.litRetries = 0
    runIn(wait, "verifyLit")
}

/**
 * A turn-on can be lost the same way a turn-off can (verifyAllOff): on 2026-12-03 at 16:02 the dining, hallway and cans
 * dimmers all missed the night scene's 60-second fade-in and the room sat half lit until the next motion 57 minutes
 * later. After a scene's fade, any light the automation last set above 0 that still reports off gets its level again,
 * up to three times. A light somebody holds by hand is theirs; one still inside its own fade is looked at later.
 */
def verifyLit() {
    state.verifyLitAt = 0L
    if (appPaused || state.turningOff || !state.currentScene || state.currentScene == "off") return
    long t = now()
    long later = 0L
    List dark = []
    [diningSwitch, hallwaySwitch, kitchenCans, kitchenPendant, bookcaseGOLamp, bookcaseColorLamp, lrHueLights].findAll { it }.each { dev ->
        Map c = commandedFor(dev)
        if (c?.level == null || (c.level as Integer) <= 0) return
        if (dev.currentSwitch == "on" || overridden(dev)) return
        long until = (c.until ?: 0L) as Long
        if (t < until) { later = Math.max(later, until); return }
        dark << dev
    }
    if (!dark) {
        if (later > t) {
            Integer wait = (((later - t) / 1000L) as Integer) + 2
            state.verifyLitAt = t + wait * 1000L
            runIn(wait, "verifyLit")
        }
        return
    }
    Integer n = ((state.litRetries ?: 0) as Integer) + 1
    state.litRetries = n
    String names = dark*.displayName.join(", ")
    if (n > 3) {
        log.warn "Still off after three more commands: ${names} - the switch is not taking commands (radio or driver); check it"
        return
    }
    log.warn "Did not come on with the scene: ${names} - sending again (${n} of 3)"
    state.lastAutomationAction = now()
    dark.each { dev ->
        Integer lvl = commandedFor(dev).level as Integer
        noteCommand(dev, lvl, 3)
        try {
            if (dev.hasCommand("setLevel")) dev.setLevel(lvl, 3) else dev.on()
        } catch (e) {
            log.warn "${dev.displayName}: re-send failed (${e.message})"
        }
    }
    Integer wait = n == 1 ? 25 : 60
    state.verifyLitAt = now() + wait * 1000L
    runIn(wait, "verifyLit")
}

/**
 * The scene's color temperature (v1.60 and earlier: the ceiling only, fixed 2700/2700/2400/2200). The day scene runs
 * from dayKelvin while it is bright outside to nightKelvin once it is dark, by the committed ambient band (outdoor light
 * alone - not the morning ramp, which would make a morning start cold and turn warm).
 */
Integer sceneKelvin(String scene) {
    Integer night = (nightKelvin ?: 2700) as Integer
    switch (scene) {
        case "predawn": return (predawnKelvin ?: 2200) as Integer
        case "winddown": return (windDownKelvin ?: 2400) as Integer
        case "night": return night
    }
    Integer day = (dayKelvin ?: 4000) as Integer
    if (adaptiveEnabled == false) return day
    Integer f = ((state.ambientFactor ?: ambientFactor(false)) ?: 100) as Integer
    f = Math.max(35, Math.min(100, f))
    BigDecimal k = day + (night - day) * (f - 35) / 65.0
    if (state.morningRamp) {
        // the color rides the dawn curve too, from the predawn value
        BigDecimal pre = (predawnKelvin ?: 2200) as BigDecimal
        k = pre + (k - pre) * dawnProgress()
    }
    return ((Math.round(k / 100.0) as Integer) * 100) as Integer
}

/**
 * Send the scene's color temperature to each Hue light that the scene has on. A Hue color-temperature command also
 * switches the light on, so a light at 0, or one somebody holds by hand, gets nothing.
 */
void applySceneColor(String scene, Map levels) {
    if (ctEnabled == false) return
    Integer k = sceneKelvin(scene)
    [[lrHueLights, levels.lr], [bookcaseGOLamp, levels.bookcase], [bookcaseColorLamp, levels.bookcase], [kitchenPendant, levels.pendant]].each { pair ->
        def dev = pair[0]
        if (!dev || !dev.hasCommand("setColorTemperature")) return
        if (((pair[1] ?: 0) as Integer) <= 0 || overridden(dev)) return
        Integer kk = ("${dev.id}" == "${lrHueLights?.id}" && state.lrDimmed) ? lrGlowKelvin(k) : k
        try { dev.setColorTemperature(kk) } catch (e) { logDebug "${dev.displayName}: setColorTemperature failed (${e.message})" }
    }
    state.sceneKelvin = k
}

/** The ceiling's color while it is dimmed for an empty living room: the warm glow, or the scene's color if that is warmer. */
Integer lrGlowKelvin(Integer sceneK) {
    Integer glow = (lrDimKelvin == null ? 2200 : lrDimKelvin) as Integer
    return glow <= 0 ? sceneK : Math.min(sceneK, glow)
}

/** Re-apply the current day/night scene when the ambient band changes while the room is on. */
def ambientStep(String reason) {
    if (adaptiveEnabled == false || appPaused) return
    if (!(state.presenceActive && state.lightNeeded && !state.tvTimeActive)) return
    if (!(state.currentScene in ["day", "night"]) || !roomIsOn()) return
    Integer before = (state.ambientFactor ?: 100) as Integer
    Integer after = ambientFactor()
    if (after == before) return
    reapplyCurrentScene("ambient ${reason}", (ambientFadeSeconds ?: 45) as Integer)
}

def ambientRecheck() {
    duskLampCheck("sunset")
    brightRoomSafetyNet()
    ambientStep("recheck")
}

/**
 * The lux handlers act on a transition of lightNeeded. If the transition was missed (an app update recomputed it, a
 * sensor sat pegged), the room would stay lit in daylight for as long as someone is around; catch that here with the
 * same 10-minute debounce the handlers use.
 */
def brightRoomSafetyNet() {
    // Only a scene the automation put up: a lamp somebody lit by hand in a bright room is theirs (it used to be switched
    // off 10-20 minutes later)
    if (appPaused || !sceneIsLit() || !state.presenceActive || state.tvTimeActive || state.pendingBrightOff) return
    // Only hand-set lights on in party mode: nothing for the automation to turn off
    if (partyActive() && ![hallwaySwitch, kitchenPendant, lrHueLights, diningSwitch].any { it?.currentSwitch == "on" && !overridden(it) }) return
    state.lightNeeded = isLightNeeded()
    if (state.lightNeeded) return
    state.pendingBrightOff = true
    log.info "Lights are on but the room reads bright (${indoorReadings()}, mode ${location.mode}) - will turn off in 10 minutes if still bright"
    runIn(600, turnOffDueToBright)
}

def reapplyCurrentScene(String reason, Integer fade) {
    logDebug "Re-applying ${state.currentScene} scene (${reason}, fade ${fade}s)"
    if (state.currentScene == "day") applyDayScene(fade)
    else if (state.currentScene == "night") applyNightScene(fade)
}

boolean daytimeDebounceApplies() {
    if (adaptiveEnabled == false) return false
    if (location.mode == "Night") return false
    if (((daytimeOnDebounceMinutes ?: 10) as Integer) <= 0) return false
    def lux = outdoorLuxSensor?.currentIlluminance
    return lux != null && lux >= (adaptiveLux55 ?: 400)
}

/**
 * Long debounce under a bright sky (a cloud passing, a sensor glitch: the kitchen sensor reports every 5 minutes, so one
 * bad reading lives that long), short only when outdoor light is fading in the last 90 minutes before sunset.
 */
Integer darkRoomDebounceMinutes() {
    Integer dayMins = (daytimeOnDebounceMinutes ?: 10) as Integer
    Integer duskMins = (duskDebounceMinutes ?: 3) as Integer
    def lux = outdoorLuxSensor?.currentIlluminance
    boolean dusk = false
    try { dusk = now() > location.sunset.time - 90L * 60000L } catch (e) { dusk = false }
    if (dusk && lux != null && lux < (duskLuxThreshold ?: 1000)) return Math.max(0, Math.min(dayMins, duskMins))
    return dayMins
}

def confirmDarkRoom() {
    state.pendingDarkOn = false
    state.lightNeeded = isLightNeeded()
    if (state.lightNeeded && state.presenceActive && !state.tvTimeActive) {
        // The room has proven it is dark: the "still bright outside" 35% band would barely register, so hold a floor until the room turns off
        state.factorFloor = (darkRoomMinFactor ?: 55) as Integer
        log.info "Dark room held for ${state.pendingDarkMins ?: daytimeOnDebounceMinutes ?: 10} minutes - turning on lights (factor floor ${state.factorFloor}%)"
        evaluateLighting("dark room confirmed")
    } else {
        log.info "Dark-room condition cleared before the debounce ended - not turning on"
    }
}

String adaptiveStatus() {
    def lux = outdoorLuxSensor?.currentIlluminance
    Integer endMins = predawnEndMinutes()
    String predawnAt = String.format('%02d:%02d', (endMins / 60) as Integer, endMins % 60)
    String ramp = state.morningRamp ? "morning ramp at ${rampFactor()}%" : "no morning ramp running"
    String floor = state.factorFloor ? ", dark-room floor ${state.factorFloor}%" : ""
    String fault = outdoorSensorImplausible() ? " <b>(implausible with the sun up: sensor covered or faulty, overruled)</b>" : ""
    return "Outdoor ${lux != null ? lux + ' lux' : 'sensor missing'}${fault}: band ${rawAmbientFactor()}%, applied factor ${state.ambientFactor ?: '-'}%${floor}; " +
           "${ramp}; predawn ends ${predawnAt} today; scene now: ${state.currentScene ?: 'off'}; " +
           "cans ${cansDimmable() ? 'dim with the room' : 'on/off'}${((cansFactor ?: 0) as Integer) > 0 ? ' from a ' + cansFactor + '% factor' : ''}; " +
           "manual overrides: ${overrideText()}" +
           (partyActive() ? "; <b>PARTY MODE</b> (manual settings hold until the room turns off" + (hhmmMinutes(partyTo) != null ? " or ${partyTo.trim()}" : "") + ")" :
            partyMode ? "; party mode set for ${partyDate?.trim() ?: 'every day'}${hhmmMinutes(partyFrom) != null && hhmmMinutes(partyTo) != null ? ' ' + partyFrom.trim() + '-' + partyTo.trim() : ''} (not now)" : "")
}

// ==================== SCENE ACTIONS ====================

def applyDayScene(Number fadeOverride = null) {
    state.lastAutomationAction = now()
    Integer fade = sceneFade(fadeOverride)
    if (!state.factorFloor && roomMeasuredDark()) {
        // The room measured dark while it is still "daylight" outside: the 35% band would barely register
        state.factorFloor = (darkRoomMinFactor ?: 55) as Integer
        log.info "Room measured dark (${indoorReadings()}) - factor floor ${state.factorFloor}% until the room turns off"
    }
    Integer factor = effectiveFactor()
    
    // Check if living room is occupied (default to true if sensor not configured)
    def lrOccupied = livingRoomOccupied()
    def lrFull = dayHueLevel ?: 100
    // While the dawn curve runs, every light sits between its predawn level and its scene level (dawnBlend)
    Integer preLr = (predawnHueLevel ?: 30) as Integer
    Integer lrLevel = floored(lrHueLights, dawnBlend(lrOccupied ? preLr : ((preLr * 50 / 100) as Integer), scaled(lrOccupied ? lrFull : ((lrFull * 50 / 100) as Integer))))
    Integer hallwayLevel = floored(hallwaySwitch, dawnBlend(predawnHallwayLevel ?: 20, scaled(dayHallwayLevel ?: 99)))
    Integer pendantLevel = floored(kitchenPendant, dawnBlend(predawnKitchenPendantLevel ?: 10, scaled(dayKitchenPendantLevel ?: 100)))
    Integer bookcaseLevel = dawnBlend(predawnBookcaseLevel ?: 10, scaled(dayBookcaseLevel ?: 50))

    // Dining Edisons step 50 / 75 / 100 with the factor; a light brightened mid-ramp keeps its floor
    Integer diningLevel = floored(diningSwitch, dawnDining(diningLevelFor(factor)))
    Integer cansLevel = floored(kitchenCans, dawnCans(cansLevelFor(factor, dayCansLevel ?: 100)))
    state.kzFull = [hallway: hallwayLevel, pendant: pendantLevel, dining: diningLevel, cans: cansLevel]

    // Kitchen zone still quiet: keep it dimmed through this re-apply
    boolean kzDim = state.kzDimmed && !kzActive()
    if (kzDim) { hallwayLevel = kzDimOf(hallwayLevel); pendantLevel = kzDimOf(pendantLevel); diningLevel = (kzDiningDim ?: 30) as Integer; cansLevel = kzCansDim(cansLevel) } else { state.kzDimmed = false }

    logDebug "Day scene: factor=${factor}%, fade=${fade}s, LR occupied=${lrOccupied}, lrLevel=${lrLevel}, diningLevel=${diningLevel}, cans=${cansLevel}, kzDim=${kzDim}"

    // Kitchen/Hallway zone
    setLevelSmooth(diningSwitch, diningLevel, fade)
    setLevelSmooth(hallwaySwitch, hallwayLevel, fade)
    applyCansLevel(cansLevel, fade)
    setLevelSmooth(kitchenPendant, pendantLevel, fade)
    
    // Living Room zone - only ceiling dims when unoccupied, bookcase stays constant
    setLevelSmooth(bookcaseGOLamp, bookcaseLevel, fade)
    setLevelSmooth(bookcaseColorLamp, bookcaseLevel, fade)
    setLevelSmooth(lrHueLights, lrLevel, fade)
    state.lrDimmed = !lrOccupied
    applySceneColor("day", [lr: lrLevel, bookcase: bookcaseLevel, pendant: pendantLevel])
    
    activatorSwitch?.on()
    state.currentScene = "day"
    state.lastFactor = factor
    rememberLevels([lr: lrLevel, hallway: state.kzFull.hallway, dining: state.kzFull.dining, cans: state.kzFull.cans])

    log.info "Day scene applied (${state.morningRamp ? 'dawn ' + ((dawnProgress() * 100) as Integer) + '%, ' : ''}factor ${factor}%, fade ${fade}s${kzDim ? ', kitchen zone dimmed' : ''}, LR ${lrOccupied ? 'occupied' : 'unoccupied'} ${lrLevel}%, hallway ${hallwayLevel}%, dining ${diningLevel}%, cans ${cansText(cansLevel)})"
}

def applyNightScene(Number fadeOverride = null) {
    state.lastAutomationAction = now()
    Integer fade = sceneFade(fadeOverride)
    Integer factor = effectiveFactor()
    
    // Check if living room is occupied (default to true if sensor not configured)
    def lrOccupied = livingRoomOccupied()
    def lrFull = nightHueLevel ?: 80

    // Hold-up: while the factor is rising (dusk, morning ramp) and the room was already lit by the day/night scene,
    // the main lights never step down (the night bases are lower than the day bases, so the mode change used to dip them).
    // A falling factor (brightening morning) is allowed through: that is the one-band-at-a-time step-down.
    boolean rising = factor >= ((state.lastFactor ?: factor) as Integer)
    boolean hold = rising && factor < 100 && roomIsOn() && (state.currentScene in ["day", "night"])
    Integer lrLevel = holdUp(scaled(lrOccupied ? lrFull : ((lrFull * 50 / 100) as Integer)), "lr", hold && lrOccupied)
    Integer hallwayLevel = holdUp(scaled(nightHallwayLevel ?: 80), "hallway", hold)
    Integer pendantLevel = scaled(nightKitchenPendantLevel ?: 30)
    Integer diningLevel = holdUp(diningLevelFor(factor), "dining", hold)
    Integer cansLevel = holdUp(cansLevelFor(factor, nightCansLevel ?: 60), "cans", hold)
    state.kzFull = [hallway: hallwayLevel, pendant: pendantLevel, dining: diningLevel, cans: cansLevel]

    // Kitchen zone still quiet: keep it dimmed through this re-apply
    boolean kzDim = state.kzDimmed && !kzActive()
    if (kzDim) { hallwayLevel = kzDimOf(hallwayLevel); pendantLevel = kzDimOf(pendantLevel); diningLevel = (kzDiningDim ?: 30) as Integer; cansLevel = kzCansDim(cansLevel) } else { state.kzDimmed = false }

    logDebug "Night scene: factor=${factor}%, fade=${fade}s, hold=${hold}, LR occupied=${lrOccupied}, lrLevel=${lrLevel}, hallway=${hallwayLevel}, diningLevel=${diningLevel}, cans=${cansLevel}, kzDim=${kzDim}"

    // Kitchen/Hallway zone
    setLevelSmooth(diningSwitch, diningLevel, fade)
    setLevelSmooth(hallwaySwitch, hallwayLevel, fade)
    applyCansLevel(cansLevel, fade)
    setLevelSmooth(kitchenPendant, pendantLevel, fade)
    
    // Living Room zone - only ceiling dims when unoccupied, bookcase stays constant
    setLevelSmooth(bookcaseGOLamp, scaled(nightBookcaseLevel ?: 15), fade)
    setLevelSmooth(bookcaseColorLamp, scaled(nightBookcaseLevel ?: 15), fade)
    setLevelSmooth(lrHueLights, lrLevel, fade)
    state.lrDimmed = !lrOccupied
    applySceneColor("night", [lr: lrLevel, bookcase: scaled(nightBookcaseLevel ?: 15), pendant: pendantLevel])
    
    activatorSwitch?.on()
    state.currentScene = "night"
    state.lastFactor = factor
    rememberLevels([lr: lrLevel, hallway: state.kzFull.hallway, dining: state.kzFull.dining, cans: state.kzFull.cans])

    log.info "Night scene applied (factor ${factor}%, fade ${fade}s${hold ? ', hold' : ''}${kzDim ? ', kitchen zone dimmed' : ''}, LR ${lrOccupied ? 'occupied' : 'unoccupied'} ${lrLevel}%, hallway ${hallwayLevel}%, dining ${diningLevel}%, cans ${cansText(cansLevel)})"
}

def applyPredawnScene() {
    state.lastAutomationAction = now()

    def lrOccupied = livingRoomOccupied()
    def lrFull = predawnHueLevel ?: 30
    def lrLevel = lrOccupied ? lrFull : ((lrFull * 50 / 100) as Integer)
    if (lrOccupied) {
        state.lastLrBrightenTime = now()
    }

    // Gentle wake: low warm light only - the dining Edisons stay off, the cans follow their predawn level (0 = off)
    Integer fade = sceneFade(null)
    if (!overridden(diningSwitch)) switchOff(diningSwitch)
    setLevelSmooth(hallwaySwitch, predawnHallwayLevel ?: 20, fade)
    applyCansLevel(cansDimmable() ? ((predawnCansLevel ?: 0) as Integer) : 0, fade)
    setLevelSmooth(kitchenPendant, predawnKitchenPendantLevel ?: 10, fade)
    setLevelSmooth(bookcaseGOLamp, predawnBookcaseLevel ?: 10, fade)
    setLevelSmooth(bookcaseColorLamp, predawnBookcaseLevel ?: 10, fade)
    setLevelSmooth(lrHueLights, lrLevel, fade)
    state.currentScene = "predawn"
    state.kzDimmed = false

    applySceneColor("predawn", [lr: lrLevel, bookcase: predawnBookcaseLevel ?: 10, pendant: predawnKitchenPendantLevel ?: 10])

    activatorSwitch?.on()

    log.info "Predawn scene applied (LR ${lrOccupied ? 'occupied' : 'unoccupied'})"
}

def applyWindDownScene() {
    state.lastAutomationAction = now()

    def lrOccupied = livingRoomOccupied()
    def lrFull = windDownHueLevel ?: 50
    def lrLevel = lrOccupied ? lrFull : ((lrFull * 50 / 100) as Integer)
    if (lrOccupied) {
        state.lastLrBrightenTime = now()
    }

    // Ease toward bedtime: dimmer and warmer everywhere, over 30 s; the cans dim too (or go off, the default)
    Integer fade = roomIsOn() ? 30 : sceneFade(null)
    setLevelSmooth(diningSwitch, windDownDiningLevel ?: 30, fade)
    setLevelSmooth(hallwaySwitch, windDownHallwayLevel ?: 40, fade)
    applyCansLevel(cansDimmable() ? ((windDownCansLevel ?: 0) as Integer) : 0, fade)
    setLevelSmooth(kitchenPendant, windDownKitchenPendantLevel ?: 15, fade)
    setLevelSmooth(bookcaseGOLamp, windDownBookcaseLevel ?: 10, fade)
    setLevelSmooth(bookcaseColorLamp, windDownBookcaseLevel ?: 10, fade)
    setLevelSmooth(lrHueLights, lrLevel, fade)
    state.currentScene = "winddown"
    state.kzDimmed = false

    applySceneColor("winddown", [lr: lrLevel, bookcase: windDownBookcaseLevel ?: 10, pendant: windDownKitchenPendantLevel ?: 15])

    activatorSwitch?.on()

    log.info "Wind-down scene applied (LR ${lrOccupied ? 'occupied' : 'unoccupied'})"
}

def applyTvScene() {
    state.lastAutomationAction = now()
    
    // Accent lights - very warm (2200K) and dim
    Integer tvLevel = (tvBookcaseLevel ?: 15) as Integer
    bookcaseGOLamp?.setColorTemperature(2200)
    if (bookcaseGOLamp) { noteCommand(bookcaseGOLamp, tvLevel, 0); bookcaseGOLamp.setLevel(tvLevel) }
    bookcaseColorLamp?.setColorTemperature(2200)
    if (bookcaseColorLamp) { noteCommand(bookcaseColorLamp, tvLevel, 0); bookcaseColorLamp.setLevel(tvLevel) }
    
    // Kitchen pendant as subtle ambient light
    if (kitchenPendant) { noteCommand(kitchenPendant, 5, 0); kitchenPendant.setLevel(5) }
    
    // Turn off other lights
    if (tvOtherLightsOff != false) {
        unschedule("cansOnDelayed")
        [diningSwitch, hallwaySwitch, kitchenCans, lrHueLights].each { switchOff(it) }
    }
    
    activatorSwitch?.off()
    state.currentScene = "tv"
    state.kzDimmed = false
    
    logDebug "TV Time scene applied"
    log.info "TV Time scene applied"
}

def turnAllLightsOff() {
    // Party mode with people still here: this is a brightness turn-off, and lights somebody set by hand are theirs
    // (2026-11-08 14:56: the room read bright, turned everything off and then fought the switches people pressed).
    // With the house empty, everything goes off as usual.
    boolean keepHandSet = partyActive() && state.presenceActive
    def all = [diningSwitch, hallwaySwitch, kitchenCans, kitchenPendant, bookcaseGOLamp, bookcaseColorLamp, lrHueLights, activatorSwitch].findAll { it }
    def targets = keepHandSet ? all.findAll { !overridden(it) } : all
    // Skip when everything is already off - avoids repeated radio commands and duplicate log rows
    if (!targets.any { it.currentSwitch == "on" }) {
        logDebug "turnAllLightsOff: nothing to turn off" + (keepHandSet ? " (hand-set lights kept: ${overrideText()})" : "")
        return
    }
    state.lastAutomationAction = now()
    state.turningOff = true
    if (!keepHandSet) clearOverrides("room turning off")
    else log.info "Party mode: turning the room off but leaving the hand-set lights alone (${overrideText()})"
    state.rampFloor = null
    targets.each { noteCommand(it, 0, 0) }

    unschedule("cansOnDelayed")
    targets.each { it.off() }
    
    // Clear the turningOff flag after a delay
    runIn(3, clearTurningOffFlag)
    state.currentScene = "off"
    state.factorFloor = null     // the dark-room floor lasts only while the room is lit
    state.lastLevels = null      // nothing to hold against once everything is off
    state.lastFactor = null
    state.kzDimmed = false
    unschedule("kzDimCheck")
    
    log.info "All lights turned off"
    state.offRetries = 0
    runIn(15, "verifyAllOff")
}

/**
 * A radio command can be lost: on 2026-11-05 the dining switch never acted on its off() at 00:15 and burned at 30%
 * until predawn turned it off at 05:37. Look again after the room turns off and re-send to anything still on, a few
 * times, unless a scene has come back in the meantime.
 */
def verifyAllOff() {
    if (state.currentScene != "off") return
    // A light somebody switched on since the room went off is theirs (it is under manual override), not a lost command
    def stillOn = [diningSwitch, hallwaySwitch, kitchenCans, kitchenPendant, bookcaseGOLamp, bookcaseColorLamp, lrHueLights, activatorSwitch]
            .findAll { it?.currentSwitch == "on" && !overridden(it) }
    if (!stillOn) return
    Integer n = ((state.offRetries ?: 0) as Integer) + 1
    state.offRetries = n
    String names = stillOn*.displayName.join(", ")
    if (n > 3) {
        log.warn "Still on after three more off commands: ${names} - the switch is not taking commands (radio or driver); check it"
        return
    }
    log.warn "Still on after the room turned off: ${names} - sending off again (${n} of 3)"
    state.lastAutomationAction = now()
    state.turningOff = true
    stillOn.each { dev ->
        noteCommand(dev, 0, 0)
        dev.off()
    }
    runIn(3, clearTurningOffFlag)
    runIn(n == 1 ? 15 : 60, "verifyAllOff")
}

def clearTurningOffFlag() {
    state.turningOff = false
}

// ==================== HELPER FUNCTIONS ====================

def logDebug(msg) {
    if (logEnable) log.debug msg
}
